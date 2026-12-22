package com.rhythm.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.rhythm.core.Kind
import com.rhythm.core.Log
import com.rhythm.core.Mode
import com.rhythm.core.Rhythm
import com.rhythm.core.Source

@Entity(tableName = "rhythms")
data class RhythmEntity(
    @PrimaryKey val id: String,
    val name: String,
    val icon: String,
    val kind: String,
    val everyDays: Int? = null,
    val perWeek: Int? = null,
    val tiny: String? = null,
    val seedDay: Int? = null,
    val pausedFrom: Int? = null,
    val pausedUntil: Int? = null,
    val skippedOn: Int? = null,
    val suggestHiddenUntil: Int? = null,
    val hasTag: Boolean = false,
    val archived: Boolean = false,
    val createdDay: Int = 0,
) {
    fun toDomain(): Rhythm = Rhythm(
        id = id,
        name = name,
        icon = icon,
        kind = parseEnumOrDefault(kind, Kind.EVERY_N_DAYS),
        everyDays = everyDays,
        perWeek = perWeek,
        tiny = tiny,
        seedDay = seedDay,
        pausedFrom = pausedFrom,
        pausedUntil = pausedUntil,
        skippedOn = skippedOn,
        suggestHiddenUntil = suggestHiddenUntil,
        hasTag = hasTag,
        archived = archived,
        createdDay = createdDay,
    )
}

@Entity(
    tableName = "logs",
    foreignKeys = [
        ForeignKey(
            entity = RhythmEntity::class,
            parentColumns = ["id"],
            childColumns = ["rhythmId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["rhythmId"]),
        Index(value = ["day"]),
    ],
)
data class LogEntity(
    @PrimaryKey val id: String,
    val rhythmId: String,
    val day: Int,
    val at: Long,
    val mode: String,
    val source: String,
    val note: String? = null,
) {
    fun toDomain(): Log = Log(
        id = id,
        rhythmId = rhythmId,
        day = day,
        at = at,
        mode = parseEnumOrDefault(mode, Mode.FULL),
        source = parseEnumOrDefault(source, Source.APP),
        note = note,
    )
}

fun Rhythm.toEntity(): RhythmEntity = RhythmEntity(
    id = id,
    name = name,
    icon = icon,
    kind = kind.name,
    everyDays = everyDays,
    perWeek = perWeek,
    tiny = tiny,
    seedDay = seedDay,
    pausedFrom = pausedFrom,
    pausedUntil = pausedUntil,
    skippedOn = skippedOn,
    suggestHiddenUntil = suggestHiddenUntil,
    hasTag = hasTag,
    archived = archived,
    createdDay = createdDay,
)

fun Log.toEntity(): LogEntity = LogEntity(
    id = id,
    rhythmId = rhythmId,
    day = day,
    at = at,
    mode = mode.name,
    source = source.name,
    note = note,
)

private inline fun <reified T : Enum<T>> parseEnumOrDefault(raw: String, default: T): T =
    runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
