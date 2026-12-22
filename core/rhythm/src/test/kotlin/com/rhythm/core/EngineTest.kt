package com.rhythm.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.random.Random

class EngineTest {

    // Monday 2026-12-21 (matches the product plan mock-up date).
    private val monToday = LocalDate.of(2026, 12, 21).toEpochDay().toInt()

    private fun intervalRhythm(
        id: String,
        name: String = id,
        everyDays: Int = 7,
        seedDay: Int? = null,
        pausedUntil: Int? = null,
        skippedOn: Int? = null,
        archived: Boolean = false,
        tiny: String? = null,
    ) = Rhythm(
        id = id,
        name = name,
        icon = "check",
        kind = Kind.EVERY_N_DAYS,
        everyDays = everyDays,
        seedDay = seedDay,
        pausedUntil = pausedUntil,
        skippedOn = skippedOn,
        archived = archived,
        tiny = tiny,
    )

    private fun weeklyRhythm(
        id: String,
        name: String = id,
        perWeek: Int = 3,
        pausedUntil: Int? = null,
        skippedOn: Int? = null,
        archived: Boolean = false,
        tiny: String? = null,
    ) = Rhythm(
        id = id,
        name = name,
        icon = "directions_walk",
        kind = Kind.PER_WEEK,
        perWeek = perWeek,
        pausedUntil = pausedUntil,
        skippedOn = skippedOn,
        archived = archived,
        tiny = tiny,
    )

    private fun justLogRhythm(
        id: String,
        name: String = id,
        seedDay: Int? = null,
        pausedUntil: Int? = null,
        skippedOn: Int? = null,
        suggestHiddenUntil: Int? = null,
        archived: Boolean = false,
    ) = Rhythm(
        id = id,
        name = name,
        icon = "content_cut",
        kind = Kind.JUST_LOG,
        seedDay = seedDay,
        pausedUntil = pausedUntil,
        skippedOn = skippedOn,
        suggestHiddenUntil = suggestHiddenUntil,
        archived = archived,
    )

    private fun log(
        id: String,
        rhythmId: String,
        day: Int,
        mode: Mode = Mode.FULL,
        source: Source = Source.APP,
    ) = Log(
        id = id,
        rhythmId = rhythmId,
        day = day,
        at = day.toLong() * 86_400_000L,
        mode = mode,
        source = source,
    )

    // -----------------------------------------------------------------------
    // soonFrom
    // -----------------------------------------------------------------------

    @Test
    fun soonFromMatchesProductPlan() {
        assertEquals(0, soonFrom(1))
        assertEquals(1, soonFrom(2))
        assertEquals(2, soonFrom(3))
        assertEquals(4, soonFrom(5))
        assertEquals(6, soonFrom(7))
        assertEquals(8, soonFrom(10))
        assertEquals(11, soonFrom(14))
        assertEquals(24, soonFrom(30))
        assertEquals(83, soonFrom(90)) // Lead-in is capped at 7 days
        assertEquals(173, soonFrom(180))
    }

    @Test
    fun soonFromClampsInvalidNonPositiveIntervals() {
        assertEquals(0, soonFrom(0))
        assertEquals(0, soonFrom(-5))
    }

    // -----------------------------------------------------------------------
    // seedDayFor
    // -----------------------------------------------------------------------

    @Test
    fun seedDayForReturnsExpectedAnchorDays() {
        assertEquals(monToday, seedDayFor(SeedChoice.TODAY, monToday))
        assertEquals(monToday - 7, seedDayFor(SeedChoice.ABOUT_A_WEEK_AGO, monToday))
        assertEquals(monToday - 30, seedDayFor(SeedChoice.ABOUT_A_MONTH_AGO, monToday))
        assertNull(seedDayFor(SeedChoice.NOT_SURE, monToday))
    }

    // -----------------------------------------------------------------------
    // EVERY_N_DAYS states & labels
    // -----------------------------------------------------------------------

