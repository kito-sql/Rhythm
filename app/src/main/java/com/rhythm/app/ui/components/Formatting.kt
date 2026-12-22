package com.rhythm.app.ui.components

import android.content.Context
import android.provider.Settings as AndroidSettings
import com.rhythm.core.Kind
import com.rhythm.core.RoomSize
import com.rhythm.core.SeedChoice
import com.rhythm.core.StarterItem
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val headerDateFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())
private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val yearDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

fun formatHeaderDate(epochDay: Int): String =
    LocalDate.ofEpochDay(epochDay.toLong()).format(headerDateFormatter)

fun formatShortDate(epochDay: Int): String =
    LocalDate.ofEpochDay(epochDay.toLong()).format(shortDateFormatter)

fun formatLogDate(epochDay: Int, today: Int): String {
    val diff = today - epochDay
    return when (diff) {
        0 -> "Today"
        1 -> "Yesterday"
        in 2..6 -> "$diff days ago"
        else -> {
            val d = LocalDate.ofEpochDay(epochDay.toLong())
            val curYear = LocalDate.ofEpochDay(today.toLong()).year
            if (d.year == curYear) d.format(shortDateFormatter) else d.format(yearDateFormatter)
        }
    }
}

fun formatMinutesAsClock(minuteOfDay: Int): String {
    val h = (minuteOfDay / 60).coerceIn(0, 23)
    val m = (minuteOfDay % 60).coerceIn(0, 59)
    return String.format(Locale.getDefault(), "%02d:%02d", h, m)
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
