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
import java.util.UUID

class RhythmRepository(
    private val db: RhythmDatabase,
    private val settingsStore: SettingsStore,
    private val onDataChanged: () -> Unit = {},
    private val onScheduleChanged: (Settings) -> Unit = {},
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

    suspend fun pauseUntil(rhythmId: String, untilDay: Int?) {
        dao.updatePausedUntil(rhythmId, untilDay)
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
    suspend fun hideOffer(rhythmId: String, today: Int) {
        dao.updateSuggestHiddenUntil(rhythmId, today + 30)
        onDataChanged()
    }

    /** Pauses the given drifting rhythms through [untilDay] inclusive. */
    suspend fun snoozeDrifting(rhythmIds: List<String>, untilDay: Int) {
        if (rhythmIds.isEmpty()) return
        dao.snoozeMany(rhythmIds, untilDay)
        onDataChanged()
    }

    suspend fun importStarterPack(
        items: List<Pair<StarterItem, SeedChoice>>,
        today: Int,
    ): List<Rhythm> {
        if (items.isEmpty()) return emptyList()
        val created = items.map { (starter, choice) ->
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
            val created = items.map { (starter, choice) ->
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
            dao.upsertRhythms(created.map { it.toEntity() })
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
        dao.replaceAll(
            rhythms = payload.rhythms.map { it.toEntity() },
            logs = payload.logs.map { it.toEntity() },
        )
        val effectiveSettings = if (payload.settings != null) {
            settingsStore.replace(payload.settings)
        } else {
            settingsStore.current()
        }
        // Always reschedule reminders after backup restore so imported reminder prefs take effect.
        onScheduleChanged(effectiveSettings)
        onDataChanged()
        return Result.success(payload.rhythms.size)
    }
}
