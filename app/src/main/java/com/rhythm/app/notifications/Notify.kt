package com.rhythm.app.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rhythm.app.MainActivity
import com.rhythm.app.R
import com.rhythm.app.RhythmApp
import com.rhythm.app.data.Settings
import com.rhythm.app.data.resolveWeekStart
import com.rhythm.app.nfc.NfcTags
import com.rhythm.core.Mode
import com.rhythm.core.RoomSize
import com.rhythm.core.TodayPlan
import com.rhythm.core.todaySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object NotifyConstants {
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_NFC_LOG = "nfc_log"

    const val REMINDER_NOTIFICATION_ID = 1001
    const val NFC_LOG_NOTIFICATION_ID = 2001

    const val ACTION_DAILY_REMINDER = "com.rhythm.app.action.DAILY_REMINDER"
    const val ACTION_UNDO_NFC_LOG = "com.rhythm.app.action.UNDO_NFC_LOG"
    const val EXTRA_LOG_ID = "extra_log_id"

    private const val DAILY_REQUEST_CODE = 10001
    private const val WINDOW_LENGTH_MS = 15L * 60L * 1000L

    internal fun dailyAlarmRequestCode(): Int = DAILY_REQUEST_CODE
    internal fun windowLengthMs(): Long = WINDOW_LENGTH_MS
}

/**
 * Pure formatting helper for calm daily reminder notification body copy.
 * Returns empty string when there are no items.
 */
fun formatCalmReminderBody(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> "${names[0]} is ready."
    2 -> "${names[0]} and ${names[1]} are ready."
    else -> "${names[0]}, ${names[1]} and ${names.size - 2} more are ready."
}

/**
 * Computes the next epoch-millis trigger for [minuteOfDay] strictly after [now].
 */
fun nextReminderTriggerMillis(
    minuteOfDay: Int,
    now: LocalDateTime = LocalDateTime.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): Long {
    val clamped = minuteOfDay.coerceIn(0, 23 * 60 + 59)
    val time = LocalTime.of(clamped / 60, clamped % 60)
    var candidate = LocalDateTime.of(now.toLocalDate(), time)
    if (!candidate.isAfter(now)) {
        candidate = candidate.plusDays(1)
    }
    return candidate.atZone(zone).toInstant().toEpochMilli()
}

/**
 * Schedules calm, inexact daily reminders (no `SCHEDULE_EXACT_ALARM` permission needed)
 * and posts NFC tap confirmation notifications with an Undo action.
 */
class ReminderScheduler(private val context: Context) {

    private val appContext: Context = context.applicationContext

