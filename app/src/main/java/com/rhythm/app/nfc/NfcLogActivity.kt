package com.rhythm.app.nfc

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import com.rhythm.app.RhythmApp
import com.rhythm.core.Mode
import com.rhythm.core.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * Transparent trampoline activity for `rhythm://log/<uuid>` NFC sticker taps and VIEW intents.
 *
 * Security & UX guarantees:
 * - Strictly validates URI scheme/host/UUID before touching Room.
 * - Rejects unknown or archived rhythms gracefully.
 * - 10s per-rhythm in-memory debounce suppresses accidental double-taps.
 * - Writes log on [RhythmApp.appScope] so calling [finish] immediately never cancels persistence.
 */
class NfcLogActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val rhythmId = NfcTags.parseRhythmId(intent?.data)
        if (rhythmId == null) {
            Toast.makeText(this, "Invalid Rhythm tag.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val nowMs = System.currentTimeMillis()
        if (shouldDebounce(rhythmId, nowMs)) {
            finish()
            return
        }

        val app = applicationContext as? RhythmApp
        if (app == null) {
            finish()
            return
        }

        val today = LocalDate.now().toEpochDay().toInt()
        app.appScope.launch(Dispatchers.IO) {
            val rhythm = app.repository.getRhythm(rhythmId)
            if (rhythm == null || rhythm.archived) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, "Rhythm not found.", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            val log = app.repository.logCompletion(
                rhythmId = rhythm.id,
                day = today,
                mode = Mode.FULL,
                source = Source.TAG,
                at = nowMs,
            )

            vibrateSuccess(app)
            app.reminders.showNfcUndoNotification(
                rhythmName = rhythm.name,
                logId = log.id,
                mode = log.mode,
            )
        }

        finish()
    }

    companion object {
        const val DEBOUNCE_MS = 10_000L

        private val recentTaps = ConcurrentHashMap<String, Long>()

        /**
         * Returns `true` if a tap for [rhythmId] occurred within [DEBOUNCE_MS].
         * Records [nowMs] atomically when not debounced.
         */
        internal fun shouldDebounce(rhythmId: String, nowMs: Long): Boolean {
            // Opportunistically prune expired entries so the map stays tiny.
            recentTaps.entries.removeIf { nowMs - it.value >= DEBOUNCE_MS }

            var debounced = false
            recentTaps.compute(rhythmId) { _, lastMs ->
                if (lastMs != null && nowMs - lastMs in 0 until DEBOUNCE_MS) {
                    debounced = true
                    lastMs
                } else {
                    nowMs
                }
            }
            return debounced
        }

        internal fun clearDebounceForTest() {
            recentTaps.clear()
        }

        private fun vibrateSuccess(context: Context) {
            val effect = VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val manager = context.getSystemService(VibratorManager::class.java)
                    manager?.defaultVibrator?.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    vibrator?.vibrate(effect)
                }
            }
        }
    }
}
