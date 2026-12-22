package com.rhythm.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rhythm.core.RoomSize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

enum class AppTheme {
    SYSTEM,
    LIGHT,
    DARK,
}

data class Settings(
    val onboarded: Boolean = false,
    val defaultRoom: RoomSize = RoomSize.NORMAL,
    val reminderOn: Boolean = true,
    val reminderMinute: Int = 9 * 60,
    val theme: AppTheme = AppTheme.LIGHT,
    val reduceMotion: Boolean = false,
    val weekStartDayOfWeek: Int? = null,
)

/**
 * Resolves the effective first day of the week using the device locale when
 * [Settings.weekStartDayOfWeek] is unset.
 */
fun resolveWeekStart(settings: Settings): DayOfWeek {
    val override = settings.weekStartDayOfWeek
    return if (override != null && override in 1..7) {
        DayOfWeek.of(override)
    } else {
        WeekFields.of(Locale.getDefault()).firstDayOfWeek
    }
}

private val Context.rhythmDataStore: DataStore<Preferences> by preferencesDataStore(name = "rhythm_settings")

class SettingsStore(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.rhythmDataStore)

    private object Keys {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val DEFAULT_ROOM = stringPreferencesKey("default_room")
        val REMINDER_ON = booleanPreferencesKey("reminder_on")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val THEME = stringPreferencesKey("theme")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val WEEK_START_DOW = intPreferencesKey("week_start_day_of_week")
    }

    val settings: Flow<Settings> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs -> prefs.toSettings() }

    suspend fun current(): Settings = settings.first()

    suspend fun update(transform: (Settings) -> Settings): Settings {
        var updated = Settings()
        dataStore.edit { prefs ->
            updated = transform(prefs.toSettings()).let { next ->
                next.copy(
                    reminderMinute = next.reminderMinute.coerceIn(0, 23 * 60 + 59),
                    weekStartDayOfWeek = next.weekStartDayOfWeek?.takeIf { it in 1..7 },
                )
            }
            prefs.applySettings(updated)
        }
        return updated
    }

    suspend fun replace(newSettings: Settings): Settings = update { newSettings }

    private fun Preferences.toSettings(): Settings {
        val rawRoom = this[Keys.DEFAULT_ROOM]
        val rawTheme = this[Keys.THEME]
        val rawWeekStart = this[Keys.WEEK_START_DOW]?.takeIf { it in 1..7 }
        return Settings(
            onboarded = this[Keys.ONBOARDED] ?: false,
            defaultRoom = rawRoom?.let { runCatching { RoomSize.valueOf(it) }.getOrNull() } ?: RoomSize.NORMAL,
            reminderOn = this[Keys.REMINDER_ON] ?: true,
            reminderMinute = (this[Keys.REMINDER_MINUTE] ?: (9 * 60)).coerceIn(0, 23 * 60 + 59),
            theme = rawTheme?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() } ?: AppTheme.LIGHT,
            reduceMotion = this[Keys.REDUCE_MOTION] ?: false,
            weekStartDayOfWeek = rawWeekStart,
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.applySettings(s: Settings) {
        this[Keys.ONBOARDED] = s.onboarded
        this[Keys.DEFAULT_ROOM] = s.defaultRoom.name
        this[Keys.REMINDER_ON] = s.reminderOn
        this[Keys.REMINDER_MINUTE] = s.reminderMinute.coerceIn(0, 23 * 60 + 59)
        this[Keys.THEME] = s.theme.name
        this[Keys.REDUCE_MOTION] = s.reduceMotion
        if (s.weekStartDayOfWeek != null && s.weekStartDayOfWeek in 1..7) {
            this[Keys.WEEK_START_DOW] = s.weekStartDayOfWeek
        } else {
            remove(Keys.WEEK_START_DOW)
        }
    }
}
