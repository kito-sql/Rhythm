package com.rhythm.core

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Kotlin domain engine for Rhythm.
 *
 * ZERO Android imports are permitted in `:core:rhythm`.
 * All calendar arithmetic uses local epoch days (`Int`, matching `LocalDate.toEpochDay().toInt()`).
 */

/**
 * Day offset (inclusive) when an `EVERY_N_DAYS` rhythm enters [Freshness.DUE_SOON].
 *
 * The lead-in is 20% of the interval, at least 1 day and at most [MAX_LEAD_DAYS], so a
 * twice-a-year rhythm does not ask for attention for over a month.
 * Examples: `2 -> 1`, `3 -> 2`, `5 -> 4`, `14 -> 11`, `30 -> 24`, `180 -> 173`.
 */
fun soonFrom(everyDays: Int): Int {
    val n = everyDays.coerceAtLeast(1)
    return (n - (n * 0.2).roundToInt().coerceIn(1, MAX_LEAD_DAYS)).coerceAtLeast(0)
}

/** Longest "due soon" lead-in for any interval. */
const val MAX_LEAD_DAYS = 7

/** Converts an onboarding "When did you last do this?" answer into an initial seed epoch day. */
fun seedDayFor(choice: SeedChoice, today: Int): Int? = when (choice) {
    SeedChoice.TODAY -> today
    SeedChoice.ABOUT_A_WEEK_AGO -> today - 7
    SeedChoice.ABOUT_A_MONTH_AGO -> today - 30
    SeedChoice.NOT_SURE -> null
}

/**
 * Returns the epoch day of the most recent occurrence of [weekStart] on or before [today].
 * Uses pure proleptic Gregorian `LocalDate` arithmetic (no timezone or DST drift).
 */
fun weekStartDayFor(today: Int, weekStart: DayOfWeek): Int {
    val todayDow = LocalDate.ofEpochDay(today.toLong()).dayOfWeek
    val offset = (todayDow.value - weekStart.value + 7) % 7
    return today - offset
}

/**
 * Computes the complete Today snapshot for the app, reminders, and Glance widget.
 *
 * - Archived rhythms are completely excluded.
 * - Paused rhythms (`isPausedOn(today)`) are frozen and excluded from all lists and counts.
 * - Skipped rhythms (`isSkippedOn(today)`) are excluded from actionable lists, counts, widget,
 *   and reminders until tomorrow without writing a log.
 * - Header invariant: `needCount + calmCount == driftingCount + dueSoonCount + freshCount`.
 */
fun todaySummary(
    rhythms: List<Rhythm>,
    logs: List<Log>,
    today: Int,
    weekStart: DayOfWeek,
    room: RoomSize,
): TodayPlan {
    val weekStartDay = weekStartDayFor(today, weekStart)
    val todayWeekIndex = today - weekStartDay
    val logsByRhythm = logs
        .asSequence()
        .filter { it.day <= today }
        .groupBy { it.rhythmId }

    val activeItems = rhythms
        .asSequence()
        .filter { !it.archived && !it.isPausedOn(today) && !it.isSkippedOn(today) }
        .map { rhythm ->
            evaluateItem(
                rhythm = rhythm,
                rhythmLogs = logsByRhythm[rhythm.id].orEmpty(),
                today = today,
                weekStartDay = weekStartDay,
                todayWeekIndex = todayWeekIndex,
            )
        }
        .toList()

    val allActionable = activeItems
        .filter { it.freshness.isActionable() && !(it.rhythm.kind == Kind.PER_WEEK && it.daysSinceLast == 0) }
        .sortedWith(actionableComparator)

    val visibleItems = allActionable.take(room.limit)
    val waitingCount = (allActionable.size - visibleItems.size).coerceAtLeast(0)

    val waitingDueCount = allActionable.drop(visibleItems.size).count { it.freshness.isDueNow }

    val driftingCount = activeItems.count { it.freshness == Freshness.DRIFTING }
    val dueSoonCount = activeItems.count {
        it.freshness == Freshness.DUE_SOON || it.freshness == Freshness.DUE_TODAY
    }
    val freshCount = activeItems.count { !it.freshness.needsAttention }
    val needCount = driftingCount + dueSoonCount
    val calmCount = freshCount
    val driftingItems = allActionable.filter { it.freshness == Freshness.DRIFTING }

    val mostRecentAnyLogDay = logs
        .asSequence()
        .filter { it.day <= today }
        .maxOfOrNull { it.day }

    // Never false-trigger on day-1 onboarding when zero logs exist yet.
    val easeBackInSuggested = mostRecentAnyLogDay != null &&
        (today - mostRecentAnyLogDay) >= 2 &&
        driftingItems.isNotEmpty()

    return TodayPlan(
        today = today,
        weekStart = weekStart,
        room = room,
        items = visibleItems,
        allActionableItems = allActionable,
        waitingCount = waitingCount,
        waitingDueCount = waitingDueCount,
        needCount = needCount,
        calmCount = calmCount,
        driftingCount = driftingCount,
        dueSoonCount = dueSoonCount,
        freshCount = freshCount,
        easeBackInSuggested = easeBackInSuggested,
        driftingItems = driftingItems,
    )
}

