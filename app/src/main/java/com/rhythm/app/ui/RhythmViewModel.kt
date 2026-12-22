package com.rhythm.app.ui

import android.nfc.Tag
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rhythm.app.RhythmApp
import com.rhythm.app.data.AppTheme
import com.rhythm.app.data.Backup
import com.rhythm.app.data.RhythmRepository
import com.rhythm.app.data.Settings
import com.rhythm.app.data.SettingsStore
import com.rhythm.app.data.resolveWeekStart
import com.rhythm.app.nfc.NfcTags
import com.rhythm.app.ui.components.formatShortDate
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
import com.rhythm.core.displayItem
import com.rhythm.core.learnedOffers
import com.rhythm.core.todaySummary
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
import kotlinx.coroutines.flow.flowOn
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

/** [undo] belongs to this message, so an Undo tap can never revert a different action. */
class SnackbarEvent(
    val message: String,
    val undo: (suspend () -> Unit)? = null,
)

/** What the add/edit sheet produces. */
data class RhythmDraft(
    val name: String,
    val kind: Kind,
    val everyDays: Int?,
    val perWeek: Int?,
    val tiny: String?,
    /** Icon hint, or empty to pick one from the name. */
    val icon: String,
) {
    fun applyTo(rhythm: Rhythm): Rhythm = rhythm.copy(
        name = name.trim(),
        icon = icon,
        kind = kind,
        everyDays = if (kind == Kind.EVERY_N_DAYS) (everyDays ?: 7).coerceAtLeast(2) else null,
        perWeek = if (kind == Kind.PER_WEEK) (perWeek ?: 3).coerceIn(1, 7) else null,
        tiny = tiny?.trim()?.takeIf { it.isNotEmpty() },
    )
}

data class ArchivedRhythm(val rhythm: Rhythm, val logCount: Int)

