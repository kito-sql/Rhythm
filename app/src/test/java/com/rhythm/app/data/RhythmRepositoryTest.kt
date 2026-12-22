package com.rhythm.app.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rhythm.core.Kind
import com.rhythm.core.Mode
import com.rhythm.core.Rhythm
import com.rhythm.core.RoomSize
import com.rhythm.core.SeedChoice
import com.rhythm.core.Source
import com.rhythm.core.StarterItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RhythmRepositoryTest {

    private lateinit var db: RhythmDatabase
    private lateinit var settingsFile: File
    private lateinit var settingsStore: SettingsStore
    private lateinit var repository: RhythmRepository
    private val safetyFile = File.createTempFile("rhythm_safety_", ".json").also { it.delete() }
    private var dataChangedCount = 0
    private val scheduledSettings = mutableListOf<Settings>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, RhythmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsFile = File.createTempFile("rhythm_test_settings_", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(UnconfinedTestDispatcher() + Job()),
            produceFile = { settingsFile },
        )
        settingsStore = SettingsStore(dataStore)
        dataChangedCount = 0
        scheduledSettings.clear()
        repository = RhythmRepository(
            db = db,
            settingsStore = settingsStore,
            onDataChanged = { dataChangedCount++ },
            onScheduleChanged = { scheduledSettings.add(it) },
            safetyFile = safetyFile,
        )
    }

    @After
    fun tearDown() {
        db.close()
        settingsFile.delete()
        safetyFile.delete()
    }

    @Test
    fun settingsDefaultsMatchProductPlan() = runTest {
        val defaults = settingsStore.current()
        assertFalse(defaults.onboarded)
        assertEquals(RoomSize.NORMAL, defaults.defaultRoom)
        assertTrue(defaults.reminderOn)
        assertEquals(9 * 60, defaults.reminderMinute)
        assertEquals(AppTheme.LIGHT, defaults.theme)
        assertFalse(defaults.reduceMotion)
        assertNull(defaults.weekStartDayOfWeek)
    }

    @Test
    fun logCompletionAlwaysCreatesDistinctRandomUuidsAndClearsSkip() = runTest {
        val rhythm = repository.addRhythm(
            Rhythm(
                id = UUID.randomUUID().toString(),
                name = "Walk",
                icon = "walk",
                kind = Kind.PER_WEEK,
                perWeek = 3,
                createdDay = 20000,
            ),
        )
        repository.skipToday(rhythm.id, 20005)
        assertEquals(20005, repository.getRhythm(rhythm.id)?.skippedOn)

        val log1 = repository.logCompletion(rhythm.id, day = 20005, mode = Mode.FULL, source = Source.APP)
        val log2 = repository.logCompletion(rhythm.id, day = 20005, mode = Mode.TINY, source = Source.WIDGET)
        assertNotEquals(log1.id, log2.id)
        assertNull(repository.getRhythm(rhythm.id)?.skippedOn)

        assertEquals(2, repository.logs.first().size)
        repository.undoLog(log2.id)
        assertEquals(listOf(log1.id), repository.logs.first().map { it.id })
    }

    @Test
    fun editingAndArchivingKeepHistory() = runTest {
        val r = repository.addRhythm(
            Rhythm(id = UUID.randomUUID().toString(), name = "Plants", icon = "", kind = Kind.EVERY_N_DAYS, everyDays = 5),
        )
        repeat(3) { repository.logCompletion(r.id, day = 20000 + it) }

        repository.updateRhythm(r.copy(name = "Water plants"))
        assertEquals(3, repository.logs.first().size)
        repository.setArchived(r.id, true)
        repository.setArchived(r.id, false)
        assertEquals(3, repository.logs.first().size)
        assertEquals("Water plants", repository.getRhythm(r.id)?.name)
    }

    @Test
    fun removedLogCanBeRestoredWithItsNote() = runTest {
        val r = repository.addRhythm(
            Rhythm(id = UUID.randomUUID().toString(), name = "Plants", icon = "", kind = Kind.JUST_LOG),
        )
        val log = repository.logCompletion(r.id, day = 20000)
        repository.setNote(log.id, " Balcony too ")
        val saved = repository.getLog(log.id)!!
        assertEquals("Balcony too", saved.note)
        repository.deleteLog(log.id)
        repository.restoreLog(saved)
        assertEquals(listOf(saved), repository.logs.first())
    }

    @Test
    fun restoreKeepsASafetyCopyOfWhatItReplaced() = runTest {
        val empty = repository.exportJson()
        repository.addRhythm(
            Rhythm(id = UUID.randomUUID().toString(), name = "Plants", icon = "", kind = Kind.JUST_LOG),
        )
        assertTrue(repository.importJson(empty).isSuccess)
        assertTrue(repository.rhythms.first().isEmpty())

        assertTrue(repository.importJson(repository.readSafetyCopy()!!).isSuccess)
        assertEquals("Plants", repository.rhythms.first().single().name)
    }

    @Test
    fun deleteRhythmCascadesLogs() = runTest {
        val rhythm = repository.addRhythm(
            Rhythm(
                id = UUID.randomUUID().toString(),
                name = "Plants",
                icon = "leaf",
                kind = Kind.EVERY_N_DAYS,
                everyDays = 5,
            ),
        )
        repository.logCompletion(rhythm.id, day = 20000)
        assertEquals(1, repository.logs.first().size)

        repository.deleteRhythm(rhythm.id)
        assertTrue(repository.rhythms.first().isEmpty())
        assertTrue(repository.logs.first().isEmpty())
    }

    @Test
    fun offerAcceptUndoAndHideWork() = runTest {
        val rhythm = repository.addRhythm(
            Rhythm(
                id = UUID.randomUUID().toString(),
                name = "Haircut",
                icon = "cut",
                kind = Kind.JUST_LOG,
            ),
        )
        repository.hideOffer(rhythm.id, today = 20000)
        assertEquals(20030, repository.getRhythm(rhythm.id)?.suggestHiddenUntil)

        repository.acceptOffer(rhythm.id, suggestedEveryDays = 32)
        val accepted = repository.getRhythm(rhythm.id)!!
        assertEquals(Kind.EVERY_N_DAYS, accepted.kind)
        assertEquals(32, accepted.everyDays)
        assertNull(accepted.suggestHiddenUntil)

        repository.undoAcceptOffer(rhythm.id, previousSuggestHiddenUntil = 20030)
        val reverted = repository.getRhythm(rhythm.id)!!
        assertEquals(Kind.JUST_LOG, reverted.kind)
        assertNull(reverted.everyDays)
        assertEquals(20030, reverted.suggestHiddenUntil)
    }

    @Test
    fun snoozeDriftingAndPauseWork() = runTest {
        val a = repository.addRhythm(
            Rhythm(id = UUID.randomUUID().toString(), name = "A", icon = "a", kind = Kind.EVERY_N_DAYS, everyDays = 5),
        )
        val b = repository.addRhythm(
            Rhythm(id = UUID.randomUUID().toString(), name = "B", icon = "b", kind = Kind.EVERY_N_DAYS, everyDays = 7),
        )
        repository.snoozeDrifting(listOf(a.id, b.id), today = 20000, untilDay = 20002)
        assertEquals(20002, repository.getRhythm(a.id)?.pausedUntil)
        assertEquals(20002, repository.getRhythm(b.id)?.pausedUntil)

        // Resuming two days in keeps credit for the two paused days.
        repository.resume(a.id, today = 20002)
        val resumed = repository.getRhythm(a.id)!!
        assertFalse(resumed.isPausedOn(20002))
        assertEquals(2, resumed.pausedDaysBetween(19990, 20002))

        // Pausing again and resuming the same day adds nothing, but keeps the earlier 3 days.
        repository.pause(b.id, today = 20010, untilDay = 20016)
        repository.resume(b.id, today = 20010)
        assertEquals(3, repository.getRhythm(b.id)!!.pausedDaysBetween(19990, 20010))

        val fresh = repository.addRhythm(
            Rhythm(id = UUID.randomUUID().toString(), name = "C", icon = "", kind = Kind.JUST_LOG, createdDay = 20000),
        )
        repository.pause(fresh.id, today = 20000, untilDay = 20006)
        repository.resume(fresh.id, today = 20000)
        assertNull(repository.getRhythm(fresh.id)?.pausedUntil)
    }

    @Test
    fun completeOnboardingSavesRhythmsAndSchedulesReminder() = runTest {
        val starters = listOf(
            StarterItem("Wash sheets", "bed", Kind.EVERY_N_DAYS, everyDays = 14) to SeedChoice.ABOUT_A_WEEK_AGO,
            StarterItem("Walk", "walk", Kind.PER_WEEK, perWeek = 3, tiny = "5 min") to SeedChoice.TODAY,
        )
        repository.completeOnboarding(
            items = starters,
            reminderOn = true,
            reminderMinute = 8 * 60 + 15,
            today = 20000,
        )
        val saved = repository.rhythms.first()
        assertEquals(2, saved.size)
        val sheets = saved.first { it.name == "Wash sheets" }
        assertEquals(19993, sheets.seedDay)
        val walk = saved.first { it.name == "Walk" }
        assertEquals(20000, walk.seedDay)

        val settings = settingsStore.current()
        assertTrue(settings.onboarded)
        assertTrue(settings.reminderOn)
        assertEquals(8 * 60 + 15, settings.reminderMinute)
        assertEquals(1, scheduledSettings.size)
        assertTrue(dataChangedCount > 0)
    }

    @Test
    fun importJsonRestoresDataReschedulesAndRejectsCorruptionSafely() = runTest {
        val r = repository.addRhythm(
            Rhythm(
                id = UUID.randomUUID().toString(),
                name = "Plants",
                icon = "leaf",
                kind = Kind.EVERY_N_DAYS,
                everyDays = 5,
            ),
        )
        repository.logCompletion(r.id, day = 20000, note = "Balcony too")
        settingsStore.update {
            it.copy(onboarded = true, reminderOn = true, reminderMinute = 10 * 60, theme = AppTheme.DARK)
        }
        val exported = repository.exportJson()

        // Wipe state & change settings
        repository.deleteRhythm(r.id)
        settingsStore.update { it.copy(reminderOn = false, theme = AppTheme.LIGHT) }
        scheduledSettings.clear()

        // Bad JSON fails without wiping valid backup path
        val badResult = repository.importJson("{bad json")
        assertTrue(badResult.isFailure)
        assertEquals(0, repository.rhythms.first().size)

        // Valid JSON restores everything and reschedules reminders
        val okResult = repository.importJson(exported)
        assertTrue(okResult.isSuccess)
        assertEquals(1, okResult.getOrThrow())
        assertEquals(1, repository.rhythms.first().size)
        assertEquals(1, repository.logs.first().size)
        assertEquals(AppTheme.DARK, settingsStore.current().theme)
        assertEquals(1, scheduledSettings.size)
        assertTrue(scheduledSettings.first().reminderOn)
        assertEquals(10 * 60, scheduledSettings.first().reminderMinute)
    }
}
