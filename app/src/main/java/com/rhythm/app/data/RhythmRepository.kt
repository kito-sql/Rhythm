package com.rhythm.app.data

import com.rhythm.core.Log
import com.rhythm.core.Mode
import com.rhythm.core.Rhythm
import com.rhythm.core.SeedChoice
import com.rhythm.core.Source
import com.rhythm.core.StarterItem
import com.rhythm.core.seedDayFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID

class RhythmRepository(
    private val db: RhythmDatabase,
    private val settingsStore: SettingsStore,
    private val onDataChanged: () -> Unit = {},
    private val onScheduleChanged: (Settings) -> Unit = {},
    /** Where the current data is saved just before a restore replaces it. */
    private val safetyFile: File? = null,
) {
    private val dao: RhythmDao get() = db.dao()

    val rhythms: Flow<List<Rhythm>> = dao.observeRhythms().map { list ->
        list.map { it.toDomain() }
    }

    val logs: Flow<List<Log>> = dao.observeLogs().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getRhythm(rhythmId: String): Rhythm? = dao.getRhythm(rhythmId)?.toDomain()

    suspend fun getLog(logId: String): Log? = dao.getLog(logId)?.toDomain()

    suspend fun getSnapshot(): Pair<List<Rhythm>, List<Log>> =
        dao.getAllRhythms().map { it.toDomain() } to dao.getAllLogs().map { it.toDomain() }

    suspend fun addRhythm(rhythm: Rhythm): Rhythm {
        val withId = if (rhythm.id.isBlank()) rhythm.copy(id = UUID.randomUUID().toString()) else rhythm
        dao.upsertRhythm(withId.toEntity())
        onDataChanged()
        return withId
    }

    suspend fun updateRhythm(rhythm: Rhythm) {
        dao.upsertRhythm(rhythm.toEntity())
        onDataChanged()
    }

    suspend fun deleteRhythm(rhythmId: String) {
        dao.deleteRhythm(rhythmId)
        onDataChanged()
    }

    /**
     * Inserts a completion log with a fresh random UUID.
     * Never derives log IDs from week/month so logging multiple times in a period never overwrites.
     */
    suspend fun logCompletion(
        rhythmId: String,
        day: Int,
        mode: Mode = Mode.FULL,
        source: Source = Source.APP,
        note: String? = null,
        at: Long = System.currentTimeMillis(),
    ): Log {
        val log = Log(
            id = UUID.randomUUID().toString(),
            rhythmId = rhythmId,
            day = day,
            at = at,
            mode = mode,
            source = source,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
        )
        dao.insertLog(log.toEntity())
        // If this rhythm had been skipped today, completing it clears the skip marker.
        val existing = dao.getRhythm(rhythmId)
        if (existing != null && existing.skippedOn == day) {
            dao.updateSkippedOn(rhythmId, null)
        }
        onDataChanged()
        return log
    }

    suspend fun deleteLog(logId: String) {
        dao.deleteLog(logId)
        onDataChanged()
    }

    /** Puts back a log removed by mistake, unchanged. */
    suspend fun restoreLog(log: Log) {
        dao.insertLog(log.toEntity())
        onDataChanged()
    }

    suspend fun setNote(logId: String, note: String?) {
        dao.updateNote(logId, note?.trim()?.takeIf { it.isNotEmpty() })
        onDataChanged()
    }

    suspend fun isLoggedOn(rhythmId: String, day: Int): Boolean = dao.countLogsOn(rhythmId, day) > 0

    suspend fun setArchived(rhythmId: String, archived: Boolean) {
        dao.updateArchived(rhythmId, archived)
        onDataChanged()
    }

    suspend fun undoLog(logId: String) {
        deleteLog(logId)
    }

    suspend fun skipToday(rhythmId: String, today: Int) {
        dao.updateSkippedOn(rhythmId, today)
        onDataChanged()
    }

    suspend fun undoSkip(rhythmId: String, previousSkippedOn: Int?) {
        dao.updateSkippedOn(rhythmId, previousSkippedOn)
        onDataChanged()
    }

    /** Pauses from [today] through [untilDay] inclusive. */
    suspend fun pause(rhythmId: String, today: Int, untilDay: Int) {
        dao.pauseMany(listOf(rhythmId), today, untilDay)
        onDataChanged()
    }

    /** Ends a pause so [today] is active again, still crediting the days already paused. */
    suspend fun resume(rhythmId: String, today: Int) {
        val from = dao.getRhythm(rhythmId)?.pausedFrom?.takeIf { it < today }
        dao.updatePause(rhythmId, from, if (from == null) null else today - 1)
        onDataChanged()
    }

    /** Undo for [pause], [resume], and [snoozeDrifting]. */
    suspend fun restorePause(rhythms: List<Rhythm>) {
        rhythms.forEach { dao.updatePause(it.id, it.pausedFrom, it.pausedUntil) }
        onDataChanged()
    }

    suspend fun setHasTag(rhythmId: String, hasTag: Boolean) {
        dao.updateHasTag(rhythmId, hasTag)
        onDataChanged()
    }

    suspend fun acceptOffer(rhythmId: String, suggestedEveryDays: Int) {
        require(suggestedEveryDays >= 2) { "Suggested interval must be at least 2 days." }
        dao.acceptOfferTx(rhythmId, suggestedEveryDays)
        onDataChanged()
    }

    suspend fun undoAcceptOffer(rhythmId: String, previousSuggestHiddenUntil: Int?) {
        dao.undoAcceptOfferTx(rhythmId, previousSuggestHiddenUntil)
        onDataChanged()
    }

    /** Snoozes a learned-rhythm offer for 30 days (inclusive of today + 30). */
    suspend fun hideOffer(rhythmId: String, today: Int) = setOfferHiddenUntil(rhythmId, today + 30)

    suspend fun setOfferHiddenUntil(rhythmId: String, day: Int?) {
        dao.updateSuggestHiddenUntil(rhythmId, day)
        onDataChanged()
    }

    /** Pauses the given drifting rhythms through [untilDay] inclusive. */
    suspend fun snoozeDrifting(rhythmIds: List<String>, today: Int, untilDay: Int) {
        if (rhythmIds.isEmpty()) return
        dao.pauseMany(rhythmIds, today, untilDay)
        onDataChanged()
    }

    suspend fun importStarterPack(
        items: List<Pair<StarterItem, SeedChoice>>,
        today: Int,
    ): List<Rhythm> {
        if (items.isEmpty()) return emptyList()
        val created = items.toRhythms(today)
        dao.upsertRhythms(created.map { it.toEntity() })
        onDataChanged()
        return created
    }

    suspend fun completeOnboarding(
        items: List<Pair<StarterItem, SeedChoice>>,
        reminderOn: Boolean,
        reminderMinute: Int,
        today: Int,
    ) {
        if (items.isNotEmpty()) {
            dao.upsertRhythms(items.toRhythms(today).map { it.toEntity() })
        }
        val updatedSettings = settingsStore.update { current ->
            current.copy(
                onboarded = true,
                reminderOn = reminderOn,
                reminderMinute = reminderMinute.coerceIn(0, 23 * 60 + 59),
            )
        }
        onScheduleChanged(updatedSettings)
        onDataChanged()
    }

    suspend fun exportJson(): String {
        val (currentRhythms, currentLogs) = getSnapshot()
        val currentSettings = settingsStore.current()
        return Backup.encode(
            rhythms = currentRhythms,
            logs = currentLogs,
            settings = currentSettings,
        )
    }

    suspend fun importJson(json: String): Result<Int> {
        val decoded = Backup.decode(json)
        val payload = decoded.getOrElse { return Result.failure(it) }
        // A restore replaces everything, so keep a copy of what is here now. No copy, no restore.
        safetyFile?.let { target ->
            val current = exportJson()
            runCatching {
                val temp = File(target.path + ".tmp")
                temp.writeText(current)
                check(temp.renameTo(target) || (target.delete() && temp.renameTo(target)))
            }.onFailure {
                return Result.failure(IllegalStateException("Couldn't save a safety copy first.", it))
            }
        }
        dao.replaceAll(
            rhythms = payload.rhythms.map { it.toEntity() },
            logs = payload.logs.map { it.toEntity() },
        )
        val effectiveSettings = if (payload.settings != null) {
            settingsStore.replace(payload.settings.copy(onboarded = true))
        } else {
            settingsStore.current()
        }
        // Always reschedule reminders after backup restore so imported reminder prefs take effect.
        onScheduleChanged(effectiveSettings)
        onDataChanged()
        return Result.success(payload.rhythms.size)
    }

    /** Settings such as week start change what the widget shows. */
    fun notifySettingsChanged() = onDataChanged()

    fun hasSafetyCopy(): Boolean = safetyFile?.exists() == true

    fun readSafetyCopy(): String? = safetyFile?.takeIf { it.exists() }?.readText()

    private fun List<Pair<StarterItem, SeedChoice>>.toRhythms(today: Int): List<Rhythm> =
        map { (starter, choice) ->
            Rhythm(
                id = UUID.randomUUID().toString(),
                name = starter.name,
                icon = starter.icon,
                kind = starter.kind,
                everyDays = starter.everyDays,
                perWeek = starter.perWeek,
                tiny = starter.tiny,
                seedDay = seedDayFor(choice, today),
                createdDay = today,
            )
        }
}