/**
 * Generates learned-rhythm offers for steady [Kind.JUST_LOG] rhythms.
 *
 * Exact rules (from plan + `REVIEW.md`):
 * - Excludes archived rhythms, rhythms paused on [today], and rhythms snoozed via
 *   `suggestHiddenUntil != null && today <= suggestHiddenUntil`.
 * - Deduplicates log days (`<= today`) and sorts ascending; requires at least 3 distinct days.
 * - Evaluates the most recent 3 distinct logged days (`takeLast(3)` -> 2 gaps), matching the
 *   UI copy "learned from your last 3 logs" while ignoring stale early outliers.
 * - Requires `median >= 2.0` and every gap within `±30%` of the median.
 * - Sorted deterministically: most recently logged first, then name, then id.
 */
fun learnedOffers(
    rhythms: List<Rhythm>,
    logs: List<Log>,
    today: Int,
): List<Offer> {
    val daysByRhythm = logs
        .asSequence()
        .filter { it.day <= today }
        .groupBy { it.rhythmId }
        .mapValues { (_, entries) -> entries.map { it.day }.distinct().sorted() }

    data class Candidate(val lastDay: Int, val offer: Offer)

    return rhythms
        .asSequence()
        .filter { rhythm ->
            rhythm.kind == Kind.JUST_LOG &&
                !rhythm.archived &&
                !rhythm.isPausedOn(today) &&
                (rhythm.suggestHiddenUntil == null || today > rhythm.suggestHiddenUntil)
        }
        .mapNotNull { rhythm ->
            val distinctDays = daysByRhythm[rhythm.id].orEmpty()
            if (distinctDays.size < 3) return@mapNotNull null

            val window = distinctDays.takeLast(3)
            val gaps = window.zipWithNext { older, newer -> newer - older }
            val median = medianOf(gaps)
            if (median < 2.0) return@mapNotNull null

            val maxDeviation = 0.30 * median + 1e-9
            if (!gaps.all { abs(it - median) <= maxDeviation }) return@mapNotNull null

            val suggestedEveryDays = median.roundToInt().coerceAtLeast(2)
            Candidate(
                lastDay = window.last(),
                offer = Offer(
                    rhythm = rhythm,
                    suggestedEveryDays = suggestedEveryDays,
                    sampleLogCount = window.size,
                    gaps = gaps,
                    message = "${rhythm.name}: about every $suggestedEveryDays days.",
                ),
            )
        }
        .sortedWith(
            compareByDescending<Candidate> { it.lastDay }
                .thenBy { it.offer.rhythm.name.lowercase() }
                .thenBy { it.offer.rhythm.id },
        )
        .map { it.offer }
        .toList()
}

/**
 * Computes the Week tab summary for the calendar week containing [today].
 *
 * - `quotaItems` includes all non-archived, non-paused `PER_WEEK` rhythms (including completed
 *   and today-skipped ones so weekly progress stays accurate).
 * - `fullCount`, `tinyCount`, and `totalLogs` count all logs in `[weekStartDay, min(today, weekEndDay)]`.
 */
