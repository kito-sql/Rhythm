package com.rhythm.app

import android.app.Application
import com.rhythm.app.data.RhythmDatabase
import com.rhythm.app.data.RhythmRepository
import com.rhythm.app.data.SettingsStore
import com.rhythm.app.data.resolveWeekStart
import com.rhythm.app.notifications.ReminderScheduler
import com.rhythm.app.widget.RhythmWidgetUpdater
import com.rhythm.core.RoomSize
import com.rhythm.core.todaySummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/**
 * Manual dependency container for Rhythm (zero Hilt/Koin).
 */
class RhythmApp : Application() {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: RhythmDatabase by lazy { RhythmDatabase.create(this) }

    val settingsStore: SettingsStore by lazy { SettingsStore(this) }

    val reminders: ReminderScheduler by lazy { ReminderScheduler(this) }

    val widgetUpdater: RhythmWidgetUpdater = RhythmWidgetUpdater

    val repository: RhythmRepository by lazy {
        RhythmRepository(
            db = database,
            settingsStore = settingsStore,
            onDataChanged = { onDataChanged() },
            safetyFile = File(filesDir, "before-last-restore.json"),
            onScheduleChanged = { settings -> reminders.scheduleDaily(settings) },
        )
    }

    private fun onDataChanged() {
        widgetUpdater.refreshAll(this)
        appScope.launch {
            runCatching {
                val settings = settingsStore.current()
                val (rhythms, logs) = repository.getSnapshot()
                val today = LocalDate.now().toEpochDay().toInt()
                val plan = todaySummary(
                    rhythms = rhythms,
                    logs = logs,
                    today = today,
                    weekStart = resolveWeekStart(settings),
                    room = RoomSize.FULL,
                )
                if (plan.allActionableItems.none { it.freshness.isDueNow }) {
                    reminders.cancelReminderNotification()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        reminders.ensureChannels()
        appScope.launch {
            val current = settingsStore.current()
            if (current.onboarded && current.reminderOn) {
                reminders.ensureScheduled(current)
            } else {
                reminders.cancelDaily()
            }
        }
    }
}