/** A parsed backup waiting for the user to confirm that it may replace the current data. */
data class PendingRestore(
    val json: String,
    val rhythmCount: Int,
    val logCount: Int,
    val exportedAtMs: Long?,
    val currentRhythmCount: Int,
    val currentLogCount: Int,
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
    val archived: List<ArchivedRhythm> = emptyList(),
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

    private val _pendingRestore = MutableStateFlow<PendingRestore?>(null)
    val pendingRestore: StateFlow<PendingRestore?> = _pendingRestore.asStateFlow()

    private val _hasSafetyCopy = MutableStateFlow(repository.hasSafetyCopy())
    val hasSafetyCopy: StateFlow<Boolean> = _hasSafetyCopy.asStateFlow()

    /** Set by the Quick Settings tile: Today opens the Quick Log sheet and logs count as [Source.TILE]. */
    private val _quickLogRequested = MutableStateFlow(false)
    val quickLogRequested: StateFlow<Boolean> = _quickLogRequested.asStateFlow()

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
        val logsByRhythm = logs.groupBy { it.rhythmId }
        val activeRhythms = rhythms.filter { !it.archived }
        val allItems = activeRhythms.map { r ->
            displayItem(r, logsByRhythm[r.id].orEmpty(), today, weekStart)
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
            archived = rhythms.filter { it.archived }
                .sortedBy { it.name.lowercase() }
                .map { ArchivedRhythm(it, logsByRhythm[it.id].orEmpty().size) },
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RhythmUiState(loaded = false),
    )

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun refreshDay() {
        val today = LocalDate.now().toEpochDay().toInt()
        if (today != todayFlow.value) {
            todayFlow.value = today
            roomOverride.value = null // "Room today" is a choice for one day only.
        }
    }

    fun requestQuickLog() {
        _selectedTab.value = AppTab.TODAY
        _quickLogRequested.value = true
    }

    fun onQuickLogClosed() {
        _quickLogRequested.value = false
    }

    fun setRoom(room: RoomSize) {
        roomOverride.value = room
    }

    /** Quick Log: any rhythm, on today or a past [day]. */
    fun quickLog(rhythm: Rhythm, mode: Mode, day: Int) =
        log(rhythm, mode, day, if (_quickLogRequested.value) Source.TILE else Source.APP)

    fun addPastLog(rhythm: Rhythm, day: Int) = log(rhythm, Mode.FULL, day, Source.APP)

    fun markDone(rhythm: Rhythm, mode: Mode = Mode.FULL) = log(rhythm, mode, todayFlow.value, Source.APP)

    private fun log(rhythm: Rhythm, mode: Mode, day: Int, source: Source) {
        val today = todayFlow.value
        viewModelScope.launch {
            val log = repository.logCompletion(
                rhythmId = rhythm.id,
                day = day.coerceAtMost(today),
                mode = mode,
                source = source,
            )
            val what = if (mode == Mode.TINY) "tiny win" else "done"
            val label = if (log.day == today) "${rhythm.name} · $what" else "${rhythm.name} · $what ${formatShortDate(log.day)}"
            _snackbarEvents.emit(SnackbarEvent(label) { repository.undoLog(log.id) })
        }
    }

    fun skipToday(rhythm: Rhythm) {
        val today = todayFlow.value
        val previousSkippedOn = rhythm.skippedOn
        viewModelScope.launch {
            repository.skipToday(rhythm.id, today)
            _snackbarEvents.emit(
                SnackbarEvent("${rhythm.name} · skipped until tomorrow") {
                    repository.undoSkip(rhythm.id, previousSkippedOn)
                },
            )
        }
    }

    fun acceptOffer(offer: Offer) {
        val previousHidden = offer.rhythm.suggestHiddenUntil
        viewModelScope.launch {
            repository.acceptOffer(offer.rhythm.id, offer.suggestedEveryDays)
            _snackbarEvents.emit(
                SnackbarEvent("${offer.rhythm.name} · every ${offer.suggestedEveryDays} days") {
                    repository.undoAcceptOffer(offer.rhythm.id, previousHidden)
                },
            )
        }
    }

    fun hideOffer(offer: Offer) {
        val today = todayFlow.value
        val previousHidden = offer.rhythm.suggestHiddenUntil
        viewModelScope.launch {
            repository.hideOffer(offer.rhythm.id, today)
            _snackbarEvents.emit(
                SnackbarEvent("Hidden for 30 days") {
                    repository.setOfferHiddenUntil(offer.rhythm.id, previousHidden)
                },
            )
        }
    }

    fun snoozeDrifting(keepIds: Set<String>) {
        val today = todayFlow.value
        val drifting = uiState.value.todayPlan.driftingItems.map { it.rhythm }
        val toSnooze = drifting.filter { it.id !in keepIds }
        if (toSnooze.isEmpty()) return
        val untilDay = today + 2 // 3 days inclusive: today, tomorrow, day+2
        viewModelScope.launch {
            repository.snoozeDrifting(toSnooze.map { it.id }, today, untilDay)
            val count = toSnooze.size
            val msg = if (count == 1) "1 rhythm snoozed for 3 days" else "$count rhythms snoozed for 3 days"
            _snackbarEvents.emit(SnackbarEvent(msg) { repository.restorePause(toSnooze) })
        }
    }

    fun undo(event: SnackbarEvent) {
        val action = event.undo ?: return
        viewModelScope.launch { action() }
    }

    /** Creates a rhythm and, when [logDay] is set, records its first log on that day. */
    fun addRhythm(draft: RhythmDraft, logDay: Int? = null) {
        if (draft.name.isBlank()) return
        val today = todayFlow.value
        val rhythm = draft.applyTo(
            Rhythm(
                id = UUID.randomUUID().toString(),
                name = draft.name,
                icon = "",
                kind = draft.kind,
                createdDay = today,
            ),
        )
        viewModelScope.launch {
            repository.addRhythm(rhythm)
            if (logDay != null) {
                val source = if (_quickLogRequested.value) Source.TILE else Source.APP
                repository.logCompletion(rhythm.id, logDay.coerceAtMost(today), Mode.FULL, source)
                _snackbarEvents.emit(SnackbarEvent("${rhythm.name} · logged") { repository.deleteRhythm(rhythm.id) })
            } else {
                _snackbarEvents.emit(SnackbarEvent("${rhythm.name} added"))
            }
        }
    }

    fun updateRhythm(rhythm: Rhythm) {
        viewModelScope.launch {
            repository.updateRhythm(rhythm)
            _snackbarEvents.emit(SnackbarEvent("${rhythm.name} saved"))
        }
    }

    fun pauseRhythm(rhythm: Rhythm, untilDay: Int?) {
        val today = todayFlow.value
        viewModelScope.launch {
            if (untilDay == null) repository.resume(rhythm.id, today) else repository.pause(rhythm.id, today, untilDay)
            val msg = if (untilDay == null) "${rhythm.name} resumed" else "${rhythm.name} paused"
            _snackbarEvents.emit(SnackbarEvent(msg) { repository.restorePause(listOf(rhythm)) })
        }
    }

    fun setArchived(rhythm: Rhythm, archived: Boolean) {
        viewModelScope.launch {
            repository.setArchived(rhythm.id, archived)
            val msg = if (archived) "${rhythm.name} archived" else "${rhythm.name} restored"
            _snackbarEvents.emit(SnackbarEvent(msg) { repository.setArchived(rhythm.id, !archived) })
        }
    }

    fun setNote(log: Log, note: String) {
        viewModelScope.launch { repository.setNote(log.id, note) }
    }

    fun deleteRhythm(rhythm: Rhythm) {
        viewModelScope.launch {
            repository.deleteRhythm(rhythm.id)
            _snackbarEvents.emit(SnackbarEvent("${rhythm.name} deleted"))
        }
    }

    fun deleteLog(log: Log) {
        viewModelScope.launch {
            repository.deleteLog(log.id)
            _snackbarEvents.emit(SnackbarEvent("Log removed") { repository.restoreLog(log) })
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
            _snackbarEvents.emit(SnackbarEvent(msg))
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

    /** Parses a backup and asks for confirmation. Nothing is replaced until [confirmRestore]. */
    fun previewRestore(json: String) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { Backup.decode(json) }.fold(
                onSuccess = { payload ->
                    val (rhythms, logs) = repository.getSnapshot()
                    _pendingRestore.value = PendingRestore(
                        json = json,
                        rhythmCount = payload.rhythms.size,
                        logCount = payload.logs.size,
                        exportedAtMs = payload.exportedAtMs,
                        currentRhythmCount = rhythms.size,
                        currentLogCount = logs.size,
                    )
                },
                onFailure = { err -> emitRestoreFailure(err) },
            )
        }
    }

    fun previewSafetyCopy() {
        viewModelScope.launch {
            val json = withContext(Dispatchers.IO) { runCatching { repository.readSafetyCopy() }.getOrNull() }
            if (json != null) previewRestore(json) else showMessage("No earlier data to bring back")
        }
    }

    fun cancelRestore() {
        _pendingRestore.value = null
    }

    fun confirmRestore() {
        val pending = _pendingRestore.value ?: return
        _pendingRestore.value = null
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.importJson(pending.json) }.fold(
                onSuccess = { count -> _snackbarEvents.emit(SnackbarEvent("Restored $count rhythms")) },
                onFailure = { err -> emitRestoreFailure(err) },
            )
            _hasSafetyCopy.value = repository.hasSafetyCopy()
        }
    }

    private suspend fun emitRestoreFailure(err: Throwable) {
        _snackbarEvents.emit(SnackbarEvent("Restore failed: ${err.message ?: "invalid file"}"))
    }

    fun updateWeekStart(dayOfWeek: Int?) {
        viewModelScope.launch {
            settingsStore.update { it.copy(weekStartDayOfWeek = dayOfWeek) }
            repository.notifySettingsChanged()
        }
    }

    fun showMessage(message: String) {
        viewModelScope.launch {
            _snackbarEvents.emit(SnackbarEvent(message))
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
            _snackbarEvents.emit(SnackbarEvent("Tag badge cleared"))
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