fun weekSummary(
    rhythms: List<Rhythm>,
    logs: List<Log>,
    today: Int,
    weekStart: DayOfWeek,
): WeekSummary {
    val weekStartDay = weekStartDayFor(today, weekStart)
    val weekEndDay = weekStartDay + 6
    val todayWeekIndex = today - weekStartDay

    val logsByRhythm = logs
        .asSequence()
        .filter { it.day <= today }
        .groupBy { it.rhythmId }

    val quotaItems = rhythms
        .asSequence()
        .filter { it.kind == Kind.PER_WEEK && !it.archived && !it.isPausedOn(today) }
        .map { rhythm ->
            evaluatePerWeek(
                rhythm = rhythm,
                rhythmLogs = logsByRhythm[rhythm.id].orEmpty(),
                today = today,
                weekStartDay = weekStartDay,
                todayWeekIndex = todayWeekIndex,
            )
        }
        .sortedWith(quotaComparator)
        .toList()

    val effectiveEnd = minOf(today, weekEndDay)
    val weekLogs = logs.filter { it.day in weekStartDay..effectiveEnd }
    val fullCount = weekLogs.count { it.mode == Mode.FULL }
    val tinyCount = weekLogs.count { it.mode == Mode.TINY }
    val totalLogs = fullCount + tinyCount

    val plan = todaySummary(rhythms, logs, today, weekStart, RoomSize.FULL)
    val driftingEveryN = plan.driftingItems
        .filter { it.rhythm.kind == Kind.EVERY_N_DAYS && it.dueInDays != null && it.dueInDays < 0 }
        .sortedWith(
            compareBy<TodayItem> { it.dueInDays }
                .thenByDescending { it.daysSinceLast ?: -1 }
                .thenBy { it.rhythm.name.lowercase() }
                .thenBy { it.rhythm.id },
        )

    val mostDriftedItem = driftingEveryN.firstOrNull() ?: plan.driftingItems.firstOrNull()
    val mostDriftedRhythm = mostDriftedItem?.rhythm
    val mostDriftedDaysLate = if (
        mostDriftedItem?.rhythm?.kind == Kind.EVERY_N_DAYS &&
        mostDriftedItem.dueInDays != null
    ) {
        (-mostDriftedItem.dueInDays).coerceAtLeast(0)
    } else {
        0
    }

    val summaryLine = when {
        mostDriftedRhythm != null && mostDriftedDaysLate > 0 ->
            "${mostDriftedRhythm.name} drifted most ($mostDriftedDaysLate ${dayWord(mostDriftedDaysLate)} late)."
        mostDriftedRhythm != null ->
            "${mostDriftedRhythm.name} drifted behind this week."
        totalLogs > 0 ->
            "Everything stayed on rhythm this week."
        else ->
            "No logs yet this week."
    }

    return WeekSummary(
        weekStartDay = weekStartDay,
        weekEndDay = weekEndDay,
        quotaItems = quotaItems,
        fullCount = fullCount,
        tinyCount = tinyCount,
        totalLogs = totalLogs,
        mostDriftedRhythm = mostDriftedRhythm,
        mostDriftedDaysLate = mostDriftedDaysLate,
        summaryLine = summaryLine,
    )
}

/**
 * The 3 curated onboarding starter packs from the Rhythm product plan.
 * Intentionally excludes daily micro-habits such as "drink water".
 */
