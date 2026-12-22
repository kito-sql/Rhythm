package com.rhythm.app.data

import com.rhythm.core.Kind
import com.rhythm.core.Log
import com.rhythm.core.Mode
import com.rhythm.core.Rhythm
import com.rhythm.core.RoomSize
import com.rhythm.core.Source
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class BackupPayload(
    val rhythms: List<Rhythm>,
    val logs: List<Log>,
    val settings: Settings? = null,
    val exportedAtMs: Long? = null,
)

/**
 * Safe JSON backup serializer/deserializer using Android's bundled `org.json`.
 * Never silently returns null — invalid payloads always fail with an explicit error message.
 */
object Backup {
    const val FORMAT = "rhythm-backup"
    const val VERSION = 1

    fun encode(
        rhythms: List<Rhythm>,
        logs: List<Log>,
        settings: Settings? = null,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAt", exportedAtMs)

        val rhythmsArray = JSONArray()
        for (rhythm in rhythms) {
            rhythmsArray.put(
                JSONObject().apply {
                    put("id", rhythm.id)
                    put("name", rhythm.name)
                    put("icon", rhythm.icon)
                    put("kind", rhythm.kind.name)
                    putNullableInt("everyDays", rhythm.everyDays)
                    putNullableInt("perWeek", rhythm.perWeek)
                    putNullableString("tiny", rhythm.tiny)
                    putNullableInt("seedDay", rhythm.seedDay)
                    putNullableInt("pausedFrom", rhythm.pausedFrom)
                    putNullableInt("pausedUntil", rhythm.pausedUntil)
                    putNullableInt("skippedOn", rhythm.skippedOn)
                    putNullableInt("suggestHiddenUntil", rhythm.suggestHiddenUntil)
                    put("hasTag", rhythm.hasTag)
                    put("archived", rhythm.archived)
                    put("createdDay", rhythm.createdDay)
                },
            )
        }
        root.put("rhythms", rhythmsArray)

        val logsArray = JSONArray()
        for (log in logs) {
            logsArray.put(
                JSONObject().apply {
                    put("id", log.id)
                    put("rhythmId", log.rhythmId)
                    put("day", log.day)
                    put("at", log.at)
                    put("mode", log.mode.name)
                    put("source", log.source.name)
                    putNullableString("note", log.note)
                },
            )
        }
        root.put("logs", logsArray)

        if (settings != null) {
            root.put(
                "settings",
                JSONObject().apply {
                    put("onboarded", settings.onboarded)
                    put("defaultRoom", settings.defaultRoom.name)
                    put("reminderOn", settings.reminderOn)
                    put("reminderMinute", settings.reminderMinute)
                    put("theme", settings.theme.name)
                    put("reduceMotion", settings.reduceMotion)
                    putNullableInt("weekStartDayOfWeek", settings.weekStartDayOfWeek)
                },
            )
        }

        return root.toString(2)
    }

