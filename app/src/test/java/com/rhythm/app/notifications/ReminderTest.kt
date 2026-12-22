package com.rhythm.app.notifications

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.rhythm.core.Kind
import com.rhythm.core.Rhythm
import com.rhythm.core.RoomSize
import com.rhythm.core.todaySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val posted get() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
    private val today = 20_000

    @Before
    fun allowNotifications() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun remind(vararg rhythms: Rhythm) = ReminderScheduler(app)
        .showDailyReminder(todaySummary(rhythms.toList(), emptyList(), today, DayOfWeek.MONDAY, RoomSize.FULL))

    private fun every(name: String, days: Int, lastDone: Int) =
        Rhythm(name, name, "", Kind.EVERY_N_DAYS, everyDays = days, seedDay = today - lastDone)

    @Test
    fun dueSoonNeverNotifies() {
        remind(every("Dentist", 180, lastDone = 175))
        assertTrue(posted.isEmpty())
    }

    @Test
    fun lateItemsNotifyAndCanAlertAgainTomorrow() {
        remind(every("Dentist", 180, lastDone = 175), every("Plants", 5, lastDone = 9))
        val n = posted.single()
        assertEquals("1 rhythm needs you", n.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Plants is ready.", n.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(0, n.flags and Notification.FLAG_ONLY_ALERT_ONCE)
    }
}
