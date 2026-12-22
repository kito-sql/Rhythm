package com.rhythm.app.ui.components

import android.content.Context
import android.text.format.DateFormat
import android.provider.Settings as AndroidSettings
import com.rhythm.core.Kind
import com.rhythm.core.RoomSize
import com.rhythm.core.SeedChoice
import com.rhythm.core.StarterItem
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// Built per call so a language change while the app is running takes effect.
private fun LocalDate.formatLocalized(skeleton: String): String {
    val locale = Locale.getDefault()
    return format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))
}

fun formatShortDate(epochDay: Int): String =
    LocalDate.ofEpochDay(epochDay.toLong()).formatLocalized("dMMM")

fun formatLogDate(epochDay: Int, today: Int): String {
    val diff = today - epochDay
    return when (diff) {
        0 -> "Today"
        1 -> "Yesterday"
        in 2..6 -> "$diff days ago"
        else -> {
            val d = LocalDate.ofEpochDay(epochDay.toLong())
            val curYear = LocalDate.ofEpochDay(today.toLong()).year
            d.formatLocalized(if (d.year == curYear) "dMMM" else "dMMMy")
        }
    }
}

/** Follows the phone's 12/24-hour setting. */
fun formatMinutesAsClock(context: Context, minuteOfDay: Int): String {
    val locale = Locale.getDefault()
    val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
    return LocalTime.of((minuteOfDay / 60).coerceIn(0, 23), (minuteOfDay % 60).coerceIn(0, 59))
        .format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))
}

fun formatStarterCadence(item: StarterItem): String = when (item.kind) {
    Kind.EVERY_N_DAYS -> {
        val base = "${item.everyDays ?: 7}d"
        if (item.tiny != null) "$base · tiny ${item.tiny}" else base
    }
    Kind.PER_WEEK -> {
        val base = "${item.perWeek ?: 1}×/wk"
        if (item.tiny != null) "$base · tiny ${item.tiny}" else base
    }
    Kind.JUST_LOG -> "Just log"
}

fun RoomSize.label(): String = when (this) {
    RoomSize.LIGHT -> "Light"
    RoomSize.NORMAL -> "Normal"
    RoomSize.FULL -> "Full"
}

fun SeedChoice.label(): String = when (this) {
    SeedChoice.TODAY -> "Today"
    SeedChoice.ABOUT_A_WEEK_AGO -> "~1 wk ago"
    SeedChoice.ABOUT_A_MONTH_AGO -> "~1 mo ago"
    SeedChoice.NOT_SURE -> "Not sure"
}

/** True when system "Remove animations" is active (`ANIMATOR_DURATION_SCALE == 0`). */
fun areSystemAnimationsDisabled(context: Context): Boolean {
    return try {
        AndroidSettings.Global.getFloat(
            context.contentResolver,
            AndroidSettings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    } catch (_: Exception) {
        false
    }
}
