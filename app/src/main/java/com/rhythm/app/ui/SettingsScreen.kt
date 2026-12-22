package com.rhythm.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rhythm.app.data.AppTheme
import com.rhythm.app.data.Settings
import com.rhythm.app.data.resolveWeekStart
import com.rhythm.app.ui.components.ChevronRightIcon
import com.rhythm.app.ui.components.NfcTagIcon
import com.rhythm.app.ui.components.ReminderTimePickerDialog
import com.rhythm.app.ui.components.RhythmHairlineCard
import com.rhythm.app.ui.components.formatMinutesAsClock
import com.rhythm.app.ui.components.formatStarterCadence
import com.rhythm.app.ui.components.label
import com.rhythm.app.ui.theme.RhythmDesign
import com.rhythm.app.ui.theme.tabular
import com.rhythm.core.RoomSize
import com.rhythm.core.SeedChoice
import com.rhythm.core.StarterItem
import com.rhythm.core.starterPacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: Settings,
    onUpdateReminder: (on: Boolean, minute: Int) -> Unit,
    onUpdateDefaultRoom: (RoomSize) -> Unit,
    onUpdateTheme: (AppTheme) -> Unit,
    onUpdateReduceMotion: (Boolean) -> Unit,
    onExportJson: suspend () -> String,
    onImportJson: (String) -> Unit,
    onUpdateWeekStart: (Int?) -> Unit,
    onImportStarterPack: (List<Pair<StarterItem, SeedChoice>>) -> Unit,
    onShowMessage: (String) -> Unit,
    pendingRestore: PendingRestore? = null,
    onConfirmRestore: () -> Unit = {},
    onCancelRestore: () -> Unit = {},
    hasSafetyCopy: Boolean = false,
    onUndoRestore: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var showPackSheet by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onUpdateReminder(true, settings.reminderMinute)
        } else {
            onUpdateReminder(false, settings.reminderMinute)
            onShowMessage("Notification permission declined — reminders stay off. You can allow it in system settings.")
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = onExportJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open file")
                }
            }.onSuccess {
                onShowMessage("Backup saved")
            }.onFailure { err ->
                onShowMessage("Export failed: ${err.message ?: "unknown error"}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Could not read file")
                }
            }.onSuccess { text ->
                onImportJson(text)
            }.onFailure { err ->
                onShowMessage("Restore failed: ${err.message ?: "unknown error"}")
            }
        }
    }

    val versionName = remember(context) {
        try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.1.0"
        } catch (_: Exception) {
            "0.1.0"
        }
    }

    val weekStartName = remember(settings.weekStartDayOfWeek) {
        resolveWeekStart(settings).getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
    // Rechecked whenever the user comes back, e.g. from system settings.
    var notificationsBlocked by remember { mutableStateOf(false) }
    LifecycleResumeEffect(settings.reminderOn) {
        notificationsBlocked = settings.reminderOn && !NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = c.accentInk,
        checkedTrackColor = c.accent,
        checkedBorderColor = c.accent,
        uncheckedThumbColor = c.ink2,
        uncheckedTrackColor = c.surfaceInset,
        uncheckedBorderColor = c.border,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        // Matte header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                color = c.ink,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Preferences",
                style = MaterialTheme.typography.bodyMedium,
                color = c.ink2,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Appearance card
            item(key = "sec_appearance") {
                SectionHeader("Appearance")
                Spacer(Modifier.height(6.dp))
                RhythmHairlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.surfaceCard,
                    borderColor = c.border,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Theme",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                        SettingsPillSelector(
                            options = listOf(
                                AppTheme.LIGHT to "Light",
                                AppTheme.DARK to "Dark",
                                AppTheme.SYSTEM to "System",
                            ),
                            selected = settings.theme,
                            onSelect = onUpdateTheme,
                        )
                    }
                    HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reduce motion", style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text(
                                "Turns off row and tab animations",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.ink2,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.reduceMotion,
                            onCheckedChange = onUpdateReduceMotion,
                            colors = switchColors,
                        )
                    }
                }
            }

            // Daily reminder & defaults card
            item(key = "sec_schedule") {
                SectionHeader("Daily reminder & schedule")
                Spacer(Modifier.height(6.dp))
                RhythmHairlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.surfaceCard,
                    borderColor = c.border,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Calm daily check-in", style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text(
                                "Silent when nothing is due",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.ink2,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.reminderOn,
                            onCheckedChange = { wantOn ->
                                if (wantOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        onUpdateReminder(true, settings.reminderMinute)
                                    } else {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    onUpdateReminder(wantOn, settings.reminderMinute)
                                }
                            },
                            colors = switchColors,
                        )
                    }
                    HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 16.dp))

                    if (notificationsBlocked) {
                        ActionRow(
                            title = "Notifications are blocked",
                            subtitle = "Reminders can't appear. Tap to open system settings.",
                            onClick = {
                                context.startActivity(
                                    Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName),
                                )
                            },
                        )
                        HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = settings.reminderOn) { showTimePicker = true }
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Reminder time",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (settings.reminderOn) c.ink else c.ink2,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = formatMinutesAsClock(context, settings.reminderMinute),
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = if (settings.reminderOn) c.accent else c.ink2,
                            )
                            ChevronRightIcon(
                                tint = if (settings.reminderOn) c.ink2 else c.ink2.copy(alpha = 0.45f),
                                size = 16.dp,
                            )
                        }
                    }
                    HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 16.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Default room for today",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                        SettingsPillSelector(
                            options = RoomSize.entries.map { it to it.label() },
                            selected = settings.defaultRoom,
                            onSelect = onUpdateDefaultRoom,
                        )
                        Text(
                            text = "Light shows 2 items, Normal 4, Full shows all.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.ink2,
                        )
                    }
                    HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 16.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Week starts on", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        SettingsPillSelector(
                            options = listOf(null, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY).map { day ->
                                day?.value to (day?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: "Auto")
                            },
                            selected = settings.weekStartDayOfWeek,
                            onSelect = onUpdateWeekStart,
                        )
                        if (settings.weekStartDayOfWeek == null) {
                            Text(
                                text = "Auto follows your phone's region: $weekStartName.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.ink2,
                            )
                        }
                    }
                }
            }

            // NFC tags & Data backup card
            item(key = "sec_data") {
                SectionHeader("Tags & backup")
                Spacer(Modifier.height(6.dp))
                RhythmHairlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.surfaceCard,
                    borderColor = c.border,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NfcTagIcon(tint = c.ink2, size = 18.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NFC tags",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink,
                            )
                            Text(
                                text = "Open any rhythm in Rhythms to write or clear its sticker",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.ink2,
                            )
                        }
                    }
                    HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    ActionRow(
                        title = "Add from starter packs",
                        subtitle = "Home reset, Body basics, Adult admin",
                        onClick = { showPackSheet = true },
                    )
                    HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    ActionRow(
                        title = "Export JSON backup",
                        subtitle = "Save rhythms and logs to a file",
                        onClick = {
                            exportLauncher.launch("rhythm-backup-${LocalDate.now()}.json")
                        },
                    )
                    HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                    ActionRow(
                        title = "Restore JSON backup",
                        subtitle = "Replace everything with a backup file",
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "text/*"))
                        },
                    )
                    if (hasSafetyCopy) {
                        HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                        ActionRow(
                            title = "Undo last restore",
                            subtitle = "Bring back what the last restore replaced",
                            onClick = onUndoRestore,
                        )
                    }
                }
            }

            // About / Privacy card
            item(key = "sec_about") {
                SectionHeader("About & privacy")
                Spacer(Modifier.height(6.dp))
                RhythmHairlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.surfaceCard,
                    borderColor = c.border,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text(
                        text = "Rhythm $versionName",
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        color = c.ink,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Works offline. No account, no ads, no tracking. If Android backup is on, your phone includes Rhythm in it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.ink2,
                    )
                }
            }
        }
    }

    if (showTimePicker) {
        ReminderTimePickerDialog(
            initialMinuteOfDay = settings.reminderMinute,
            onDismiss = { showTimePicker = false },
            onConfirm = { newMinute ->
                onUpdateReminder(settings.reminderOn, newMinute)
                showTimePicker = false
            },
        )
    }

    pendingRestore?.let { pending ->
        val date = pending.exportedAtMs?.let {
            " from ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))}"
        }.orEmpty()
        AlertDialog(
            onDismissRequest = onCancelRestore,
            containerColor = c.surfaceCard,
            tonalElevation = 0.dp,
            title = { Text("Replace everything?", color = c.ink) },
            text = {
                Text(
                    "Your ${pending.currentRhythmCount} rhythms and ${pending.currentLogCount} logs will be replaced by " +
                        "${pending.rhythmCount} rhythms and ${pending.logCount} logs$date. " +
                        "A copy is kept so you can undo this.",
                    color = c.ink2,
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmRestore, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Replace", color = c.driftText)
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelRestore, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = c.ink2)
                }
            },
        )
    }

    if (showPackSheet) {
        AddStarterPacksSheet(
            onDismiss = { showPackSheet = false },
            onAdd = { selected ->
                onImportStarterPack(selected)
                showPackSheet = false
            },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    val c = RhythmDesign.colors
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = c.ink2,
        modifier = Modifier.padding(start = 2.dp, top = 4.dp),
    )
}

