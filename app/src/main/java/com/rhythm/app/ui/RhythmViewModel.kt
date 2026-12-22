package com.rhythm.app.ui

import android.nfc.Tag
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rhythm.app.RhythmApp
import com.rhythm.app.data.AppTheme
import com.rhythm.app.data.RhythmRepository
import com.rhythm.app.data.Settings
import com.rhythm.app.data.SettingsStore
import com.rhythm.app.data.resolveWeekStart
import com.rhythm.app.nfc.NfcTags
import com.rhythm.app.notifications.ReminderScheduler
import com.rhythm.core.Kind
import com.rhythm.core.Log
import com.rhythm.core.Mode
import com.rhythm.core.Offer
import com.rhythm.core.Rhythm
import com.rhythm.core.RoomSize
import com.rhythm.core.SeedChoice
import com.rhythm.core.Source
import com.rhythm.core.StarterItem
import com.rhythm.core.TodayItem
import com.rhythm.core.TodayPlan
import com.rhythm.core.WeekSummary
import com.rhythm.core.learnedOffers
import com.rhythm.core.todaySummary
import com.rhythm.core.weekStartDayFor
import com.rhythm.core.weekSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

enum class AppTab { TODAY, RHYTHMS, WEEK, SETTINGS }

sealed interface NfcWriteStatus {
    data object Idle : NfcWriteStatus
    data object Waiting : NfcWriteStatus
    data object Success : NfcWriteStatus
    data class Error(val message: String) : NfcWriteStatus
}

data class SnackbarEvent(
    val message: String,
    val showUndo: Boolean = false,
)

data class RhythmUiState(
    val loaded: Boolean = false,
    val settings: Settings = Settings(),
    val today: Int = LocalDate.now().toEpochDay().toInt(),
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val room: RoomSize = RoomSize.NORMAL,
    val rhythms: List<Rhythm> = emptyList(),
    val logs: List<Log> = emptyList(),
    val todayPlan: TodayPlan = TodayPlan(
        today = LocalDate.now().toEpochDay().toInt(),
        weekStart = DayOfWeek.MONDAY,
        room = RoomSize.NORMAL,
        items = emptyList(),
        allActionableItems = emptyList(),
        waitingCount = 0,
        needCount = 0,
        calmCount = 0,
        driftingCount = 0,
        dueSoonCount = 0,
        freshCount = 0,
    ),
    val offers: List<Offer> = emptyList(),
    val weekSummary: WeekSummary = WeekSummary(
        weekStartDay = LocalDate.now().toEpochDay().toInt(),
        weekEndDay = LocalDate.now().toEpochDay().toInt() + 6,
        quotaItems = emptyList(),
        fullCount = 0,
        tinyCount = 0,
        totalLogs = 0,
        mostDriftedRhythm = null,
        mostDriftedDaysLate = 0,
        summaryLine = "",
    ),
    val scheduledItems: List<TodayItem> = emptyList(),
    val memoryItems: List<TodayItem> = emptyList(),
    val pausedItems: List<TodayItem> = emptyList(),
) {
    /** Today surfaces at most 1 learned-rhythm offer at a time. */
    val topOffer: Offer? get() = offers.firstOrNull()
    val allActiveItems: List<TodayItem> get() = scheduledItems + memoryItems
}

