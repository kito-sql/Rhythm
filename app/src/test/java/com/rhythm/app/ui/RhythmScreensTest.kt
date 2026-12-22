package com.rhythm.app.ui

import android.Manifest
import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.rhythm.app.data.Settings
import com.rhythm.app.ui.components.resolveRhythmIcon
import com.rhythm.app.ui.theme.RhythmTheme
import com.rhythm.core.Kind
import com.rhythm.core.Log
import com.rhythm.core.Mode
import com.rhythm.core.Rhythm
import com.rhythm.core.RoomSize
import com.rhythm.core.Source
import com.rhythm.core.learnedOffers
import com.rhythm.core.todaySummary
import com.rhythm.core.weekSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xhdpi")
class RhythmScreensTest {

    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 21).toEpochDay().toInt() // Monday

    private fun sampleRhythms(): List<Rhythm> = listOf(
        Rhythm("r-plants", "Water plants", "", Kind.EVERY_N_DAYS, everyDays = 5, createdDay = today - 30),
        Rhythm("r-call", "Call grandma", "", Kind.EVERY_N_DAYS, everyDays = 10, tiny = "Voice note", createdDay = today - 40),
        Rhythm("r-sheets", "Wash sheets", "", Kind.EVERY_N_DAYS, everyDays = 14, createdDay = today - 50),
        Rhythm("r-bins", "Recycling out", "", Kind.EVERY_N_DAYS, everyDays = 7, createdDay = today - 30),
        Rhythm("r-walk", "Walk", "", Kind.PER_WEEK, perWeek = 3, tiny = "5 min", createdDay = today - 20),
        Rhythm("r-stretch", "Stretch", "", Kind.PER_WEEK, perWeek = 2, tiny = "2 min", createdDay = today - 20),
        Rhythm("r-hair", "Haircut", "", Kind.JUST_LOG, createdDay = today - 120),
    )

    private fun sampleLogs(): List<Log> = listOf(
        Log("l1", "r-plants", today - 7, 100L),
        Log("l2", "r-plants", today - 12, 90L),
        Log("l3", "r-call", today - 11, 80L),
        Log("l4", "r-sheets", today - 12, 70L),
        Log("l5", "r-bins", today - 6, 60L),
        Log("l6", "r-hair", today - 64, 10L),
        Log("l7", "r-hair", today - 32, 20L),
        Log("l8", "r-hair", today, 30L),
    )

    @Test
    fun todayScreen_showsSummaryRoomCapAndOffer() {
        val rhythms = sampleRhythms()
        val logs = sampleLogs()
        val plan = todaySummary(rhythms, logs, today, DayOfWeek.MONDAY, RoomSize.NORMAL)
        val offer = learnedOffers(rhythms, logs, today).firstOrNull()

        var clickedRoom: RoomSize? = null
        var donePair: Pair<String, Mode>? = null
        var acceptedOffer = false

        rule.setContent {
            RhythmTheme(dark = false) {
                TodayScreen(
                    plan = plan,
                    topOffer = offer,
                    allActiveItems = plan.allActionableItems,
                    reduceMotion = true,
                    onRoomChange = { clickedRoom = it },
                    onMarkDone = { r, m -> donePair = r.id to m },
                    onSkip = {},
                    onAcceptOffer = { acceptedOffer = true },
                    onHideOffer = {},
                    onSnoozeDrifting = {},
                    onQuickLog = { _, _, _ -> },
                    onAddAndLogMemory = { _, _ -> },
                )
            }
        }

        rule.onNodeWithText("4 need you · 3 calm").assertIsDisplayed()
        rule.onNodeWithText("Water plants").assertIsDisplayed()
        rule.onNodeWithText("2 more can wait until tomorrow").assertIsDisplayed()
        rule.onNodeWithText("Haircut: about every 32 days.").assertIsDisplayed()

        rule.onNodeWithText("Light").performClick()
        assertEquals(RoomSize.LIGHT, clickedRoom)

        rule.onNodeWithText("Tiny").performClick()
        assertEquals("r-call" to Mode.TINY, donePair)

        rule.onNodeWithText("Track it").performClick()
        assertTrue(acceptedOffer)
    }

    @Test
    fun todayScreen_calmEmptyState() {
        val plan = todaySummary(emptyList(), emptyList(), today, DayOfWeek.MONDAY, RoomSize.NORMAL)

        rule.setContent {
            RhythmTheme(dark = false) {
                TodayScreen(
                    plan = plan,
                    topOffer = null,
                    allActiveItems = emptyList(),
                    reduceMotion = true,
                    onRoomChange = {},
                    onMarkDone = { _, _ -> },
                    onSkip = {},
                    onAcceptOffer = {},
                    onHideOffer = {},
                    onSnoozeDrifting = {},
                    onQuickLog = { _, _, _ -> },
                    onAddAndLogMemory = { _, _ -> },
                )
            }
        }

        rule.onNodeWithText("All calm · 0 fresh").assertIsDisplayed()
        rule.onNodeWithText("Nothing to track yet").assertIsDisplayed()
        rule.onNodeWithText("Tap + to log something you did.").assertIsDisplayed()
    }

    @Test
    fun weekScreen_showsTabularCountsAndQuotas() {
        val rhythms = sampleRhythms()
        val logs = sampleLogs() + Log("l-tiny", "r-walk", today, 40L, Mode.TINY, Source.APP)
        val summary = weekSummary(rhythms, logs, today, DayOfWeek.MONDAY)

        rule.setContent {
            RhythmTheme(dark = true) {
                WeekScreen(summary = summary)
            }
        }

        rule.onNodeWithText("This week").assertIsDisplayed()
        rule.onNodeWithText("Full wins").assertIsDisplayed()
        rule.onNodeWithText("Tiny wins").assertIsDisplayed()
        rule.onNodeWithText("Weekly quotas").assertIsDisplayed()
        rule.onNodeWithText("Walk").assertIsDisplayed()
        rule.onNodeWithText("1/3").assertIsDisplayed()
    }

    @Test
    fun onboardingScreen_stepsThroughStarterPacks() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        var finished = false
        var chosenCount = -1

        rule.setContent {
            RhythmTheme(dark = false) {
                OnboardingScreen(
                    initialReminderOn = true,
                    initialReminderMinute = 9 * 60,
                    onFinish = { items, _, _ ->
                        finished = true
                        chosenCount = items.size
                    },
                )
            }
        }

        rule.onNodeWithText("Pick starter rhythms").performClick()
        rule.onNodeWithText("Home reset").assertIsDisplayed()
        rule.onNodeWithText("Body basics").assertIsDisplayed()
        rule.onNodeWithText("Adult admin").assertIsDisplayed()
        rule.onNodeWithText("Next (6)").performClick()
        rule.onNodeWithText("When did you last do this?").assertIsDisplayed()
        rule.onNodeWithText("Start Rhythm").performClick()

        assertTrue(finished)
        assertEquals(6, chosenCount)
    }

    @Test
    fun settingsScreen_rendersTimetableControls() {
        rule.setContent {
            RhythmTheme(dark = false) {
                SettingsScreen(
                    settings = Settings(),
                    onUpdateReminder = { _, _ -> },
                    onUpdateDefaultRoom = {},
                    onUpdateTheme = {},
                    onUpdateReduceMotion = {},
                    onExportJson = { "{}" },
                    onImportJson = {},
                    onUpdateWeekStart = {},
                    onImportStarterPack = {},
                    onShowMessage = {},
                )
            }
        }

        rule.onNodeWithText("Settings").assertIsDisplayed()
        rule.onNodeWithText("Calm daily check-in").assertIsDisplayed()
        rule.onNodeWithText("Default room for today").assertIsDisplayed()
        rule.onNodeWithText("Reduce motion").assertIsDisplayed()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Export JSON backup"))
        rule.onNodeWithText("Export JSON backup").assertIsDisplayed()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Restore JSON backup"))
        rule.onNodeWithText("Restore JSON backup").assertIsDisplayed()
    }

    @Test
    fun rhythmsScreen_editSheetReflectsLiveHasTagUpdate() {
        val rhythmsState = mutableStateOf(listOf(sampleRhythms().first()))
        val logs = sampleLogs()

        rule.setContent {
            val plan = todaySummary(rhythmsState.value, logs, today, DayOfWeek.MONDAY, RoomSize.FULL)
            RhythmTheme(dark = false) {
                RhythmsScreen(
                    scheduledItems = plan.allActionableItems,
                    memoryItems = emptyList(),
                    pausedItems = emptyList(),
                    archived = emptyList(),
                    logs = logs,
                    today = today,
                    writingTagFor = null,
                    nfcWriteStatus = NfcWriteStatus.Idle,
                    onAddRhythm = {},
                    onUpdateRhythm = {},
                    onPauseRhythm = { _, _ -> },
                    onSetArchived = { _, _ -> },
                    onAddPastLog = { _, _ -> },
                    onSetNote = { _, _ -> },
                    onDeleteRhythm = {},
                    onDeleteLog = {},
                    onStartNfcWrite = {},
                    onCancelNfcWrite = {},
                    onClearTagBadge = {},
                    onShowMessage = {},
                )
            }
        }

        rule.onNodeWithText("Water plants").performClick()
        rule.onNodeWithText("Write NFC tag").assertIsDisplayed()

        // Simulate successful NFC write updating repository Flow while sheet stays open
        rhythmsState.value = listOf(sampleRhythms().first().copy(hasTag = true))
        rule.waitForIdle()

        rule.onNodeWithText("Rewrite NFC tag").assertIsDisplayed()
        rule.onNodeWithText("Clear badge").assertIsDisplayed()
    }

    @Test
    fun undoAfterSwipeSkipDoesNotSkipAgain() {
        val rhythm = mutableStateOf(sampleRhythms().first())
        var skips = 0
        rule.setContent {
            val plan = todaySummary(listOf(rhythm.value), sampleLogs(), today, DayOfWeek.MONDAY, RoomSize.NORMAL)
            RhythmTheme {
                TodayScreen(
                    plan = plan,
                    topOffer = null,
                    allActiveItems = plan.allActionableItems,
                    reduceMotion = true,
                    onRoomChange = {},
                    onMarkDone = { _, _ -> },
                    onSkip = {
                        skips++
                        rhythm.value = rhythm.value.copy(skippedOn = today)
                    },
                    onAcceptOffer = {},
                    onHideOffer = {},
                    onSnoozeDrifting = {},
                    onQuickLog = { _, _, _ -> },
                    onAddAndLogMemory = { _, _ -> },
                )
            }
        }
        rule.onNodeWithText("Water plants").performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset(-55f, 0f)) }
            up()
        }
        rule.waitForIdle()
        assertEquals(1, skips)

        rule.runOnIdle { rhythm.value = rhythm.value.copy(skippedOn = null) }
        rule.waitForIdle()
        assertEquals(1, skips)
        rule.onNodeWithText("Water plants").assertIsDisplayed()
    }

    @Test
    fun hiddenLateItemsAreNotSaidToWait() {
        val late = (1..4).map { Rhythm("x$it", "Late $it", "", Kind.EVERY_N_DAYS, everyDays = 5, seedDay = today - 20) }
        val plan = todaySummary(late, emptyList(), today, DayOfWeek.MONDAY, RoomSize.LIGHT)
        rule.setContent {
            RhythmTheme {
                TodayScreen(
                    plan, null, plan.allActionableItems, true, {}, { _, _ -> }, {}, {}, {}, {},
                    onQuickLog = { _, _, _ -> }, onAddAndLogMemory = { _, _ -> },
                )
            }
        }
        rule.onNodeWithText("2 more hidden, 2 due").assertIsDisplayed()
        rule.onNodeWithText("Show all").assertIsDisplayed()
    }

    @Test
    fun weekCardNeverCallsADriftedWeekSteady() {
        val walk = Rhythm("w", "Walk", "", Kind.PER_WEEK, perWeek = 3)
        val summary = weekSummary(listOf(walk), emptyList(), today + 6, DayOfWeek.MONDAY)
        rule.setContent { RhythmTheme { WeekScreen(summary) } }
        rule.onNodeWithText("Most drifted").assertIsDisplayed()
        rule.onNodeWithText("Walk drifted behind this week.").assertIsDisplayed()
    }

    @Test
    fun iconsMatchWholeWordsAndRespectThePick() {
        fun icon(name: String, hint: String = "") = resolveRhythmIcon(name, Kind.EVERY_N_DAYS, hint).id
        assertEquals("document", icon("Pay credit card"))
        assertEquals("wrench", icon("Wash car"))
        assertEquals("repeat", icon("Scarf"))
        assertEquals("book", icon("Wash car", "book"))
        assertEquals("bed", icon("Wash sheets", "bed"))
        assertEquals("plant", icon("Anything", "potted_plant"))
    }

    @Test
    fun onboardingPicksSurviveRecreation() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            RhythmTheme { OnboardingScreen(initialReminderOn = false, initialReminderMinute = 540, onFinish = { _, _, _ -> }) }
        }
        rule.onNodeWithText("Pick starter rhythms").performClick()
        rule.onNodeWithText("Wash sheets").performClick()
        rule.onNodeWithText("Next (5)").assertIsDisplayed()
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Next (5)").assertIsDisplayed()
    }

    @Test
    fun restoreAsksBeforeReplacing() {
        var confirmed = false
        rule.setContent {
            RhythmTheme {
                SettingsScreen(
                    settings = Settings(),
                    onUpdateReminder = { _, _ -> },
                    onUpdateDefaultRoom = {},
                    onUpdateTheme = {},
                    onUpdateReduceMotion = {},
                    onExportJson = { "{}" },
                    onImportJson = {},
                    onUpdateWeekStart = {},
                    onImportStarterPack = {},
                    onShowMessage = {},
                    pendingRestore = PendingRestore("{}", 5, 30, null, currentRhythmCount = 8, currentLogCount = 120),
                    onConfirmRestore = { confirmed = true },
                )
            }
        }
        rule.onNodeWithText("Your 8 rhythms and 120 logs will be replaced", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Replace").performClick()
        assertTrue(confirmed)
    }
}