@Composable
private fun <T> SettingsPillSelector(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        color = c.surfaceInset,
        border = BorderStroke(1.dp, c.border),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) c.accentSoft else Color.Transparent)
                        .clickable(
                            role = Role.RadioButton,
                            onClick = { onSelect(value) },
                        )
                        .semantics {
                            this.selected = isSelected
                            this.role = Role.RadioButton
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) c.tonalInk else c.ink2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val c = RhythmDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
        Spacer(Modifier.width(8.dp))
        ChevronRightIcon(tint = c.ink2, size = 18.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddStarterPacksSheet(
    onDismiss: () -> Unit,
    onAdd: (List<Pair<StarterItem, SeedChoice>>) -> Unit,
) {
    val c = RhythmDesign.colors
    val packs = remember { starterPacks() }
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    val allItems = remember(packs) {
        packs.flatMap { p -> p.items.map { i -> "${p.id}:${i.name}" to i } }.toMap()
    }
    val chosen = allItems.entries.filter { selected[it.key] == true }.map { it.value }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = c.bg,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "Add starter rhythms",
                style = MaterialTheme.typography.titleLarge,
                color = c.ink,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Text(
                text = "They start unlogged so you can tap them when ready.",
                style = MaterialTheme.typography.bodySmall,
                color = c.ink2,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(packs.size, key = { packs[it].id }) { packIndex ->
                    val pack = packs[packIndex]
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = pack.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = c.ink2,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                        RhythmHairlineCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = c.surfaceCard,
                            borderColor = c.border,
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            pack.items.forEachIndexed { itemIndex, item ->
                                val key = "${pack.id}:${item.name}"
                                val checked = selected[key] == true
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selected[key] = !checked }
                                        .heightIn(min = 52.dp)
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { selected[key] = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = c.accent,
                                            checkmarkColor = c.accentInk,
                                            uncheckedColor = c.checkRing,
                                        ),
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp, top = 8.dp, bottom = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = c.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = formatStarterCadence(item),
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            color = c.ink2,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (itemIndex < pack.items.lastIndex) {
                                    HorizontalDivider(
                                        color = c.borderSubtle,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel", color = c.ink2, style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = { onAdd(chosen.map { it to SeedChoice.NOT_SURE }) },
                    enabled = chosen.isNotEmpty(),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.accentInk,
                        disabledContainerColor = c.surfaceInset,
                        disabledContentColor = c.ink2,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = if (chosen.isEmpty()) "Add" else "Add (${chosen.size})",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                    )
                }
            }
        }
    }
}