    @Test
    fun everyNDaysTransitionsAcrossAllFreshnessStates() {
        val r = intervalRhythm("sheets", "Wash sheets", everyDays = 14)

        // soonFrom(14) == 11
        val fresh0 = todaySummary(listOf(r), listOf(log("1", "sheets", monToday)), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        assertEquals(0, fresh0.allActionableItems.size)
        assertEquals(1, fresh0.calmCount)
        assertEquals(0, fresh0.needCount)

        val fresh10 = todaySummary(listOf(r), listOf(log("1", "sheets", monToday - 10)), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        assertEquals(0, fresh10.allActionableItems.size)
        assertEquals(1, fresh10.freshCount)

        val soon11 = todaySummary(listOf(r), listOf(log("1", "sheets", monToday - 11)), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        val item11 = soon11.allActionableItems.single()
        assertEquals(Freshness.DUE_SOON, item11.freshness)
        assertEquals(3, item11.dueInDays)
        assertEquals("Every 14 days · due in 3 days", item11.statusLabel)

        val soon13 = todaySummary(listOf(r), listOf(log("1", "sheets", monToday - 13)), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        val item13 = soon13.allActionableItems.single()
        assertEquals(Freshness.DUE_SOON, item13.freshness)
        assertEquals(1, item13.dueInDays)
        assertEquals("Every 14 days · due tomorrow", item13.statusLabel)

        val due14 = todaySummary(listOf(r), listOf(log("1", "sheets", monToday - 14)), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        val item14 = due14.allActionableItems.single()
        assertEquals(Freshness.DUE_TODAY, item14.freshness)
        assertEquals(0, item14.dueInDays)
        assertFalse(item14.missedYesterday)
        assertEquals("Every 14 days · due today", item14.statusLabel)

        val drift15 = todaySummary(listOf(r), listOf(log("1", "sheets", monToday - 15)), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        val item15 = drift15.allActionableItems.single()
        assertEquals(Freshness.DRIFTING, item15.freshness)
        assertEquals(-1, item15.dueInDays)
        assertTrue(item15.missedYesterday)
        assertEquals("Every 14 days · 1 day late", item15.statusLabel)

        val drift16 = todaySummary(listOf(r), listOf(log("1", "sheets", monToday - 16)), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        val item16 = drift16.allActionableItems.single()
        assertEquals(Freshness.DRIFTING, item16.freshness)
        assertEquals(-2, item16.dueInDays)
        assertTrue(item16.missedYesterday)
        assertEquals("Every 14 days · 2 days late", item16.statusLabel)
    }

    @Test
    fun everyOneDayLoggedTodayIsFresh() {
        val r = intervalRhythm("daily", "Journal", everyDays = 1)
        val plan = todaySummary(listOf(r), listOf(log("1", "daily", monToday)), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        assertEquals(0, plan.needCount)
        assertEquals(1, plan.calmCount)
        assertTrue(plan.allActionableItems.isEmpty())
    }

    @Test
    fun everyNDaysNeverLoggedNoSeedIsDueTodayWithNotLoggedLabel() {
        val r = intervalRhythm("plants", "Water plants", everyDays = 5, seedDay = null)
        val plan = todaySummary(listOf(r), emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        val item = plan.allActionableItems.single()
        assertEquals(Freshness.DUE_TODAY, item.freshness)
        assertNull(item.daysSinceLast)
        assertNull(item.dueInDays)
        assertFalse(item.missedYesterday)
        assertEquals("Every 5 days · not logged yet", item.statusLabel)
        assertFalse(plan.easeBackInSuggested)
    }

    @Test
    fun seedDayAnchorsFreshnessAndIgnoresFutureSeedOrLogs() {
        val r = intervalRhythm("plants", "Water plants", everyDays = 5, seedDay = monToday - 7)
        val plan = todaySummary(
            listOf(r),
            listOf(log("future", "plants", monToday + 3)),
            monToday,
            DayOfWeek.MONDAY,
            RoomSize.FULL,
        )
        val item = plan.allActionableItems.single()
        assertEquals(7, item.daysSinceLast)
        assertEquals(-2, item.dueInDays)
        assertEquals(Freshness.DRIFTING, item.freshness)
        assertTrue(item.recentLogDaysAgo.isEmpty())

        val futureSeed = intervalRhythm("s", "Future seed", everyDays = 7, seedDay = monToday + 10)
        val futurePlan = todaySummary(listOf(futureSeed), emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        assertNull(futurePlan.allActionableItems.single().daysSinceLast)
        assertEquals(Freshness.DUE_TODAY, futurePlan.allActionableItems.single().freshness)
    }

    @Test
    fun recentLogDaysAgoDeduplicatesAndOrdersMostRecentFirst() {
        val r = intervalRhythm("plants", "Water plants", everyDays = 5)
        val logs = listOf(
            log("1", "plants", monToday - 17),
            log("2", "plants", monToday - 7),
            log("3", "plants", monToday - 7, mode = Mode.TINY),
            log("4", "plants", monToday - 12),
            log("5", "plants", monToday - 23),
        )
        val item = todaySummary(listOf(r), logs, monToday, DayOfWeek.MONDAY, RoomSize.FULL).allActionableItems.single()
        assertEquals(listOf(7, 12, 17, 23), item.recentLogDaysAgo)
    }

    // -----------------------------------------------------------------------
    // PER_WEEK quota math & locale weekStart
    // -----------------------------------------------------------------------

    @Test
    fun perWeekQuotaStatesAndSameDayDeduplication() {
        val walk = weeklyRhythm("walk", "Walk", perWeek = 3)
        // Monday: 7 days left
        val mon0 = todaySummary(listOf(walk), emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.FULL).allActionableItems.single()
        assertEquals(Freshness.ON_TRACK, mon0.freshness)
        assertEquals(0, mon0.weekDoneCount)
        assertEquals(3, mon0.weekTarget)
        assertEquals(0, mon0.todayWeekIndex)
        assertEquals("0 of 3 this week · on track", mon0.statusLabel)
        assertEquals(List(7) { false }, mon0.weekDaysDone)

        // Two logs on the same day still count as 1.
        val dupLogs = listOf(
            log("1", "walk", monToday),
            log("2", "walk", monToday, mode = Mode.TINY),
        )
        // Logged today: nothing more to do, so it leaves Today but stays on the Week tab.
        assertTrue(todaySummary(listOf(walk), dupLogs, monToday, DayOfWeek.MONDAY, RoomSize.FULL).allActionableItems.isEmpty())
        val mon1 = weekSummary(listOf(walk), dupLogs, monToday, DayOfWeek.MONDAY).quotaItems.single()
        assertEquals("1 of 3 this week · logged today", mon1.statusLabel)
        assertEquals(1, mon1.weekDoneCount)
        assertEquals(listOf(true, false, false, false, false, false, false), mon1.weekDaysDone)

        // Friday (index 4, daysLeft = 3): remaining = 3 == daysLeft -> DUE_TODAY.
        val friday = monToday + 4
        val friItem = todaySummary(listOf(walk), emptyList(), friday, DayOfWeek.MONDAY, RoomSize.FULL).allActionableItems.single()
        assertEquals(Freshness.DUE_TODAY, friItem.freshness)
        assertEquals(4, friItem.todayWeekIndex)
        assertEquals("0 of 3 this week · due today", friItem.statusLabel)

        // Saturday (index 5, daysLeft = 2): remaining = 3 > daysLeft -> DRIFTING + missedYesterday.
        val saturday = monToday + 5
        val satItem = todaySummary(listOf(walk), emptyList(), saturday, DayOfWeek.MONDAY, RoomSize.FULL).allActionableItems.single()
        assertEquals(Freshness.DRIFTING, satItem.freshness)
        assertTrue(satItem.missedYesterday)
        assertEquals("0 of 3 this week · drifting", satItem.statusLabel)

        // Three distinct days -> DONE (not actionable, calm).
        val doneLogs = listOf(
            log("a", "walk", monToday),
            log("b", "walk", monToday + 2),
            log("c", "walk", monToday + 4),
        )
        val donePlan = todaySummary(listOf(walk), doneLogs, monToday + 4, DayOfWeek.MONDAY, RoomSize.FULL)
        assertTrue(donePlan.allActionableItems.isEmpty())
        assertEquals(0, donePlan.needCount)
        assertEquals(1, donePlan.calmCount)
    }

    @Test
    fun weekStartSupportsMondaySundayAndSaturdayLocales() {
        // 2026-12-21 is Monday
        assertEquals(monToday, weekStartDayFor(monToday, DayOfWeek.MONDAY))
        assertEquals(monToday - 1, weekStartDayFor(monToday, DayOfWeek.SUNDAY)) // Sunday Dec 20
        assertEquals(monToday - 2, weekStartDayFor(monToday, DayOfWeek.SATURDAY)) // Saturday Dec 19

        val walk = weeklyRhythm("walk", "Walk", perWeek = 2)
        // Log on Sunday Dec 20 should count for SUNDAY/SATURDAY weekStart, NOT MONDAY weekStart.
        val sunLog = listOf(log("sun", "walk", monToday - 1))

        val mondayView = todaySummary(listOf(walk), sunLog, monToday, DayOfWeek.MONDAY, RoomSize.FULL).allActionableItems.single()
        assertEquals(0, mondayView.weekDoneCount)
        assertEquals(0, mondayView.todayWeekIndex)

        val sundayView = todaySummary(listOf(walk), sunLog, monToday, DayOfWeek.SUNDAY, RoomSize.FULL).allActionableItems.single()
        assertEquals(1, sundayView.weekDoneCount)
        assertEquals(1, sundayView.todayWeekIndex)
        assertEquals(listOf(true, false, false, false, false, false, false), sundayView.weekDaysDone)

        val saturdayView = todaySummary(listOf(walk), sunLog, monToday, DayOfWeek.SATURDAY, RoomSize.FULL).allActionableItems.single()
        assertEquals(1, saturdayView.weekDoneCount)
        assertEquals(2, saturdayView.todayWeekIndex)
        assertEquals(listOf(false, true, false, false, false, false, false), saturdayView.weekDaysDone)
    }

    @Test
    fun epochDayMathIsDstAndYearBoundarySafe() {
        // Spring-forward Sunday in US/EU zones and leap-year boundary
        val mar8 = LocalDate.of(2026, 3, 8).toEpochDay().toInt()
        val jan1 = LocalDate.of(2027, 1, 1).toEpochDay().toInt() // Friday
        assertEquals(LocalDate.of(2026, 3, 2).toEpochDay().toInt(), weekStartDayFor(mar8, DayOfWeek.MONDAY))
        assertEquals(LocalDate.of(2026, 12, 28).toEpochDay().toInt(), weekStartDayFor(jan1, DayOfWeek.MONDAY))
        assertEquals(4, jan1 - weekStartDayFor(jan1, DayOfWeek.MONDAY))

        val r = intervalRhythm("bill", "Check subscriptions", everyDays = 30)
        val dec15 = LocalDate.of(2026, 12, 15).toEpochDay().toInt()
        val jan14 = LocalDate.of(2027, 1, 14).toEpochDay().toInt()
        val plan = todaySummary(listOf(r), listOf(log("1", "bill", dec15)), jan14, DayOfWeek.MONDAY, RoomSize.FULL)
        assertEquals(Freshness.DUE_TODAY, plan.allActionableItems.single().freshness)
        assertEquals(30, plan.allActionableItems.single().daysSinceLast)
    }

    // -----------------------------------------------------------------------
    // Archived, paused, skipped, JUST_LOG, ordering, RoomSize
    // -----------------------------------------------------------------------

    @Test
    fun archivedPausedAndSkippedAreExcludedFromActionableAndNeedCount() {
        val archived = intervalRhythm("a", "Archived", everyDays = 5, seedDay = monToday - 20, archived = true)
        val pausedInclusive = intervalRhythm("p1", "Paused today", everyDays = 5, seedDay = monToday - 20, pausedUntil = monToday)
        val pausedExpired = intervalRhythm("p2", "Resumed", everyDays = 5, seedDay = monToday - 10, pausedUntil = monToday - 1)
        val skipped = intervalRhythm("s", "Skipped", everyDays = 5, seedDay = monToday - 10, skippedOn = monToday)
        val skippedYesterday = intervalRhythm("s2", "Back today", everyDays = 5, seedDay = monToday - 10, skippedOn = monToday - 1)
        val memory = justLogRhythm("m", "Haircut", seedDay = monToday - 12)

        val plan = todaySummary(
            listOf(archived, pausedInclusive, pausedExpired, skipped, skippedYesterday, memory),
            emptyList(),
            monToday,
            DayOfWeek.MONDAY,
            RoomSize.FULL,
        )

        assertEquals(listOf("s2", "p2"), plan.allActionableItems.map { it.rhythm.id })
        assertEquals(2, plan.needCount)
        assertEquals(2, plan.driftingCount)
        assertEquals(0, plan.dueSoonCount)
        assertEquals(1, plan.calmCount)
        assertEquals(1, plan.freshCount)
        assertEquals(plan.needCount + plan.calmCount, plan.driftingCount + plan.dueSoonCount + plan.freshCount)
    }

    @Test
    fun orderingPrioritizesUrgencyThenMissedYesterdayThenOverdueAndRoomCapsCorrectly() {
        val rhythms = listOf(
            weeklyRhythm("walk", "Walk", perWeek = 3),
            intervalRhythm("bins", "Recycling out", everyDays = 7, seedDay = monToday - 6), // DUE_SOON
            intervalRhythm("sheets", "Wash sheets", everyDays = 14, seedDay = monToday - 12), // DUE_SOON (due in 2)
            intervalRhythm("dueNow", "Pay rent", everyDays = 30, seedDay = monToday - 30), // DUE_TODAY
            intervalRhythm("call", "Call grandma", everyDays = 10, seedDay = monToday - 11), // DRIFTING (-1)
            intervalRhythm("plants", "Water plants", everyDays = 5, seedDay = monToday - 7), // DRIFTING (-2)
        )

        val light = todaySummary(rhythms, emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.LIGHT)
        assertEquals(
            listOf("plants", "call", "dueNow", "bins", "sheets", "walk"),
            light.allActionableItems.map { it.rhythm.id },
        )
        assertEquals(listOf("plants", "call"), light.items.map { it.rhythm.id })
        assertEquals(4, light.waitingCount)

        val normal = todaySummary(rhythms, emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.NORMAL)
        assertEquals(4, normal.items.size)
        assertEquals(2, normal.waitingCount)

        val full = todaySummary(rhythms, emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        assertEquals(6, full.items.size)
        assertEquals(0, full.waitingCount)
    }

    @Test
    fun missedYesterdayBreaksTieBeforeMoreRecentDueItem() {
        // Both drifting; `a` was logged 2 days ago (every 1 -> missed yesterday),
        // `b` is unlogged-seed due today so it is DUE_TODAY (different bucket).
        // Compare two DRIFTING items: `missed` has dueInDays = -1, `alsoMissed` has dueInDays = -3.
        val r1 = intervalRhythm("r1", "Alpha", everyDays = 5, seedDay = monToday - 6)
        val r2 = intervalRhythm("r2", "Beta", everyDays = 5, seedDay = monToday - 8)
        val plan = todaySummary(listOf(r1, r2), emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.FULL)
        assertEquals(listOf("r2", "r1"), plan.allActionableItems.map { it.rhythm.id })
        assertTrue(plan.allActionableItems.all { it.missedYesterday })
    }

    // -----------------------------------------------------------------------
    // Undo & easeBackInSuggested
    // -----------------------------------------------------------------------

    @Test
    fun undoRestoresPriorStateCleanly() {
        val plants = intervalRhythm("plants", "Water plants", everyDays = 5)
        val priorLogs = listOf(log("old", "plants", monToday - 7))
        val afterDoneLogs = priorLogs + log("new", "plants", monToday)

        val before = todaySummary(listOf(plants), priorLogs, monToday, DayOfWeek.MONDAY, RoomSize.NORMAL)
        val afterDone = todaySummary(listOf(plants), afterDoneLogs, monToday, DayOfWeek.MONDAY, RoomSize.NORMAL)
        val afterUndo = todaySummary(listOf(plants), priorLogs, monToday, DayOfWeek.MONDAY, RoomSize.NORMAL)

        assertEquals(1, before.needCount)
        assertTrue(before.easeBackInSuggested)
        assertEquals(0, afterDone.needCount)
        assertFalse(afterDone.easeBackInSuggested)
        assertEquals(before, afterUndo)
    }

    @Test
    fun easeBackInRequiresLogsAndTwoDayGapAndDriftingItem() {
        val plants = intervalRhythm("plants", "Water plants", everyDays = 5, seedDay = monToday - 8)

        // Zero logs -> never trigger on day-1 onboarding.
        assertFalse(todaySummary(listOf(plants), emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.FULL).easeBackInSuggested)

        // Log yesterday -> not a 2-day lapse.
        val other = justLogRhythm("memo", "Memo")
        assertFalse(
            todaySummary(
                listOf(plants, other),
                listOf(log("1", "memo", monToday - 1)),
                monToday,
                DayOfWeek.MONDAY,
                RoomSize.FULL,
            ).easeBackInSuggested,
        )

        // Latest log 2 days ago + drifting item -> trigger.
        assertTrue(
            todaySummary(
                listOf(plants, other),
                listOf(log("1", "memo", monToday - 2)),
                monToday,
                DayOfWeek.MONDAY,
                RoomSize.FULL,
            ).easeBackInSuggested,
        )

        // Latest log 5 days ago, but no drifting item -> do not trigger.
        assertFalse(
            todaySummary(
                listOf(other),
                listOf(log("1", "memo", monToday - 5)),
                monToday,
                DayOfWeek.MONDAY,
                RoomSize.FULL,
            ).easeBackInSuggested,
        )
    }

    // -----------------------------------------------------------------------
    // learnedOffers
    // -----------------------------------------------------------------------

    @Test
    fun learnedOffersAcceptsSteadyJustLogRhythmAndFormatsMessage() {
        val haircut = justLogRhythm("hair", "Haircut")
        val sep12 = LocalDate.of(2026, 9, 12).toEpochDay().toInt()
        val oct14 = LocalDate.of(2026, 10, 14).toEpochDay().toInt()
        val nov15 = LocalDate.of(2026, 11, 15).toEpochDay().toInt()
        val logs = listOf(
            log("1", "hair", sep12),
            log("2", "hair", oct14),
            log("3", "hair", nov15),
        )

        val offers = learnedOffers(listOf(haircut), logs, monToday)
        val offer = offers.single()
        assertEquals("hair", offer.rhythm.id)
        assertEquals(32, offer.suggestedEveryDays)
        assertEquals(3, offer.sampleLogCount)
        assertEquals(listOf(32, 32), offer.gaps)
        assertEquals("Haircut: about every 32 days.", offer.message)
    }

    @Test
    fun learnedOffersHandlesThresholdDeduplicationSnoozePausedAndIrregularGaps() {
        val steadyBoundary = justLogRhythm("b", "Filter")
        // Gaps: 7 and 13 -> median = 10.0, deviation = 3.0 == 30% -> accepted.
        val boundaryLogs = listOf(
            log("b1", "b", monToday - 25),
            log("b2", "b", monToday - 18),
            log("b3", "b", monToday - 5),
        )

        val irregular = justLogRhythm("irr", "Irregular")
        // Gaps: 6 and 14 -> median = 10.0, deviation = 4.0 > 30% -> rejected.
        val irregularLogs = listOf(
            log("i1", "irr", monToday - 25),
            log("i2", "irr", monToday - 19),
            log("i3", "irr", monToday - 5),
        )

        val tooFewDistinct = justLogRhythm("few", "Same day")
        val fewLogs = listOf(
            log("f1", "few", monToday - 10),
            log("f2", "few", monToday - 10), // duplicate day
            log("f3", "few", monToday - 2),
        )

        val tooShortMedian = justLogRhythm("short", "Daily burst")
        val shortLogs = listOf(
            log("s1", "short", monToday - 3),
            log("s2", "short", monToday - 2),
            log("s3", "short", monToday - 1),
        )

        val snoozed = justLogRhythm("snz", "Snoozed", suggestHiddenUntil = monToday)
        val snoozedLogs = listOf(
            log("z1", "snz", monToday - 20),
            log("z2", "snz", monToday - 10),
            log("z3", "snz", monToday),
        )

        val paused = justLogRhythm("psd", "Paused", pausedUntil = monToday + 2)
        val pausedLogs = listOf(
            log("p1", "psd", monToday - 20),
            log("p2", "psd", monToday - 10),
            log("p3", "psd", monToday),
        )

        val alreadyScheduled = intervalRhythm("sch", "Scheduled", everyDays = 10)
        val scheduledLogs = listOf(
            log("a1", "sch", monToday - 20),
            log("a2", "sch", monToday - 10),
            log("a3", "sch", monToday),
        )

        val offers = learnedOffers(
            listOf(steadyBoundary, irregular, tooFewDistinct, tooShortMedian, snoozed, paused, alreadyScheduled),
            boundaryLogs + irregularLogs + fewLogs + shortLogs + snoozedLogs + pausedLogs + scheduledLogs,
            monToday,
        )
        assertEquals(listOf("b"), offers.map { it.rhythm.id })

        // Day after snooze ends -> offer reappears.
        val unsnoozedOffers = learnedOffers(listOf(snoozed), snoozedLogs, monToday + 1)
        assertEquals(listOf("snz"), unsnoozedOffers.map { it.rhythm.id })
    }

    @Test
    fun learnedOffersIgnoresOldOutlierWhenLastThreeDistinctLogsAreSteady() {
        val r = justLogRhythm("oil", "Car oil")
        val logs = listOf(
            log("0", "oil", monToday - 200), // old outlier gap = 140
            log("1", "oil", monToday - 60),
            log("2", "oil", monToday - 30),
            log("3", "oil", monToday),
        )
        val offer = learnedOffers(listOf(r), logs, monToday).single()
        assertEquals(30, offer.suggestedEveryDays)
        assertEquals(listOf(30, 30), offer.gaps)
    }

    // -----------------------------------------------------------------------
    // weekSummary
    // -----------------------------------------------------------------------

    @Test
    fun weekSummaryComputesQuotasCountsAndMostDrifted() {
        val walk = weeklyRhythm("walk", "Walk", perWeek = 3)
        val plants = intervalRhythm("plants", "Water plants", everyDays = 5, seedDay = monToday - 8) // 3 days late
        val call = intervalRhythm("call", "Call grandma", everyDays = 10, seedDay = monToday - 11) // 1 day late
        val archived = intervalRhythm("old", "Old habit", everyDays = 7, seedDay = monToday - 20, archived = true)

        val tuesday = monToday + 1
        val logs = listOf(
            log("1", "walk", monToday, mode = Mode.FULL),
            log("2", "walk", tuesday, mode = Mode.TINY),
            log("3", "old", monToday, mode = Mode.FULL), // historical log still counts in totals
            log("4", "call", monToday - 1, mode = Mode.FULL), // previous week -> excluded
        )

        val summary = weekSummary(listOf(walk, plants, call, archived), logs, tuesday, DayOfWeek.MONDAY)
        assertEquals(monToday, summary.weekStartDay)
        assertEquals(monToday + 6, summary.weekEndDay)
        assertEquals(1, summary.quotaItems.size)
        assertEquals(2, summary.quotaItems.single().weekDoneCount)
        assertEquals(2, summary.fullCount)
        assertEquals(1, summary.tinyCount)
        assertEquals(3, summary.totalLogs)
        assertNotNull(summary.mostDriftedRhythm)
        assertEquals("plants", summary.mostDriftedRhythm?.id)
        assertEquals(4, summary.mostDriftedDaysLate)
        assertEquals("Water plants drifted most (4 days late).", summary.summaryLine)
    }

    // -----------------------------------------------------------------------
    // starterPacks
    // -----------------------------------------------------------------------

    @Test
    fun starterPacksMatchProductPlanExactly() {
        val packs = starterPacks()
        assertEquals(listOf("Home reset", "Body basics", "Adult admin"), packs.map { it.title })

        val home = packs[0].items.map { Triple(it.name, it.kind, it.everyDays) }
        assertEquals(
            listOf(
                Triple("Wash sheets", Kind.EVERY_N_DAYS, 14),
                Triple("Water plants", Kind.EVERY_N_DAYS, 5),
                Triple("Vacuum", Kind.EVERY_N_DAYS, 7),
                Triple("Clean the sink drain", Kind.EVERY_N_DAYS, 14),
                Triple("Fridge clear-out", Kind.EVERY_N_DAYS, 14),
                Triple("Recycling out", Kind.EVERY_N_DAYS, 7),
            ),
            home,
        )

        val body = packs[1].items.map { listOf(it.name, it.kind, it.everyDays, it.perWeek, it.tiny) }
        assertEquals(
            listOf(
                listOf("Walk", Kind.PER_WEEK, null, 3, "5 min"),
                listOf("Stretch", Kind.PER_WEEK, null, 2, "2 min"),
                listOf("Haircut", Kind.EVERY_N_DAYS, 30, null, null),
                listOf("Dentist", Kind.EVERY_N_DAYS, 180, null, null),
            ),
            body,
        )

        val admin = packs[2].items.map { listOf(it.name, it.kind, it.everyDays, it.perWeek, it.tiny) }
        assertEquals(
            listOf(
                listOf("Back up phone", Kind.EVERY_N_DAYS, 30, null, null),
                listOf("Check subscriptions", Kind.EVERY_N_DAYS, 30, null, null),
                listOf("Check document expiry dates", Kind.EVERY_N_DAYS, 90, null, null),
                listOf("Car oil and tyres", Kind.EVERY_N_DAYS, 90, null, null),
                listOf("Call family", Kind.EVERY_N_DAYS, 10, null, "Voice note"),
            ),
            admin,
        )

        // Intentionally no daily micro-habits such as "drink water".
        val allNames = packs.flatMap { it.items }.map { it.name.lowercase() }
        assertFalse(allNames.any { "water" in it && "drink" in it })
        assertFalse(packs.flatMap { it.items }.any { it.everyDays == 1 })
    }

    // -----------------------------------------------------------------------
    // Randomized invariants (1,200 cases)
    // -----------------------------------------------------------------------

    @Test
    fun pausedDaysNeverCountAsLate() {
        val lastDone = monToday - 15
        val r = intervalRhythm("p", "Plants", everyDays = 5, seedDay = lastDone)
            .copy(pausedFrom = monToday - 10, pausedUntil = monToday - 1)
        val item = todaySummary(listOf(r), emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.FULL).items.single()
        assertEquals(Freshness.DUE_TODAY, item.freshness)
        assertEquals(15, item.daysSinceLast)
        assertEquals(0, item.dueInDays)
    }

    @Test
    fun backToBackPausesAreBothCredited() {
        val first = intervalRhythm("p", "Plants", everyDays = 5, seedDay = monToday - 20)
            .copy(pausedFrom = monToday - 15, pausedUntil = monToday - 9) // 7 days
        val from = first.pauseStartOn(monToday, lastLogDay = null)
        assertEquals(monToday - 7, from)
        val second = first.copy(pausedFrom = from, pausedUntil = monToday + 2) // 3 more
        assertEquals(10, second.pausedDaysBetween(monToday - 19, monToday + 3))
    }

    @Test
    fun newUnloggedRhythmsStartCalmThenBecomeDue() {
        val r = intervalRhythm("n", "Vacuum", everyDays = 7).copy(createdDay = monToday)
        fun on(day: Int) = todaySummary(listOf(r), emptyList(), day, DayOfWeek.MONDAY, RoomSize.FULL)
        assertEquals(0, on(monToday).needCount)
        assertEquals(1, on(monToday).items.size)
        assertEquals(Freshness.DUE_TODAY, on(monToday + 7).items.single().freshness)
    }

    @Test
    fun weeklyRhythmAddedLateInTheWeekIsNotDrifting() {
        val r = weeklyRhythm("w", "Walk", perWeek = 3).copy(createdDay = monToday + 5)
        val item = todaySummary(listOf(r), emptyList(), monToday + 6, DayOfWeek.MONDAY, RoomSize.FULL).items.single()
        assertEquals(Freshness.DUE_TODAY, item.freshness)
    }

    @Test
    fun hiddenLateItemsAreReportedAsDue() {
        val late = (1..6).map { intervalRhythm("x$it", "X$it", everyDays = 5, seedDay = monToday - 20) }
        val plan = todaySummary(late, emptyList(), monToday, DayOfWeek.MONDAY, RoomSize.LIGHT)
        assertEquals(4, plan.waitingCount)
        assertEquals(4, plan.waitingDueCount)
    }

    @Test
    fun randomizedInvariantsHoldAcross1200Scenarios() {
        val rng = Random(20261221)
        val weekStarts = arrayOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY)
        val rooms = RoomSize.entries
        val kinds = Kind.entries

        repeat(1200) { caseIdx ->
            val today = monToday + rng.nextInt(-365, 365)
            val weekStart = weekStarts[rng.nextInt(weekStarts.size)]
            val room = rooms[rng.nextInt(rooms.size)]
            val rhythmCount = rng.nextInt(0, 12)

            val rhythms = (0 until rhythmCount).map { i ->
                val kind = kinds[rng.nextInt(kinds.size)]
                Rhythm(
                    id = "r-$i",
                    name = "Rhythm $i",
                    icon = "check",
                    kind = kind,
                    everyDays = if (kind == Kind.EVERY_N_DAYS) rng.nextInt(1, 91) else null,
                    perWeek = if (kind == Kind.PER_WEEK) rng.nextInt(1, 8) else null,
                    seedDay = if (rng.nextBoolean()) today - rng.nextInt(-5, 60) else null,
                    pausedUntil = if (rng.nextInt(5) == 0) today + rng.nextInt(-2, 5) else null,
                    skippedOn = if (rng.nextInt(5) == 0) today - rng.nextInt(0, 2) else null,
                    suggestHiddenUntil = if (rng.nextInt(4) == 0) today + rng.nextInt(-10, 30) else null,
                    archived = rng.nextInt(8) == 0,
                )
            }

            val logCount = rng.nextInt(0, 40)
            val logs = (0 until logCount).map { l ->
                Log(
                    id = "log-$caseIdx-$l",
                    rhythmId = if (rhythmCount > 0) "r-${rng.nextInt(rhythmCount)}" else "none",
                    day = today - rng.nextInt(-3, 90),
                    at = l.toLong(),
                    mode = if (rng.nextBoolean()) Mode.FULL else Mode.TINY,
                )
            }

            val plan = todaySummary(rhythms, logs, today, weekStart, room)

            // 1. Header counts are always internally consistent.
            assertEquals(plan.needCount, plan.driftingCount + plan.dueSoonCount)
            assertEquals(plan.calmCount, plan.freshCount)
            assertEquals(
                plan.needCount + plan.calmCount,
                plan.driftingCount + plan.dueSoonCount + plan.freshCount,
            )

            // 2. Room cap & waiting count invariants.
            assertTrue(plan.items.size <= room.limit)
            assertEquals(plan.allActionableItems.size, plan.items.size + plan.waitingCount)
            assertEquals(plan.allActionableItems.take(room.limit), plan.items)

            // 3. No archived, paused, skipped, FRESH, DONE, or JUST_LOG items in actionable list.
            for (item in plan.allActionableItems) {
                assertFalse(item.rhythm.archived)
                assertFalse(item.rhythm.isPausedOn(today))
                assertFalse(item.rhythm.isSkippedOn(today))
                assertTrue(
                    item.freshness in setOf(
                        Freshness.DRIFTING,
                        Freshness.DUE_TODAY,
                        Freshness.DUE_SOON,
                        Freshness.ON_TRACK,
                    ),
                )
                assertTrue(item.recentLogDaysAgo.all { it >= 0 })
                assertEquals(item.recentLogDaysAgo.sorted(), item.recentLogDaysAgo)
                if (item.rhythm.kind == Kind.PER_WEEK) {
                    assertEquals(7, item.weekDaysDone.size)
                    assertTrue(item.todayWeekIndex in 0..6)
                    assertEquals(item.weekDoneCount, item.weekDaysDone.count { it })
                }
            }

            // 4. Ease-back-in never triggers without logs or drifting items.
            if (plan.easeBackInSuggested) {
                assertTrue(plan.driftingItems.isNotEmpty())
                val lastLog = logs.filter { it.day <= today }.maxOfOrNull { it.day }
                assertNotNull(lastLog)
                assertTrue(today - lastLog!! >= 2)
            }

            // 5. Actionable ordering is non-decreasing by freshness urgency.
            val urgencyOrder = mapOf(
                Freshness.DRIFTING to 0,
                Freshness.DUE_TODAY to 1,
                Freshness.DUE_SOON to 2,
                Freshness.ON_TRACK to 3,
            )
            for (i in 1 until plan.allActionableItems.size) {
                val prev = urgencyOrder.getValue(plan.allActionableItems[i - 1].freshness)
                val curr = urgencyOrder.getValue(plan.allActionableItems[i].freshness)
                assertTrue(prev <= curr)
            }

            // 6. Learned offers never violate filters.
            val offers = learnedOffers(rhythms, logs, today)
            for (offer in offers) {
                assertEquals(Kind.JUST_LOG, offer.rhythm.kind)
                assertFalse(offer.rhythm.archived)
                assertFalse(offer.rhythm.isPausedOn(today))
                assertTrue(offer.suggestedEveryDays >= 2)
                assertTrue(offer.sampleLogCount >= 3)
            }

            // 7. Week summary counts add up.
            val week = weekSummary(rhythms, logs, today, weekStart)
            assertEquals(week.totalLogs, week.fullCount + week.tinyCount)
            assertEquals(6, week.weekEndDay - week.weekStartDay)
            assertTrue(today in week.weekStartDay..week.weekEndDay)
        }
    }
}
