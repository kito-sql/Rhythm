package com.rhythm.core

import java.time.DayOfWeek

/**
 * Pure Kotlin domain model for Rhythm.
 *
 * ZERO Android imports are permitted in `:core:rhythm`.
 * All calendar calculations use local epoch days (`Int`, matching `LocalDate.toEpochDay().toInt()`)
 * to avoid timezone and daylight-saving bugs.
 *
 * Expected engine entry points to be implemented in `Engine.kt` (Stage 2):
 * ```kotlin
 * fun soonFrom(everyDays: Int): Int
 * fun todaySummary(
 *     rhythms: List<Rhythm>,
 *     logs: List<Log>,
 *     today: Int,
 *     weekStart: DayOfWeek,
 *     room: RoomSize,
 * ): TodayPlan
 * fun learnedOffers(
 *     rhythms: List<Rhythm>,
 *     logs: List<Log>,
 *     today: Int,
 * ): List<Offer>
 * fun weekSummary(
 *     rhythms: List<Rhythm>,
 *     logs: List<Log>,
 *     today: Int,
 *     weekStart: DayOfWeek,
 * ): WeekSummary
 * fun starterPacks(): List<StarterPack>
 * ```
 */

/** How a rhythm repeats or is tracked. */
enum class Kind {
    /** Repeats every [Rhythm.everyDays] days (e.g., wash sheets every 14 days). */
    EVERY_N_DAYS,

    /** Target of [Rhythm.perWeek] distinct days per calendar week (e.g., walk 3×/wk). */
    PER_WEEK,

    /** Memory log with no schedule (e.g., last haircut); eligible for learned-rhythm offers. */
    JUST_LOG,
}

/** Completion effort logged on a given day. */
enum class Mode {
    FULL,
    TINY,
}

/** Surface that produced a completion log. */
enum class Source {
    APP,
    WIDGET,
    TAG,
    TILE,
}

/**
 * Daily room / capacity cap selected on Today.
 * Named [RoomSize] (rather than `Room`) to avoid colliding with `androidx.room.Room` in `:app`.
 */
enum class RoomSize(val limit: Int) {
    LIGHT(2),
    NORMAL(4),
    FULL(Int.MAX_VALUE),
}

/** Calm freshness state for a rhythm on a given day. */
enum class Freshness {
    /** Within normal interval (`daysSince < soonFrom(everyDays)`). */
    FRESH,

    /** Entering the lead-in window (`soonFrom(everyDays) <= daysSince < everyDays`). */
    DUE_SOON,

    /** Interval hits today (`daysSince == everyDays`) or weekly quota remaining == days left. */
    DUE_TODAY,

    /** Past interval (`daysSince > everyDays`) or weekly quota remaining > days left. */
    DRIFTING,

    /** Weekly quota still has slack, or a new interval rhythm awaiting its first log. Visible but calm. */
    ON_TRACK,

    /** Weekly quota met (`doneCount >= target`). */
    DONE,

    /** Unscheduled memory log (`Kind.JUST_LOG`). Always calm. */
    JUST_LOG,
    ;

    /** True when the rhythm should count toward "need you" in the Today header. */
    val needsAttention: Boolean
        get() = this == DRIFTING || this == DUE_TODAY || this == DUE_SOON

    /** True when the rhythm is due now or late. Only these are worth a notification. */
    val isDueNow: Boolean
        get() = this == DRIFTING || this == DUE_TODAY
}

/** Answer to "When did you last do this?" during onboarding or starter-pack import. */
enum class SeedChoice {
    TODAY,
    ABOUT_A_WEEK_AGO,
    ABOUT_A_MONTH_AGO,
    NOT_SURE,
}

/**
 * Core rhythm definition (mapped to Room entity in `:app`'s `data/` package).
 *
 * All epoch-day fields are local epoch days (`Int`).
 */
data class Rhythm(
    val id: String,
    val name: String,
    val icon: String,
    val kind: Kind,
    val everyDays: Int? = null,
    val perWeek: Int? = null,
    val tiny: String? = null,
    val seedDay: Int? = null,
    /** First day of the latest pause. Kept after the pause ends so paused days never count as late. */
    val pausedFrom: Int? = null,
    val pausedUntil: Int? = null,
    val skippedOn: Int? = null,
    val suggestHiddenUntil: Int? = null,
    val hasTag: Boolean = false,
    val archived: Boolean = false,
    val createdDay: Int = 0,
) {
    /** True when paused on [today] (`pausedUntil` is inclusive). */
    fun isPausedOn(today: Int): Boolean = pausedUntil != null && today <= pausedUntil

    /** Number of paused days inside the inclusive range [first]..[last]. */
    fun pausedDaysBetween(first: Int, last: Int): Int {
        val from = pausedFrom ?: return 0
        val until = pausedUntil ?: return 0
        return (minOf(until, last) - maxOf(from, first) + 1).coerceAtLeast(0)
    }

    /**
     * `pausedFrom` for a pause that begins on [today]. Days from an earlier pause since [lastLogDay]
     * are folded in by starting earlier, so back-to-back pauses are all credited.
     */
    fun pauseStartOn(today: Int, lastLogDay: Int?): Int {
        val anchor = listOfNotNull(lastLogDay, seedDay?.takeIf { it <= today }).maxOrNull() ?: createdDay
        return today - pausedDaysBetween(anchor + 1, today - 1)
    }

    /** True when skipped on [today] (hides from Today until tomorrow without writing a log). */
    fun isSkippedOn(today: Int): Boolean = skippedOn == today
}