fun starterPacks(): List<StarterPack> = listOf(
    StarterPack(
        id = "home_reset",
        title = "Home reset",
        description = "Chores that repeat every few days or weeks.",
        items = listOf(
            StarterItem(name = "Wash sheets", icon = "bed", kind = Kind.EVERY_N_DAYS, everyDays = 14),
            StarterItem(name = "Water plants", icon = "potted_plant", kind = Kind.EVERY_N_DAYS, everyDays = 5),
            StarterItem(name = "Vacuum", icon = "cleaning_services", kind = Kind.EVERY_N_DAYS, everyDays = 7),
            StarterItem(name = "Clean the sink drain", icon = "plumbing", kind = Kind.EVERY_N_DAYS, everyDays = 14),
            StarterItem(name = "Fridge clear-out", icon = "kitchen", kind = Kind.EVERY_N_DAYS, everyDays = 14),
            StarterItem(name = "Recycling out", icon = "recycling", kind = Kind.EVERY_N_DAYS, everyDays = 7),
        ),
    ),
    StarterPack(
        id = "body_basics",
        title = "Body basics",
        description = "Gentle movement and periodic upkeep.",
        items = listOf(
            StarterItem(name = "Walk", icon = "directions_walk", kind = Kind.PER_WEEK, perWeek = 3, tiny = "5 min"),
            StarterItem(name = "Stretch", icon = "self_improvement", kind = Kind.PER_WEEK, perWeek = 2, tiny = "2 min"),
            StarterItem(name = "Haircut", icon = "content_cut", kind = Kind.EVERY_N_DAYS, everyDays = 30),
            StarterItem(name = "Dentist", icon = "dentistry", kind = Kind.EVERY_N_DAYS, everyDays = 180),
        ),
    ),
    StarterPack(
        id = "adult_admin",
        title = "Adult admin",
        description = "Easy-to-forget maintenance and check-ins.",
        items = listOf(
            StarterItem(name = "Back up phone", icon = "smartphone", kind = Kind.EVERY_N_DAYS, everyDays = 30),
            StarterItem(name = "Check subscriptions", icon = "receipt_long", kind = Kind.EVERY_N_DAYS, everyDays = 30),
            StarterItem(name = "Check document expiry dates", icon = "badge", kind = Kind.EVERY_N_DAYS, everyDays = 90),
            StarterItem(name = "Car oil and tyres", icon = "directions_car", kind = Kind.EVERY_N_DAYS, everyDays = 90),
            StarterItem(name = "Call family", icon = "call", kind = Kind.EVERY_N_DAYS, everyDays = 10, tiny = "Voice note"),
        ),
    ),
)

// ---------------------------------------------------------------------------
// Internal evaluation helpers
// ---------------------------------------------------------------------------

/**
 * Display state for one rhythm regardless of whether it is paused or skipped, for lists that
 * show everything (Rhythms tab, Quick Log).
 */
fun displayItem(
    rhythm: Rhythm,
    rhythmLogs: List<Log>,
    today: Int,
    weekStart: DayOfWeek,
): TodayItem {
    val weekStartDay = weekStartDayFor(today, weekStart)
    return evaluateItem(rhythm, rhythmLogs.filter { it.day <= today }, today, weekStartDay, today - weekStartDay)
}

private fun evaluateItem(
    rhythm: Rhythm,
    rhythmLogs: List<Log>,
    today: Int,
    weekStartDay: Int,
    todayWeekIndex: Int,
): TodayItem = when (rhythm.kind) {
    Kind.EVERY_N_DAYS -> evaluateEveryNDays(rhythm, rhythmLogs, today, todayWeekIndex)
    Kind.PER_WEEK -> evaluatePerWeek(rhythm, rhythmLogs, today, weekStartDay, todayWeekIndex)
    Kind.JUST_LOG -> evaluateJustLog(rhythm, rhythmLogs, today, todayWeekIndex)
}

