package com.rhythm.app

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Color
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.rhythm.app.data.AppTheme
import com.rhythm.app.ui.AppTab
import com.rhythm.app.ui.OnboardingScreen
import com.rhythm.app.ui.RhythmDraft
import com.rhythm.app.ui.RhythmViewModel
import com.rhythm.app.ui.RhythmsScreen
import com.rhythm.app.ui.SettingsScreen
import com.rhythm.app.ui.TodayScreen
import com.rhythm.app.ui.WeekScreen
import com.rhythm.app.ui.components.CalendarDayIcon
import com.rhythm.app.ui.components.InsightsBarIcon
import com.rhythm.app.ui.components.RhythmNavIcon
import com.rhythm.app.ui.components.SettingsNavIcon
import com.rhythm.app.ui.theme.RhythmDesign
import com.rhythm.app.ui.theme.RhythmTheme
import com.rhythm.core.Kind
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime

class MainActivity : ComponentActivity() {

    private val viewModel: RhythmViewModel by viewModels {
        RhythmViewModel.Factory(application as RhythmApp)
    }

    private var nfcAdapter: NfcAdapter? = null
    private var nfcPendingIntent: PendingIntent? = null
    private var isResumed: Boolean = false
    private var dispatchActive: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        val nfcIntent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        nfcPendingIntent = PendingIntent.getActivity(
            this,
            0,
            nfcIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )

        lifecycleScope.launch {
            viewModel.writingTagFor.collectLatest { target ->
                syncNfcForegroundDispatch(active = target != null && isResumed)
            }
        }

        if (savedInstanceState == null) handleQuickLogIntent(intent)