class RhythmViewModel(
    private val repository: RhythmRepository,
    private val settingsStore: SettingsStore,
    private val reminders: ReminderScheduler,
) : ViewModel() {

    private val todayFlow = MutableStateFlow(LocalDate.now().toEpochDay().toInt())
    private val roomOverride = MutableStateFlow<RoomSize?>(null)

    private val _selectedTab = MutableStateFlow(AppTab.TODAY)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _writingTagFor = MutableStateFlow<Rhythm?>(null)
    val writingTagFor: StateFlow<Rhythm?> = _writingTagFor.asStateFlow()

    private val _nfcWriteStatus = MutableStateFlow<NfcWriteStatus>(NfcWriteStatus.Idle)
    val nfcWriteStatus: StateFlow<NfcWriteStatus> = _nfcWriteStatus.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<SnackbarEvent> = _snackbarEvents.asSharedFlow()

    private var lastUndoAction: (suspend () -> Unit)? = null

    val uiState: StateFlow<RhythmUiState> = combine(
        repository.rhythms,
        repository.logs,
        settingsStore.settings,
        todayFlow,
        roomOverride,
    ) { rhythms, logs, settings, today, roomOverrideValue ->
        val weekStart = resolveWeekStart(settings)
        val effectiveRoom = roomOverrideValue ?: settings.defaultRoom
        val plan = todaySummary(rhythms, logs, today, weekStart, effectiveRoom)
        val offers = learnedOffers(rhythms, logs, today)
        val week = weekSummary(rhythms, logs, today, weekStart)

        // Build TodayItem snapshots for every active rhythm (for Rhythms tab & Quick Log sheet)
        val fullUnrestrictedPlan = todaySummary(rhythms, logs, today, weekStart, RoomSize.FULL)
        val activeById = fullUnrestrictedPlan.allActionableItems.associateBy { it.rhythm.id }.toMutableMap()

        val activeRhythms = rhythms.filter { !it.archived }
        val allItems = activeRhythms.map { r ->
            activeById[r.id] ?: buildDisplayItem(r, logs, today, weekStart)
        }

        val scheduled = allItems
            .filter { !it.rhythm.isPausedOn(today) && it.rhythm.kind != Kind.JUST_LOG }
            .sortedBy { it.rhythm.name.lowercase() }
        val memory = allItems
            .filter { !it.rhythm.isPausedOn(today) && it.rhythm.kind == Kind.JUST_LOG }
            .sortedBy { it.rhythm.name.lowercase() }
        val paused = allItems
            .filter { it.rhythm.isPausedOn(today) }
            .sortedBy { it.rhythm.name.lowercase() }

        RhythmUiState(
            loaded = true,
            settings = settings,
            today = today,
            weekStart = weekStart,
            room = effectiveRoom,
            rhythms = activeRhythms,
            logs = logs,
            todayPlan = plan,
            offers = offers,
            weekSummary = week,
            scheduledItems = scheduled,
            memoryItems = memory,
            pausedItems = paused,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RhythmUiState(loaded = false),
    )

    private fun buildDisplayItem(
        rhythm: Rhythm,
        logs: List<Log>,
        today: Int,
        weekStart: DayOfWeek,
    ): TodayItem {
        // Re-run todaySummary on the single non-paused rhythm to keep strip math 100% consistent with :core:rhythm
        val normalized = if (rhythm.isPausedOn(today) || rhythm.isSkippedOn(today)) {
            rhythm.copy(pausedUntil = null, skippedOn = null)
        } else {
            rhythm
        }
        val rLogs = logs.filter { it.rhythmId == rhythm.id }
        val mini = todaySummary(listOf(normalized), rLogs, today, weekStart, RoomSize.FULL)
        mini.allActionableItems.firstOrNull()?.let { return it.copy(rhythm = rhythm) }

        val distinctDays = rLogs.filter { it.day <= today }.map { it.day }.distinct().sortedDescending()
        val recentAges = distinctDays.take(6).map { today - it }
        val lastAnchor = listOfNotNull(distinctDays.firstOrNull(), rhythm.seedDay?.takeIf { it <= today }).maxOrNull()
        val daysSince = lastAnchor?.let { today - it }
        val label = when {
            rhythm.isPausedOn(today) -> "Paused"
            rhythm.kind == Kind.JUST_LOG -> when {
                daysSince == null -> "No logs yet"
                daysSince == 0 -> "Logged today"
                daysSince == 1 -> "1 day ago"
                else -> "$daysSince days ago"
            }
            rhythm.kind == Kind.PER_WEEK -> {
                val target = (rhythm.perWeek ?: 1).coerceIn(1, 7)
                "$target×/wk · done"
            }
            else -> {
                val every = rhythm.everyDays ?: 7
                if (daysSince == null) "Every $every days · not logged yet"
                else "Every $every days · fresh"
            }
        }
        val weekStartDay = weekStartDayFor(today, weekStart)
        val weekDaysSet = rLogs.filter { it.day in weekStartDay..(weekStartDay + 6) }.map { it.day }.toSet()
        val weekDaysDone = (0..6).map { (weekStartDay + it) in weekDaysSet }

        return TodayItem(
            rhythm = rhythm,
            freshness = when {
                rhythm.kind == Kind.JUST_LOG -> com.rhythm.core.Freshness.JUST_LOG
                rhythm.kind == Kind.PER_WEEK -> com.rhythm.core.Freshness.DONE
                else -> com.rhythm.core.Freshness.FRESH
            },
            daysSinceLast = daysSince,
            dueInDays = if (rhythm.kind == Kind.EVERY_N_DAYS && daysSince != null) (rhythm.everyDays ?: 1) - daysSince else null,
            weekDoneCount = weekDaysSet.size,
            weekTarget = if (rhythm.kind == Kind.PER_WEEK) (rhythm.perWeek ?: 1).coerceIn(1, 7) else null,
            weekDaysDone = if (rhythm.kind == Kind.PER_WEEK) weekDaysDone else emptyList(),
            todayWeekIndex = (today - weekStartDay).coerceIn(0, 6),
            recentLogDaysAgo = recentAges,
            missedYesterday = false,
            statusLabel = label,
        )
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun refreshDay() {
        todayFlow.value = LocalDate.now().toEpochDay().toInt()
    }

    fun setRoom(room: RoomSize) {
        roomOverride.value = room
    }

    fun markDone(rhythm: Rhythm, mode: Mode = Mode.FULL) {
        val today = todayFlow.value
        viewModelScope.launch {
            val log = repository.logCompletion(
                rhythmId = rhythm.id,
                day = today,
                mode = mode,
                source = Source.APP,
            )
            lastUndoAction = {
                repository.undoLog(log.id)
            }
            val label = if (mode == Mode.TINY) "${rhythm.name} · tiny win" else "${rhythm.name} · done"
            _snackbarEvents.emit(SnackbarEvent(label, showUndo = true))
        }
    }

    fun skipToday(rhythm: Rhythm) {
        val today = todayFlow.value
        val previousSkippedOn = rhythm.skippedOn
        viewModelScope.launch {
            repository.skipToday(rhythm.id, today)
            lastUndoAction = {
                repository.undoSkip(rhythm.id, previousSkippedOn)
            }
            _snackbarEvents.emit(SnackbarEvent("${rhythm.name} · skipped until tomorrow", showUndo = true))
        }
    }

    fun acceptOffer(offer: Offer) {
        val previousHidden = offer.rhythm.suggestHiddenUntil
        viewModelScope.launch {
            repository.acceptOffer(offer.rhythm.id, offer.suggestedEveryDays)
            lastUndoAction = {
                repository.undoAcceptOffer(offer.rhythm.id, previousHidden)
            }
            _snackbarEvents.emit(
                SnackbarEvent("${offer.rhythm.name} · every ${offer.suggestedEveryDays} days", showUndo = true),
            )
        }
    }

    fun hideOffer(offer: Offer) {
        val today = todayFlow.value
        val previousHidden = offer.rhythm.suggestHiddenUntil
        viewModelScope.launch {
            repository.hideOffer(offer.rhythm.id, today)
            lastUndoAction = {
                repository.updateRhythm(offer.rhythm.copy(suggestHiddenUntil = previousHidden))
            }
            _snackbarEvents.emit(SnackbarEvent("Hidden for 30 days", showUndo = true))
        }
    }

    fun snoozeDrifting(keepIds: Set<String>) {
        val today = todayFlow.value
        val drifting = uiState.value.todayPlan.driftingItems.map { it.rhythm }
        val toSnooze = drifting.filter { it.id !in keepIds }
        if (toSnooze.isEmpty()) return
        val previousPauses = toSnooze.associate { it.id to it.pausedUntil }
        val untilDay = today + 2 // 3 days inclusive: today, tomorrow, day+2
        viewModelScope.launch {
            repository.snoozeDrifting(toSnooze.map { it.id }, untilDay)
            lastUndoAction = {
                toSnooze.forEach { r ->
                    repository.pauseUntil(r.id, previousPauses[r.id])
                }
            }
            val count = toSnooze.size
            val msg = if (count == 1) "1 rhythm snoozed for 3 days" else "$count rhythms snoozed for 3 days"
            _snackbarEvents.emit(SnackbarEvent(msg, showUndo = true))
        }
    }

    fun undoLast() {
        val action = lastUndoAction ?: return
        lastUndoAction = null
        viewModelScope.launch {
            action()
        }
    }

    fun addRhythm(
        name: String,
        kind: Kind,
        everyDays: Int?,
        perWeek: Int?,
        tiny: String?,
        logToday: Boolean = false,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val today = todayFlow.value
        val rhythm = Rhythm(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            icon = "",
            kind = kind,
            everyDays = if (kind == Kind.EVERY_N_DAYS) (everyDays ?: 7).coerceAtLeast(2) else null,
            perWeek = if (kind == Kind.PER_WEEK) (perWeek ?: 3).coerceIn(1, 7) else null,
            tiny = tiny?.trim()?.takeIf { it.isNotEmpty() },
            seedDay = null,
            createdDay = today,
        )
        viewModelScope.launch {
            repository.addRhythm(rhythm)
            if (logToday) {
                repository.logCompletion(rhythm.id, today, Mode.FULL, Source.APP)
                _snackbarEvents.emit(SnackbarEvent("$trimmed · logged", showUndo = false))
            } else {
                _snackbarEvents.emit(SnackbarEvent("$trimmed added", showUndo = false))
            }
        }
    }

    fun updateRhythm(rhythm: Rhythm) {
        viewModelScope.launch {
            repository.updateRhythm(rhythm)
            _snackbarEvents.emit(SnackbarEvent("${rhythm.name} saved", showUndo = false))
        }
    }

    fun pauseRhythm(rhythm: Rhythm, untilDay: Int?) {
        val previous = rhythm.pausedUntil
        viewModelScope.launch {
            repository.pauseUntil(rhythm.id, untilDay)
            lastUndoAction = { repository.pauseUntil(rhythm.id, previous) }
            val msg = if (untilDay == null) "${rhythm.name} resumed" else "${rhythm.name} paused"
            _snackbarEvents.emit(SnackbarEvent(msg, showUndo = true))
        }
    }

    fun archiveRhythm(rhythm: Rhythm) {
        viewModelScope.launch {
            repository.updateRhythm(rhythm.copy(archived = true))
            lastUndoAction = { repository.updateRhythm(rhythm.copy(archived = false)) }
            _snackbarEvents.emit(SnackbarEvent("${rhythm.name} archived", showUndo = true))
        }
    }

    fun deleteRhythm(rhythm: Rhythm) {
        viewModelScope.launch {
            repository.deleteRhythm(rhythm.id)
            _snackbarEvents.emit(SnackbarEvent("${rhythm.name} deleted", showUndo = false))
        }
    }

    fun deleteLog(log: Log) {
        viewModelScope.launch {
            repository.deleteLog(log.id)
            _snackbarEvents.emit(SnackbarEvent("Log removed", showUndo = false))
        }
    }

    fun completeOnboarding(
        items: List<Pair<StarterItem, SeedChoice>>,
        reminderOn: Boolean,
        reminderMinute: Int,
    ) {
        val today = todayFlow.value
        viewModelScope.launch {
            repository.completeOnboarding(
                items = items,
                reminderOn = reminderOn,
                reminderMinute = reminderMinute,
                today = today,
            )
        }
    }

    fun importStarterPack(items: List<Pair<StarterItem, SeedChoice>>) {
        if (items.isEmpty()) return
        val today = todayFlow.value
        viewModelScope.launch {
            repository.importStarterPack(items, today)
            val msg = if (items.size == 1) "Added 1 rhythm" else "Added ${items.size} rhythms"
            _snackbarEvents.emit(SnackbarEvent(msg, showUndo = false))
        }
    }

    fun updateTheme(theme: AppTheme) {
        viewModelScope.launch {
            settingsStore.update { it.copy(theme = theme) }
        }
    }

    fun updateDefaultRoom(room: RoomSize) {
        roomOverride.value = room
        viewModelScope.launch {
            settingsStore.update { it.copy(defaultRoom = room) }
        }
    }

    fun updateReduceMotion(reduceMotion: Boolean) {
        viewModelScope.launch {
            settingsStore.update { it.copy(reduceMotion = reduceMotion) }
        }
    }

    fun updateReminder(on: Boolean, minute: Int) {
        viewModelScope.launch {
            settingsStore.update { it.copy(reminderOn = on, reminderMinute = minute) }
            if (on) {
                reminders.scheduleDaily(minute)
            } else {
                reminders.cancelDaily()
            }
        }
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        repository.exportJson()
    }

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.importJson(json) }
            result.fold(
                onSuccess = { count ->
                    _snackbarEvents.emit(SnackbarEvent("Restored $count rhythms", showUndo = false))
                },
                onFailure = { err ->
                    _snackbarEvents.emit(
                        SnackbarEvent("Restore failed: ${err.message ?: "invalid file"}", showUndo = false),
                    )
                },
            )
        }
    }

    fun showMessage(message: String) {
        viewModelScope.launch {
            _snackbarEvents.emit(SnackbarEvent(message, showUndo = false))
        }
    }

    fun startNfcWrite(rhythm: Rhythm) {
        _nfcWriteStatus.value = NfcWriteStatus.Waiting
        _writingTagFor.value = rhythm
    }

    fun cancelNfcWrite() {
        _writingTagFor.value = null
        _nfcWriteStatus.value = NfcWriteStatus.Idle
    }

    fun onNfcTagScanned(tag: Tag) {
        val target = _writingTagFor.value ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                NfcTags.writeTag(tag, target.id)
            }
            result.fold(
                onSuccess = {
                    repository.setHasTag(target.id, true)
                    _nfcWriteStatus.value = NfcWriteStatus.Success
                },
                onFailure = { err ->
                    _nfcWriteStatus.value = NfcWriteStatus.Error(
                        err.message ?: "Couldn't write tag. Try holding it steady.",
                    )
                },
            )
        }
    }

    fun clearTagBadge(rhythm: Rhythm) {
        viewModelScope.launch {
            repository.setHasTag(rhythm.id, false)
            _snackbarEvents.emit(SnackbarEvent("Tag badge cleared", showUndo = false))
        }
    }

    class Factory(private val app: RhythmApp) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RhythmViewModel(
                repository = app.repository,
                settingsStore = app.settingsStore,
                reminders = app.reminders,
            ) as T
        }
    }
}