private fun evaluateEveryNDays(
    rhythm: Rhythm,
    rhythmLogs: List<Log>,
    today: Int,
    todayWeekIndex: Int,
): TodayItem {
    val everyDays = (rhythm.everyDays ?: 1).coerceAtLeast(1)
    val distinctDaysDesc = rhythmLogs.map { it.day }.distinct().sortedDescending()
    val recentLogDaysAgo = distinctDaysDesc.map { today - it }
    val lastLogDay = distinctDaysDesc.firstOrNull()
    val validSeed = rhythm.seedDay?.takeIf { it <= today }
    val lastAnchor = when {
        lastLogDay != null && validSeed != null -> max(lastLogDay, validSeed)
        lastLogDay != null -> lastLogDay
        else -> validSeed
    }

    val everyPrefix = if (everyDays == 1) "Every day" else "Every $everyDays days"

    if (lastAnchor == null) {
        // Nobody knows when this was last done, so don't open with a pile of "due" chores: it stays
        // visible but calm for one interval after it was added, and only then becomes due.
        val age = today - rhythm.createdDay - rhythm.pausedDaysBetween(rhythm.createdDay + 1, today)
        return TodayItem(
            rhythm = rhythm,
            freshness = if (age < everyDays) Freshness.ON_TRACK else Freshness.DUE_TODAY,
            daysSinceLast = null,
            dueInDays = null,
            todayWeekIndex = todayWeekIndex,
            recentLogDaysAgo = recentLogDaysAgo,
            missedYesterday = false,
            statusLabel = "$everyPrefix · not logged yet",
        )
    }

    val daysSince = today - lastAnchor
    // Paused days are frozen: they never bring the due date closer.
    val countedDays = daysSince - rhythm.pausedDaysBetween(lastAnchor + 1, today)
    val dueIn = everyDays - countedDays
    val leadStart = soonFrom(everyDays)

    val freshness = when {
        everyDays <= 1 && daysSince == 0 -> Freshness.FRESH
        countedDays < leadStart -> Freshness.FRESH
        countedDays < everyDays -> Freshness.DUE_SOON
        countedDays == everyDays -> Freshness.DUE_TODAY
        else -> Freshness.DRIFTING
    }

    val missedYesterday = countedDays - 1 >= everyDays

    val statusLabel = when (freshness) {
        Freshness.DRIFTING -> {
            val late = -dueIn
            "$everyPrefix · $late ${dayWord(late)} late"
        }
        Freshness.DUE_TODAY -> "$everyPrefix · due today"
        Freshness.DUE_SOON ->
            if (dueIn == 1) "$everyPrefix · due tomorrow"
            else "$everyPrefix · due in $dueIn days"
        else ->
            if (daysSince == 0) "$everyPrefix · done today"
            else "$everyPrefix · $daysSince ${dayWord(daysSince)} ago"
    }

    return TodayItem(
        rhythm = rhythm,
        freshness = freshness,
        daysSinceLast = daysSince,
        dueInDays = dueIn,
        todayWeekIndex = todayWeekIndex,
        recentLogDaysAgo = recentLogDaysAgo,
        missedYesterday = missedYesterday,
        statusLabel = statusLabel,
    )
}

private fun evaluatePerWeek(
    rhythm: Rhythm,
    rhythmLogs: List<Log>,
    today: Int,
    weekStartDay: Int,
    todayWeekIndex: Int,
): TodayItem {
    val target = (rhythm.perWeek ?: 1).coerceIn(1, 7)
    val weekEndDay = weekStartDay + 6
    val daysLeft = 7 - todayWeekIndex // Inclusive of today (1..7)

    val distinctDaysDesc = rhythmLogs.map { it.day }.distinct().sortedDescending()
    val recentLogDaysAgo = distinctDaysDesc.map { today - it }
    val loggedDaysInWeek = distinctDaysDesc
        .filter { it in weekStartDay..minOf(today, weekEndDay) }
        .toSet()

    val weekDaysDone = (0..6).map { offset -> (weekStartDay + offset) in loggedDaysInWeek }
    val doneCount = loggedDaysInWeek.size
    val remaining = (target - doneCount).coerceAtLeast(0)

    val loggedToday = today in loggedDaysInWeek
    // Added or paused mid-week: the full target may never have been reachable, so it can't be "late".
    val isPartialWeek = rhythm.createdDay > weekStartDay || rhythm.pausedDaysBetween(weekStartDay, today) > 0

    val freshness = when {
        doneCount >= target -> Freshness.DONE
        loggedToday -> Freshness.ON_TRACK // Nothing more to do until tomorrow.
        remaining > daysLeft && !isPartialWeek -> Freshness.DRIFTING
        remaining >= daysLeft -> Freshness.DUE_TODAY
        else -> Freshness.ON_TRACK
    }

    val doneBeforeToday = loggedDaysInWeek.count { it < today }
    val remainingYesterday = (target - doneBeforeToday).coerceAtLeast(0)
    val daysLeftYesterday = daysLeft + 1
    val missedYesterday = todayWeekIndex > 0 && !isPartialWeek && !loggedToday &&
        (today - 1) !in loggedDaysInWeek &&
        remaining > 0 &&
        remainingYesterday >= daysLeftYesterday

    val statusSuffix = when (freshness) {
        Freshness.DONE -> "done"
        Freshness.DRIFTING -> "drifting"
        Freshness.DUE_TODAY -> "due today"
        else -> if (loggedToday) "logged today" else "on track"
    }

    return TodayItem(
        rhythm = rhythm,
        freshness = freshness,
        daysSinceLast = distinctDaysDesc.firstOrNull()?.let { today - it },
        dueInDays = null,
        weekDoneCount = doneCount,
        weekTarget = target,
        weekDaysDone = weekDaysDone,
        todayWeekIndex = todayWeekIndex,
        recentLogDaysAgo = recentLogDaysAgo,
        missedYesterday = missedYesterday,
        statusLabel = "$doneCount of $target this week · $statusSuffix",
    )
}