        // Keep "today" right while the app stays open across midnight.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.refreshDay()
                    val now = LocalDateTime.now()
                    val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
                    delay(Duration.between(now, midnight).toMillis() + 500L)
                }
            }
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
            val writingTagFor by viewModel.writingTagFor.collectAsStateWithLifecycle()
            val pendingRestore by viewModel.pendingRestore.collectAsStateWithLifecycle()
            val hasSafetyCopy by viewModel.hasSafetyCopy.collectAsStateWithLifecycle()
            val quickLogRequested by viewModel.quickLogRequested.collectAsStateWithLifecycle()
            val tabStates = rememberSaveableStateHolder()
            val nfcWriteStatus by viewModel.nfcWriteStatus.collectAsStateWithLifecycle()

            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.settings.theme) {
                AppTheme.LIGHT -> false
                AppTheme.DARK -> true
                AppTheme.SYSTEM -> systemDark
            }

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
            }

            RhythmTheme(dark = isDark) {
                if (!state.loaded) {
                    Box(modifier = Modifier.fillMaxSize().background(RhythmDesign.colors.bg))
                } else if (!state.settings.onboarded) {
                    OnboardingScreen(
                        initialReminderOn = state.settings.reminderOn,
                        initialReminderMinute = state.settings.reminderMinute,
                        onFinish = { items, reminderOn, reminderMinute ->
                            viewModel.completeOnboarding(items, reminderOn, reminderMinute)
                        },
                    )
                } else {
                    MainScaffold(
                        selectedTab = selectedTab,
                        onSelectTab = viewModel::selectTab,
                        viewModel = viewModel,
                        content = {
                            BackHandler(enabled = selectedTab != AppTab.TODAY) { viewModel.selectTab(AppTab.TODAY) }
                            Crossfade(
                                targetState = selectedTab,
                                animationSpec = tween(durationMillis = if (state.settings.reduceMotion) 0 else 150),
                                label = "tabCrossfade",
                            ) { tab ->
                                tabStates.SaveableStateProvider(tab.name) { when (tab) {
                                    AppTab.TODAY -> TodayScreen(
                                        plan = state.todayPlan,
                                        topOffer = state.topOffer,
                                        allActiveItems = state.allActiveItems,
                                        reduceMotion = state.settings.reduceMotion,
                                        onRoomChange = viewModel::setRoom,
                                        onMarkDone = viewModel::markDone,
                                        onSkip = viewModel::skipToday,
                                        onAcceptOffer = viewModel::acceptOffer,
                                        onHideOffer = viewModel::hideOffer,
                                        onSnoozeDrifting = viewModel::snoozeDrifting,
                                        onQuickLog = viewModel::quickLog,
                                        onAddAndLogMemory = { name, day ->
                                            viewModel.addRhythm(
                                                RhythmDraft(name, Kind.JUST_LOG, null, null, null, icon = ""),
                                                logDay = day,
                                            )
                                        },
                                        quickLogRequested = quickLogRequested,
                                        onQuickLogClosed = viewModel::onQuickLogClosed,
                                    )

                                    AppTab.RHYTHMS -> RhythmsScreen(
                                        scheduledItems = state.scheduledItems,
                                        memoryItems = state.memoryItems,
                                        pausedItems = state.pausedItems,
                                        archived = state.archived,
                                        logs = state.logs,
                                        today = state.today,
                                        writingTagFor = writingTagFor,
                                        nfcWriteStatus = nfcWriteStatus,
                                        onAddRhythm = { draft -> viewModel.addRhythm(draft) },
                                        onUpdateRhythm = viewModel::updateRhythm,
                                        onPauseRhythm = viewModel::pauseRhythm,
                                        onSetArchived = viewModel::setArchived,
                                        onAddPastLog = viewModel::addPastLog,
                                        onSetNote = viewModel::setNote,
                                        onDeleteRhythm = viewModel::deleteRhythm,
                                        onDeleteLog = viewModel::deleteLog,
                                        onStartNfcWrite = viewModel::startNfcWrite,
                                        onCancelNfcWrite = viewModel::cancelNfcWrite,
                                        onClearTagBadge = viewModel::clearTagBadge,
                                        onShowMessage = viewModel::showMessage,
                                    )

                                    AppTab.WEEK -> WeekScreen(summary = state.weekSummary)

                                    AppTab.SETTINGS -> SettingsScreen(
                                        settings = state.settings,
                                        onUpdateReminder = viewModel::updateReminder,
                                        onUpdateDefaultRoom = viewModel::updateDefaultRoom,
                                        onUpdateTheme = viewModel::updateTheme,
                                        onUpdateReduceMotion = viewModel::updateReduceMotion,
                                        onUpdateWeekStart = viewModel::updateWeekStart,
                                        onExportJson = viewModel::exportBackupJson,
                                        onImportJson = viewModel::previewRestore,
                                        pendingRestore = pendingRestore,
                                        onConfirmRestore = viewModel::confirmRestore,
                                        onCancelRestore = viewModel::cancelRestore,
                                        hasSafetyCopy = hasSafetyCopy,
                                        onUndoRestore = viewModel::previewSafetyCopy,
                                        onImportStarterPack = viewModel::importStarterPack,
                                        onShowMessage = viewModel::showMessage,
                                    )
                                } }
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        viewModel.refreshDay()
        syncNfcForegroundDispatch(active = viewModel.writingTagFor.value != null)
    }

    override fun onPause() {
        isResumed = false
        syncNfcForegroundDispatch(active = false)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleQuickLogIntent(intent)
        if (viewModel.writingTagFor.value != null) {
            val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            }
            if (tag != null) {
                viewModel.onNfcTagScanned(tag)
            }
        }
    }

    private fun handleQuickLogIntent(intent: Intent?) {
        if (intent?.action == ACTION_QUICK_LOG) viewModel.requestQuickLog()
    }

    companion object {
        const val ACTION_QUICK_LOG = "com.rhythm.app.action.QUICK_LOG"
    }

    private fun syncNfcForegroundDispatch(active: Boolean) {
        val adapter = nfcAdapter ?: return
        val pi = nfcPendingIntent ?: return
        if (active && !dispatchActive) {
            try {
                // Pass null filters & techLists so ALL tags (including existing rhythm://log/... NDEF stickers)
                // dispatch to MainActivity while the Write-Tag sheet is open instead of launching NfcLogActivity.
                adapter.enableForegroundDispatch(this, pi, null, null)
                dispatchActive = true
            } catch (_: Exception) {
                dispatchActive = false
            }
        } else if (!active && dispatchActive) {
            try {
                adapter.disableForegroundDispatch(this)
            } catch (_: Exception) {
            }
            dispatchActive = false
        }
    }
}

@Composable
private fun MainScaffold(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    viewModel: RhythmViewModel,
    content: @Composable () -> Unit,
) {
    val c = RhythmDesign.colors
    val snackbarHostState = remember { SnackbarHostState() }

    // collectLatest: a newer message replaces the current one at once, together with its Undo.
    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collectLatest { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = if (event.undo != null) "Undo" else null,
                // Non-indefinite durations also respect the system "time to take action" setting.
                duration = if (event.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(event)
        }
    }

    Scaffold(
        containerColor = c.bg,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(
                    start = 12.dp,
                    end = 12.dp,
                    bottom = 12.dp,
                ),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(12.dp),
                    containerColor = c.snackBg,
                    contentColor = c.snackFg,
                    actionColor = c.snackAction,
                )
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = c.border, thickness = 1.dp)
                NavigationBar(
                    containerColor = c.surfaceInset,
                    tonalElevation = 0.dp,
                ) {
                    val navItemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = c.accent,
                        selectedTextColor = c.accent,
                        indicatorColor = ComposeColor.Transparent,
                        unselectedIconColor = c.ink2,
                        unselectedTextColor = c.ink2,
                    )
                    val labelStyle = MaterialTheme.typography.labelSmall
                    NavigationBarItem(
                        selected = selectedTab == AppTab.TODAY,
                        onClick = { onSelectTab(AppTab.TODAY) },
                        icon = { CalendarDayIcon() },
                        label = { Text(stringResource(R.string.tab_today), style = labelStyle, maxLines = 1) },
                        colors = navItemColors,
                    )
                    NavigationBarItem(
                        selected = selectedTab == AppTab.RHYTHMS,
                        onClick = { onSelectTab(AppTab.RHYTHMS) },
                        icon = { RhythmNavIcon() },
                        label = { Text(stringResource(R.string.tab_rhythms), style = labelStyle, maxLines = 1) },
                        colors = navItemColors,
                    )
                    NavigationBarItem(
                        selected = selectedTab == AppTab.WEEK,
                        onClick = { onSelectTab(AppTab.WEEK) },
                        icon = { InsightsBarIcon() },
                        label = { Text(stringResource(R.string.tab_week), style = labelStyle, maxLines = 1) },
                        colors = navItemColors,
                    )
                    NavigationBarItem(
                        selected = selectedTab == AppTab.SETTINGS,
                        onClick = { onSelectTab(AppTab.SETTINGS) },
                        icon = { SettingsNavIcon() },
                        label = { Text(stringResource(R.string.tab_settings), style = labelStyle, maxLines = 1) },
                        colors = navItemColors,
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            content()
        }
    }
}
