package com.rhythm.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.rhythm.core.Kind
import kotlinx.coroutines.flow.Flow

@Dao
interface RhythmDao {
    @Query("SELECT * FROM rhythms ORDER BY createdDay ASC, name COLLATE NOCASE ASC")
    fun observeRhythms(): Flow<List<RhythmEntity>>

    @Query("SELECT * FROM logs ORDER BY day DESC, at DESC")
    fun observeLogs(): Flow<List<LogEntity>>

    @Query("SELECT * FROM rhythms ORDER BY createdDay ASC, name COLLATE NOCASE ASC")
    suspend fun getAllRhythms(): List<RhythmEntity>

    @Query("SELECT * FROM logs ORDER BY day DESC, at DESC")
    suspend fun getAllLogs(): List<LogEntity>

    @Query("SELECT * FROM rhythms WHERE id = :id LIMIT 1")
    suspend fun getRhythm(id: String): RhythmEntity?

    @Query("SELECT * FROM logs WHERE id = :id LIMIT 1")
    suspend fun getLog(id: String): LogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRhythm(rhythm: RhythmEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRhythms(rhythms: List<RhythmEntity>)

    @Query("DELETE FROM rhythms WHERE id = :id")
    suspend fun deleteRhythm(id: String)

    @Query("DELETE FROM rhythms")
    suspend fun deleteAllRhythms()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLog(log: LogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(logs: List<LogEntity>)

    @Query("DELETE FROM logs WHERE id = :id")
    suspend fun deleteLog(id: String)

    @Query("DELETE FROM logs")
    suspend fun deleteAllLogs()

    @Query("UPDATE rhythms SET skippedOn = :skippedOn WHERE id = :rhythmId")
    suspend fun updateSkippedOn(rhythmId: String, skippedOn: Int?)

    @Query("UPDATE rhythms SET pausedUntil = :pausedUntil WHERE id = :rhythmId")
    suspend fun updatePausedUntil(rhythmId: String, pausedUntil: Int?)

    @Query("UPDATE rhythms SET hasTag = :hasTag WHERE id = :rhythmId")
    suspend fun updateHasTag(rhythmId: String, hasTag: Boolean)

    @Query("UPDATE rhythms SET suggestHiddenUntil = :hiddenUntil WHERE id = :rhythmId")
    suspend fun updateSuggestHiddenUntil(rhythmId: String, hiddenUntil: Int?)

    @Query("UPDATE rhythms SET kind = :kind, everyDays = :everyDays, perWeek = NULL, suggestHiddenUntil = :hiddenUntil WHERE id = :rhythmId")
    suspend fun updateOfferState(
        rhythmId: String,
        kind: String,
        everyDays: Int?,
        hiddenUntil: Int?,
    )

    @Transaction
    suspend fun acceptOfferTx(rhythmId: String, suggestedEveryDays: Int) {
        updateOfferState(
            rhythmId = rhythmId,
            kind = Kind.EVERY_N_DAYS.name,
            everyDays = suggestedEveryDays.coerceAtLeast(2),
            hiddenUntil = null,
        )
    }

    @Transaction
    suspend fun undoAcceptOfferTx(rhythmId: String, previousSuggestHiddenUntil: Int?) {
        updateOfferState(
            rhythmId = rhythmId,
            kind = Kind.JUST_LOG.name,
            everyDays = null,
            hiddenUntil = previousSuggestHiddenUntil,
        )
    }

    @Transaction
    suspend fun snoozeMany(rhythmIds: List<String>, untilDay: Int) {
        rhythmIds.forEach { id ->
            updatePausedUntil(id, untilDay)
        }
    }

    @Transaction
    suspend fun replaceAll(rhythms: List<RhythmEntity>, logs: List<LogEntity>) {
        deleteAllLogs()
        deleteAllRhythms()
        if (rhythms.isNotEmpty()) {
            upsertRhythms(rhythms)
        }
        if (logs.isNotEmpty()) {
            insertLogs(logs)
        }
    }
}