private fun evaluateJustLog(
    rhythm: Rhythm,
    rhythmLogs: List<Log>,
    today: Int,
    todayWeekIndex: Int,
): TodayItem {
    val distinctDaysDesc = rhythmLogs.map { it.day }.distinct().sortedDescending()
    val recentLogDaysAgo = distinctDaysDesc.map { today - it }
    val lastLogDay = distinctDaysDesc.firstOrNull()
    val validSeed = rhythm.seedDay?.takeIf { it <= today }
    val lastAnchor = when {
        lastLogDay != null && validSeed != null -> max(lastLogDay, validSeed)
        lastLogDay != null -> lastLogDay
        else -> validSeed
    }
    val daysSince = lastAnchor?.let { today - it }
    val statusLabel = when (daysSince) {
        null -> "No logs yet"
        0 -> "Logged today"
        1 -> "1 day ago"
        else -> "$daysSince days ago"
    }

    return TodayItem(
        rhythm = rhythm,
        freshness = Freshness.JUST_LOG,
        daysSinceLast = daysSince,
        dueInDays = null,
        todayWeekIndex = todayWeekIndex,
        recentLogDaysAgo = recentLogDaysAgo,
        missedYesterday = false,
        statusLabel = statusLabel,
    )
}

private fun Freshness.isActionable(): Boolean =
    this == Freshness.DRIFTING ||
        this == Freshness.DUE_TODAY ||
        this == Freshness.DUE_SOON ||
        this == Freshness.ON_TRACK

private fun Freshness.urgencyRank(): Int = when (this) {
    Freshness.DRIFTING -> 0
    Freshness.DUE_TODAY -> 1
    Freshness.DUE_SOON -> 2
    Freshness.ON_TRACK -> 3
    Freshness.FRESH -> 4
    Freshness.DONE -> 5
    Freshness.JUST_LOG -> 6
}

private val actionableComparator: Comparator<TodayItem> =
    compareBy<TodayItem> { it.freshness.urgencyRank() }
        .thenByDescending { it.missedYesterday }
        .thenBy { it.dueInDays ?: Int.MAX_VALUE }
        .thenByDescending { (it.weekTarget ?: 0) - it.weekDoneCount }
        .thenByDescending { it.daysSinceLast ?: -1 }
        .thenBy { it.rhythm.name.lowercase() }
        .thenBy { it.rhythm.id }

private val quotaComparator: Comparator<TodayItem> =
    compareBy<TodayItem> { it.freshness.urgencyRank() }
        .thenByDescending { (it.weekTarget ?: 0) - it.weekDoneCount }
        .thenBy { it.rhythm.name.lowercase() }
        .thenBy { it.rhythm.id }

private fun medianOf(values: List<Int>): Double {
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) {
        sorted[mid].toDouble()
    } else {
        (sorted[mid - 1] + sorted[mid]) / 2.0
    }
}

private fun dayWord(count: Int): String = if (count == 1) "day" else "days"
