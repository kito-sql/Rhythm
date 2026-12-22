package com.rhythm.app.data

import com.rhythm.app.nfc.NfcLogActivity
import com.rhythm.app.nfc.NfcTags
import com.rhythm.app.notifications.formatCalmReminderBody
import com.rhythm.app.notifications.nextReminderTriggerMillis
import com.rhythm.app.widget.dueTextForWidget
import com.rhythm.app.widget.widgetHeaderSummary
import com.rhythm.core.Freshness
import com.rhythm.core.Kind
import com.rhythm.core.Log
import com.rhythm.core.Mode
import com.rhythm.core.Rhythm
import com.rhythm.core.RoomSize
import com.rhythm.core.Source
import com.rhythm.core.TodayItem
import com.rhythm.core.TodayPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupAndPlatformTest {

    @Test
    fun backupRoundTripPreservesAllFields() {
        val r1 = Rhythm(
            id = UUID.randomUUID().toString(),
            name = "Wash sheets",
            icon = "bed",
            kind = Kind.EVERY_N_DAYS,
            everyDays = 14,
            tiny = "Pillowcases only",
            seedDay = 20000,
            pausedUntil = 20010,
            skippedOn = null,
            suggestHiddenUntil = null,
            hasTag = true,
            archived = false,
            createdDay = 19990,
        )
        val r2 = Rhythm(
            id = UUID.randomUUID().toString(),
            name = "Walk",
            icon = "walk",
            kind = Kind.PER_WEEK,
            perWeek = 3,
            tiny = "5 min",
            createdDay = 19990,
        )
        val r3 = Rhythm(
            id = UUID.randomUUID().toString(),
            name = "Haircut",
            icon = "cut",
            kind = Kind.JUST_LOG,
            suggestHiddenUntil = 20040,
            createdDay = 19990,
        )
        val log1 = Log(
            id = UUID.randomUUID().toString(),
            rhythmId = r1.id,
            day = 20005,
            at = 1_760_000_000_000L,
            mode = Mode.TINY,
            source = Source.TAG,
            note = "Quick swap",
        )
        val settings = Settings(
            onboarded = true,
            defaultRoom = RoomSize.LIGHT,
            reminderOn = false,
            reminderMinute = 8 * 60 + 30,
            theme = AppTheme.DARK,
            reduceMotion = true,
            weekStartDayOfWeek = DayOfWeek.SUNDAY.value,
        )

        val json = Backup.encode(listOf(r1, r2, r3), listOf(log1), settings, exportedAtMs = 123456L)
        val decoded = Backup.decode(json)
        assertTrue(decoded.isSuccess)
        val payload = decoded.getOrThrow()
        assertEquals(listOf(r1, r2, r3), payload.rhythms)
        assertEquals(listOf(log1), payload.logs)
        assertEquals(settings, payload.settings)
    }

    @Test
    fun backupRejectsInvalidPayloads() {
        assertTrue(Backup.decode("").isFailure)
        assertTrue(Backup.decode("{not json").isFailure)
        assertTrue(Backup.decode("""{"format":"other","version":1,"rhythms":[],"logs":[]}""").isFailure)
        assertTrue(Backup.decode("""{"format":"rhythm-backup","version":2,"rhythms":[],"logs":[]}""").isFailure)
        assertTrue(Backup.decode("""{"format":"rhythm-backup","version":1,"rhythms":[]}""").isFailure)

        // Orphan log referencing missing rhythm
        val orphanJson = """
            {
              "format": "rhythm-backup",
              "version": 1,
              "rhythms": [],
              "logs": [
                {"id":"l1","rhythmId":"missing","day":100,"at":1,"mode":"FULL","source":"APP"}
              ]
            }
        """.trimIndent()
        assertTrue(Backup.decode(orphanJson).isFailure)

        // EVERY_N_DAYS missing everyDays
        val missingEvery = """
            {
              "format": "rhythm-backup",
              "version": 1,
              "rhythms": [
                {"id":"r1","name":"Plants","kind":"EVERY_N_DAYS"}
              ],
              "logs": []
            }
        """.trimIndent()
        assertTrue(Backup.decode(missingEvery).isFailure)

        // Duplicate rhythm id
        val dupId = """
            {
              "format": "rhythm-backup",
              "version": 1,
              "rhythms": [
                {"id":"r1","name":"A","kind":"JUST_LOG"},
                {"id":"r1","name":"B","kind":"JUST_LOG"}
              ],
              "logs": []
            }
        """.trimIndent()
        assertTrue(Backup.decode(dupId).isFailure)

        // PER_WEEK out of range
        val badPerWeek = """
            {
              "format": "rhythm-backup",
              "version": 1,
              "rhythms": [
                {"id":"r1","name":"Walk","kind":"PER_WEEK","perWeek":9}
              ],
              "logs": []
            }
        """.trimIndent()
        assertTrue(Backup.decode(badPerWeek).isFailure)
    }

    @Test
    fun nfcUriParsingIsStrict() {
        val id = UUID.randomUUID().toString()
        assertEquals(id, NfcTags.parseRhythmId(NfcTags.uriFor(id)))
        assertEquals(id.uppercase(), NfcTags.parseRhythmId("rhythm://log/${id.uppercase()}"))

        assertNull(NfcTags.parseRhythmId(null as String?))
        assertNull(NfcTags.parseRhythmId(""))
        assertNull(NfcTags.parseRhythmId("http://log/$id"))
        assertNull(NfcTags.parseRhythmId("rhythm://other/$id"))
        assertNull(NfcTags.parseRhythmId("rhythm://log/not-a-uuid"))
        assertNull(NfcTags.parseRhythmId("rhythm://log/$id/extra"))
        assertNull(NfcTags.parseRhythmId("rhythm://log/$id?foo=bar"))
        assertNull(NfcTags.parseRhythmId("rhythm://log/$id#frag"))
    }

    @Test
    fun nfcDebounceSuppressesDoubleTapWithin10Seconds() {
        NfcLogActivity.clearDebounceForTest()
        val idA = UUID.randomUUID().toString()
        val idB = UUID.randomUUID().toString()

        assertFalse(NfcLogActivity.shouldDebounce(idA, 1_000L))
        assertTrue(NfcLogActivity.shouldDebounce(idA, 2_000L))
        assertTrue(NfcLogActivity.shouldDebounce(idA, 10_999L))
        assertFalse(NfcLogActivity.shouldDebounce(idB, 2_000L))
        assertFalse(NfcLogActivity.shouldDebounce(idA, 11_000L))
    }

    @Test
    fun calmReminderCopyFormatting() {
        assertEquals("", formatCalmReminderBody(emptyList()))
        assertEquals("Water plants is ready.", formatCalmReminderBody(listOf("Water plants")))
        assertEquals(
            "Water plants and Wash sheets are ready.",
            formatCalmReminderBody(listOf("Water plants", "Wash sheets")),
        )
        assertEquals(
            "Water plants, Wash sheets and 2 more are ready.",
            formatCalmReminderBody(listOf("Water plants", "Wash sheets", "Vacuum", "Walk")),
        )
    }

    @Test
    fun nextReminderTriggerAdvancesToTomorrowIfPassed() {
        val zone = ZoneId.of("UTC")
        val morning = LocalDateTime.of(2026, 12, 21, 8, 0)
        val sameDay = nextReminderTriggerMillis(9 * 60, morning, zone)
        assertEquals(
            LocalDateTime.of(2026, 12, 21, 9, 0).atZone(zone).toInstant().toEpochMilli(),
            sameDay,
        )

        val afternoon = LocalDateTime.of(2026, 12, 21, 10, 0)
        val nextDay = nextReminderTriggerMillis(9 * 60, afternoon, zone)
        assertEquals(
            LocalDateTime.of(2026, 12, 22, 9, 0).atZone(zone).toInstant().toEpochMilli(),
            nextDay,
        )
    }

    @Test
    fun resolveWeekStartUsesOverrideOrLocale() {
        assertEquals(DayOfWeek.SUNDAY, resolveWeekStart(Settings(weekStartDayOfWeek = 7)))
        assertEquals(DayOfWeek.MONDAY, resolveWeekStart(Settings(weekStartDayOfWeek = 1)))
        assertNotNull(resolveWeekStart(Settings(weekStartDayOfWeek = null)))
    }

    @Test
    fun widgetHelpersFormatSummaryAndDueLabels() {
        val calmPlan = TodayPlan(
            today = 20000,
            weekStart = DayOfWeek.MONDAY,
            room = RoomSize.FULL,
            items = emptyList(),
            allActionableItems = emptyList(),
            waitingCount = 0,
            needCount = 0,
            calmCount = 10,
            driftingCount = 0,
            dueSoonCount = 0,
            freshCount = 10,
        )
        assertEquals("All calm · 10 fresh", widgetHeaderSummary(calmPlan))

        val onePlan = calmPlan.copy(needCount = 1, calmCount = 6)
        assertEquals("1 needs you · 6 calm", widgetHeaderSummary(onePlan))

        val busyPlan = calmPlan.copy(needCount = 4, calmCount = 6)
        assertEquals("4 need you · 6 calm", widgetHeaderSummary(busyPlan))

        val plants = Rhythm(id = "1", name = "Plants", icon = "leaf", kind = Kind.EVERY_N_DAYS, everyDays = 5)
        assertEquals(
            "2d late",
            dueTextForWidget(TodayItem(plants, Freshness.DRIFTING, 7, -2, statusLabel = "")),
        )
        assertEquals(
            "today",
            dueTextForWidget(TodayItem(plants, Freshness.DUE_TODAY, 5, 0, statusLabel = "")),
        )
        assertEquals(
            "in 2d",
            dueTextForWidget(TodayItem(plants, Freshness.DUE_SOON, 3, 2, statusLabel = "")),
        )
        assertEquals(
            "not yet",
            dueTextForWidget(TodayItem(plants, Freshness.DUE_TODAY, null, null, statusLabel = "")),
        )

        val walk = Rhythm(id = "2", name = "Walk", icon = "walk", kind = Kind.PER_WEEK, perWeek = 3)
        assertEquals(
            "1/3 wk",
            dueTextForWidget(
                TodayItem(
                    walk,
                    Freshness.ON_TRACK,
                    2,
                    null,
                    weekDoneCount = 1,
                    weekTarget = 3,
                    statusLabel = "",
                ),
            ),
        )
    }
}