    fun decode(json: String): Result<BackupPayload> {
        if (json.isBlank()) {
            return Result.failure(IllegalArgumentException("Backup file is empty."))
        }
        return try {
            val root = JSONObject(json)

            val format = root.optString("format", "")
            if (format != FORMAT) {
                return Result.failure(
                    IllegalArgumentException("Unsupported backup format: expected '$FORMAT'."),
                )
            }

            if (!root.has("version") || root.isNull("version")) {
                return Result.failure(IllegalArgumentException("Backup is missing 'version'."))
            }
            val version = root.getInt("version")
            if (version != VERSION) {
                return Result.failure(
                    IllegalArgumentException("Unsupported backup version: $version (expected $VERSION)."),
                )
            }

            if (!root.has("rhythms") || root.isNull("rhythms")) {
                return Result.failure(IllegalArgumentException("Backup is missing 'rhythms'."))
            }
            if (!root.has("logs") || root.isNull("logs")) {
                return Result.failure(IllegalArgumentException("Backup is missing 'logs'."))
            }

            val rhythmsArray = root.getJSONArray("rhythms")
            val rhythms = ArrayList<Rhythm>(rhythmsArray.length())
            val rhythmIds = HashSet<String>(rhythmsArray.length())

            for (i in 0 until rhythmsArray.length()) {
                val obj = rhythmsArray.getJSONObject(i)
                val id = obj.requireNonBlankString("id", "rhythms[$i]")
                if (!rhythmIds.add(id)) {
                    return Result.failure(IllegalArgumentException("Duplicate rhythm id '$id' in backup."))
                }
                val name = obj.requireNonBlankString("name", "rhythms[$i]")
                val icon = obj.optString("icon", "circle")
                val rawKind = obj.requireNonBlankString("kind", "rhythms[$i]")
                val kind = parseStrictEnum<Kind>(rawKind, "rhythms[$i].kind")

                val everyDays = obj.optNullableInt("everyDays", "rhythms[$i]")
                val perWeek = obj.optNullableInt("perWeek", "rhythms[$i]")
                when (kind) {
                    Kind.EVERY_N_DAYS -> if (everyDays == null || everyDays < 1) {
                        return Result.failure(
                            IllegalArgumentException("rhythms[$i].everyDays must be >= 1 for EVERY_N_DAYS."),
                        )
                    }
                    Kind.PER_WEEK -> if (perWeek == null || perWeek !in 1..7) {
                        return Result.failure(
                            IllegalArgumentException("rhythms[$i].perWeek must be 1..7 for PER_WEEK."),
                        )
                    }
                    Kind.JUST_LOG -> Unit
                }

                rhythms.add(
                    Rhythm(
                        id = id,
                        name = name,
                        icon = icon,
                        kind = kind,
                        everyDays = everyDays,
                        perWeek = perWeek,
                        tiny = obj.optNullableString("tiny"),
                        seedDay = obj.optNullableInt("seedDay", "rhythms[$i]"),
                        pausedFrom = obj.optNullableInt("pausedFrom", "rhythms[$i]"),
                        pausedUntil = obj.optNullableInt("pausedUntil", "rhythms[$i]"),
                        skippedOn = obj.optNullableInt("skippedOn", "rhythms[$i]"),
                        suggestHiddenUntil = obj.optNullableInt("suggestHiddenUntil", "rhythms[$i]"),
                        hasTag = obj.optBoolean("hasTag", false),
                        archived = obj.optBoolean("archived", false),
                        createdDay = obj.optInt("createdDay", 0),
                    ),
                )
            }

            val logsArray = root.getJSONArray("logs")
            val logs = ArrayList<Log>(logsArray.length())
            val logIds = HashSet<String>(logsArray.length())

            for (i in 0 until logsArray.length()) {
                val obj = logsArray.getJSONObject(i)
                val id = obj.requireNonBlankString("id", "logs[$i]")
                if (!logIds.add(id)) {
                    return Result.failure(IllegalArgumentException("Duplicate log id '$id' in backup."))
                }
                val rhythmId = obj.requireNonBlankString("rhythmId", "logs[$i]")
                if (rhythmId !in rhythmIds) {
                    return Result.failure(
                        IllegalArgumentException("logs[$i].rhythmId '$rhythmId' does not match any rhythm."),
                    )
                }
                if (!obj.has("day") || obj.isNull("day")) {
                    return Result.failure(IllegalArgumentException("logs[$i] is missing 'day'."))
                }
                val day = obj.getInt("day")
                if (!obj.has("at") || obj.isNull("at")) {
                    return Result.failure(IllegalArgumentException("logs[$i] is missing 'at'."))
                }
                val at = obj.getLong("at")
                val mode = parseStrictEnum<Mode>(obj.requireNonBlankString("mode", "logs[$i]"), "logs[$i].mode")
                val source = parseStrictEnum<Source>(obj.requireNonBlankString("source", "logs[$i]"), "logs[$i].source")

                logs.add(
                    Log(
                        id = id,
                        rhythmId = rhythmId,
                        day = day,
                        at = at,
                        mode = mode,
                        source = source,
                        note = obj.optNullableString("note"),
                    ),
                )
            }

            val settings = if (root.has("settings") && !root.isNull("settings")) {
                parseSettings(root.getJSONObject("settings"))
            } else {
                null
            }

            Result.success(
                BackupPayload(
                    rhythms = rhythms,
                    logs = logs,
                    settings = settings,
                    exportedAtMs = root.optLong("exportedAt", 0L).takeIf { it > 0L },
                ),
            )
        } catch (e: JSONException) {
            Result.failure(IllegalArgumentException("Invalid backup JSON: ${e.message}", e))
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        }
    }

    private fun parseSettings(obj: JSONObject): Settings {
        val defaultRoom = if (obj.has("defaultRoom") && !obj.isNull("defaultRoom")) {
            parseStrictEnum<RoomSize>(obj.getString("defaultRoom"), "settings.defaultRoom")
        } else {
            RoomSize.NORMAL
        }
        val theme = if (obj.has("theme") && !obj.isNull("theme")) {
            parseStrictEnum<AppTheme>(obj.getString("theme"), "settings.theme")
        } else {
            AppTheme.LIGHT
        }
        val reminderMinute = obj.optInt("reminderMinute", 9 * 60).coerceIn(0, 23 * 60 + 59)
        val weekStart = obj.optNullableInt("weekStartDayOfWeek", "settings")?.also {
            if (it !in 1..7) {
                throw IllegalArgumentException("settings.weekStartDayOfWeek must be 1..7.")
            }
        }
        return Settings(
            onboarded = obj.optBoolean("onboarded", true),
            defaultRoom = defaultRoom,
            reminderOn = obj.optBoolean("reminderOn", true),
            reminderMinute = reminderMinute,
            theme = theme,
            reduceMotion = obj.optBoolean("reduceMotion", false),
            weekStartDayOfWeek = weekStart,
        )
    }

    private fun JSONObject.putNullableInt(key: String, value: Int?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.putNullableString(key: String, value: String?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.requireNonBlankString(key: String, context: String): String {
        if (!has(key) || isNull(key)) {
            throw IllegalArgumentException("$context is missing '$key'.")
        }
        val value = get(key)
        if (value !is String || value.isBlank()) {
            throw IllegalArgumentException("$context.$key must be a non-empty string.")
        }
        return value
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key)

    private fun JSONObject.optNullableInt(key: String, context: String): Int? {
        if (!has(key) || isNull(key)) return null
        return try {
            getInt(key)
        } catch (e: JSONException) {
            throw IllegalArgumentException("$context.$key must be an integer.", e)
        }
    }

    private inline fun <reified T : Enum<T>> parseStrictEnum(raw: String, field: String): T =
        try {
            enumValueOf<T>(raw)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid value '$raw' for $field.", e)
        }
}