    fun ensureChannels() {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return

        val reminderChannel = NotificationChannel(
            NotifyConstants.CHANNEL_REMINDERS,
            appContext.getString(R.string.channel_reminder_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = appContext.getString(R.string.channel_reminder_desc)
        }

        val nfcChannel = NotificationChannel(
            NotifyConstants.CHANNEL_NFC_LOG,
            appContext.getString(R.string.channel_nfc_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = appContext.getString(R.string.channel_nfc_desc)
        }

        manager.createNotificationChannels(listOf(reminderChannel, nfcChannel))
    }

    fun scheduleDaily(settings: Settings) {
        if (!settings.onboarded || !settings.reminderOn) {
            cancelDaily()
            return
        }
        scheduleDaily(settings.reminderMinute)
    }

    fun scheduleDaily(minuteOfDay: Int) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val triggerAtMs = nextReminderTriggerMillis(minuteOfDay)
        val pendingIntent = dailyReminderPendingIntent()

        // Inexact window keeps battery friendly and needs zero exact-alarm permissions.
        // ReminderReceiver re-arms the next day's window after firing to stay DST-accurate.
        alarmManager.setWindow(
            AlarmManager.RTC_WAKEUP,
            triggerAtMs,
            NotifyConstants.windowLengthMs(),
            pendingIntent,
        )
    }

    /**
     * Schedules only if nothing is armed yet. Called on every process start, where rescheduling
     * inside today's delivery window would push today's reminder to tomorrow.
     */
    fun ensureScheduled(settings: Settings) {
        val armed = PendingIntent.getBroadcast(
            appContext,
            NotifyConstants.dailyAlarmRequestCode(),
            dailyReminderIntent(),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (armed == null) scheduleDaily(settings)
    }

    fun cancelDaily() {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = dailyReminderPendingIntent()
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun cancelReminderNotification() {
        NotificationManagerCompat.from(appContext)
            .cancel(NotifyConstants.REMINDER_NOTIFICATION_ID)
    }

    fun cancelNfcNotification() {
        NotificationManagerCompat.from(appContext)
            .cancel(NotifyConstants.NFC_LOG_NOTIFICATION_ID)
    }

    fun canPostNotifications(): Boolean {
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission") // Guarded by canPostNotifications().
    fun showDailyReminder(plan: TodayPlan) {
        // "Due soon" is visible in the app but is not worth a notification.
        val readyNames = plan.allActionableItems.filter { it.freshness.isDueNow }.map { it.rhythm.name }
        if (readyNames.isEmpty()) {
            // Silent when calm — clear any stale reminder notification.
            cancelReminderNotification()
            return
        }
        if (!canPostNotifications()) return

        ensureChannels()

        val body = formatCalmReminderBody(readyNames)

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            appContext,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (readyNames.size == 1) {
            "1 rhythm needs you"
        } else {
            "${readyNames.size} rhythms need you"
        }

        val notification = NotificationCompat.Builder(appContext, NotifyConstants.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_rhythm)
            .setColor(0xFF1F6E4E.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentPi)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext)
                .notify(NotifyConstants.REMINDER_NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("MissingPermission") // Guarded by canPostNotifications().
    fun showNfcUndoNotification(rhythmName: String, logId: String, mode: Mode) {
        if (!canPostNotifications()) return

        ensureChannels()

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            appContext,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val undoIntent = Intent(appContext, ReminderReceiver::class.java).apply {
            action = NotifyConstants.ACTION_UNDO_NFC_LOG
            putExtra(NotifyConstants.EXTRA_LOG_ID, logId)
        }
        val undoPi = PendingIntent.getBroadcast(
            appContext,
            logId.hashCode(),
            undoIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (mode == Mode.TINY) {
            "Logged $rhythmName (tiny)"
        } else {
            "Logged $rhythmName"
        }

        val notification = NotificationCompat.Builder(appContext, NotifyConstants.CHANNEL_NFC_LOG)
            .setSmallIcon(R.drawable.ic_stat_rhythm)
            .setColor(0xFF1F6E4E.toInt())
            .setContentTitle(title)
            .setContentText("Tap Undo if that was accidental.")
            .setContentIntent(contentPi)
            .addAction(0, appContext.getString(R.string.action_undo), undoPi)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000L)
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext)
                .notify(NotifyConstants.NFC_LOG_NOTIFICATION_ID, notification)
        }
    }

    private fun dailyReminderIntent(): Intent =
        Intent(appContext, ReminderReceiver::class.java).apply {
            action = NotifyConstants.ACTION_DAILY_REMINDER
        }

    private fun dailyReminderPendingIntent(): PendingIntent {
        return PendingIntent.getBroadcast(
            appContext,
            NotifyConstants.dailyAlarmRequestCode(),
            dailyReminderIntent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? RhythmApp ?: return
        val action = intent?.action ?: return
        val pendingResult = goAsync()

        app.appScope.launch(Dispatchers.IO) {
            try {
                when (action) {
                    NotifyConstants.ACTION_DAILY_REMINDER -> {
                        val settings = app.settingsStore.current()
                        if (settings.onboarded && settings.reminderOn) {
                            val (rhythms, logs) = app.repository.getSnapshot()
                            val today = LocalDate.now().toEpochDay().toInt()
                            val plan = todaySummary(
                                rhythms = rhythms,
                                logs = logs,
                                today = today,
                                weekStart = resolveWeekStart(settings),
                                room = RoomSize.FULL,
                            )
                            app.reminders.showDailyReminder(plan)
                            // Re-arm for tomorrow so DST changes never drift.
                            app.reminders.scheduleDaily(settings)
                        } else {
                            app.reminders.cancelDaily()
                        }
                    }

                    NotifyConstants.ACTION_UNDO_NFC_LOG -> {
                        val logId = intent.getStringExtra(NotifyConstants.EXTRA_LOG_ID)
                        if (NfcTags.isValidUuid(logId)) {
                            app.repository.undoLog(logId!!)
                        }
                        app.reminders.cancelNfcNotification()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? RhythmApp ?: return
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        app.appScope.launch(Dispatchers.IO) {
            try {
                app.reminders.ensureChannels()
                val settings = app.settingsStore.current()
                app.reminders.scheduleDaily(settings)
                app.widgetUpdater.refreshAllNow(app)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