/**
 * Single completion entry.
 *
 * [id] MUST always be a random UUID — never derived from a week or month —
 * so logging the same rhythm twice in a week never overwrites an earlier log.
 */
data class Log(
    val id: String,
    val rhythmId: String,
    val day: Int,
    val at: Long,
    val mode: Mode = Mode.FULL,
    val source: Source = Source.APP,
    val note: String? = null,
)

/** Computed display & strip state for one rhythm on Today (or Rhythms / Week). */
data class TodayItem(
    val rhythm: Rhythm,
    val freshness: Freshness,
    /** Days since most recent log or [Rhythm.seedDay]; `null` if neither exists. */
    val daysSinceLast: Int?,
    /**
     * For [Kind.EVERY_N_DAYS]: `everyDays - daysSinceLast`, plus any paused days (negative means late).
     * `null` for [Kind.PER_WEEK] and [Kind.JUST_LOG].
     */
    val dueInDays: Int?,
    /** Distinct logged days in the current week for [Kind.PER_WEEK] (0 otherwise). */
    val weekDoneCount: Int = 0,
    /** Weekly target for [Kind.PER_WEEK] (`null` otherwise). */
    val weekTarget: Int? = null,
    /** 7 booleans ordered from `weekStart` (index 0) through day 6, true if logged on that day. */
    val weekDaysDone: List<Boolean> = emptyList(),
    /** Index (0..6) of `today` inside the current calendar week starting at `weekStart`. */
    val todayWeekIndex: Int = 0,
    /** Recent distinct log ages in days ago, ordered most-recent-first (e.g. `[7, 12, 17, 23]`). */
    val recentLogDaysAgo: List<Int> = emptyList(),
    /** True when an interval rhythm was due/overdue yesterday and not logged ("Never miss twice"). */
    val missedYesterday: Boolean = false,
    /** Plain-language state subtitle (e.g. `"Every 5 days · 2 days late"`, `"0 of 3 this week · on track"`). */
    val statusLabel: String,
)

/** Complete Today screen & widget snapshot produced by `todaySummary(...)`. */
data class TodayPlan(
    val today: Int,
    val weekStart: DayOfWeek,
    val room: RoomSize,
    /** Visible items capped by [room] (ordered: drifting -> due today -> due soon -> on track). */
    val items: List<TodayItem>,
    /** Full ordered actionable list before [room] cap is applied. */
    val allActionableItems: List<TodayItem>,
    /** Number of actionable items deferred past [room] ("X more can wait until tomorrow"). */
    val waitingCount: Int,
    /** How many of [waitingCount] are due today or late, so the UI never says they "can wait". */
    val waitingDueCount: Int = 0,
    /** Count of active rhythms with [Freshness.needsAttention] == true. */
    val needCount: Int,
    /** Count of active rhythms currently calm (`FRESH`, `ON_TRACK`, `DONE`, `JUST_LOG`). */
    val calmCount: Int,
    /** Count of active rhythms in [Freshness.DRIFTING] (meter bar vermilion segment). */
    val driftingCount: Int,
    /** Count of active rhythms in [Freshness.DUE_SOON] or [Freshness.DUE_TODAY] (meter bar orange segment). */
    val dueSoonCount: Int,
    /** Count of active calm rhythms (meter bar white segment). */
    val freshCount: Int,
    /** True after >= 2 days with no logs across any rhythm while >= 1 rhythm is [Freshness.DRIFTING]. */
    val easeBackInSuggested: Boolean = false,
    /** Currently drifting items for the ease-back-in reset sheet. */
    val driftingItems: List<TodayItem> = emptyList(),
)

/** Learned-rhythm suggestion generated from a steady [Kind.JUST_LOG] rhythm. */
data class Offer(
    val rhythm: Rhythm,
    val suggestedEveryDays: Int,
    val sampleLogCount: Int,
    val gaps: List<Int>,
    val message: String,
)

/** Weekly summary rendered on the Week tab. */
data class WeekSummary(
    val weekStartDay: Int,
    val weekEndDay: Int,
    val quotaItems: List<TodayItem>,
    val fullCount: Int,
    val tinyCount: Int,
    val totalLogs: Int,
    val mostDriftedRhythm: Rhythm?,
    val mostDriftedDaysLate: Int,
    val summaryLine: String,
)

/** One editable row template inside a [StarterPack]. */
data class StarterItem(
    val name: String,
    val icon: String,
    val kind: Kind,
    val everyDays: Int? = null,
    val perWeek: Int? = null,
    val tiny: String? = null,
)

/** Curated onboarding pack that inserts normal editable [Rhythm] rows. */
data class StarterPack(
    val id: String,
    val title: String,
    val description: String,
    val items: List<StarterItem>,
)
