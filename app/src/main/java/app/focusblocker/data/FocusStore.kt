package app.focusblocker.data

import android.content.Context
import java.time.LocalDate

/**
 * Focus sessions and a count of blocked attempts. Kept in the app's
 * private settings on the phone, so they survive the app or the phone restarting.
 */
class FocusStore private constructor(context: Context) {

    companion object {
        @Volatile private var instance: FocusStore? = null

        fun get(context: Context): FocusStore =
            instance ?: synchronized(this) {
                instance ?: FocusStore(context.applicationContext).also { instance = it }
            }
    }

    private val prefs = context.getSharedPreferences("focus", Context.MODE_PRIVATE)

    /** When the current (or last) focus session started, in epoch ms. */
    val focusStart: Long get() = prefs.getLong("focus_start", 0L)

    /**
     * Focus blocks apps until this time, in epoch ms. 0 or a past time means no session.
     * There is no stop button: only a tap of a paired NFC tag can end a session early ([endFocus]).
     */
    val focusUntil: Long get() = prefs.getLong("focus_until", 0L)

    fun isFocusActive(now: Long = System.currentTimeMillis()): Boolean = now < focusUntil

    /**
     * Starts a session. If one is already running this can only make it longer (strict mode):
     * a new, earlier end time is ignored.
     */
    fun startFocus(until: Long, now: Long = System.currentTimeMillis()) {
        if (isFocusActive(now) && until <= focusUntil) return
        if (isFocusActive(now)) {
            prefs.edit().putLong("focus_until", until).apply()
            return
        }
        prefs.edit()
            .putLong("focus_start", now)
            .putLong("focus_until", until)
            .putInt("session_attempts", 0)
            .putLong("last_length", until - now)
            .apply()
    }

    /**
     * Ends the session now. Only called after a paired NFC tag was tapped.
     * Returns how long the session ran, in ms.
     */
    fun endFocus(now: Long = System.currentTimeMillis()): Long {
        val ran = (now - focusStart).coerceAtLeast(0L)
        if (isFocusActive(now)) prefs.edit().putLong("focus_until", now).apply()
        return ran
    }

    /** Length of the last session started, in ms; 2 hours if there hasn't been one. */
    val lastLengthMs: Long
        get() = prefs.getLong("last_length", 0L).takeIf { it >= 5 * 60_000L } ?: (2 * 3_600_000L)

    // ---- Attempts ---------------------------------------------------------------------

    /** Counts one blocked attempt. */
    fun countAttempt() {
        val today = LocalDate.now().toString()
        val todayCount = if (prefs.getString("attempts_day", null) == today) prefs.getInt("attempts_today", 0) else 0
        prefs.edit()
            .putString("attempts_day", today)
            .putInt("attempts_today", todayCount + 1)
            .putInt("session_attempts", prefs.getInt("session_attempts", 0) + (if (isFocusActive()) 1 else 0))
            .apply()
    }

    /** Blocked attempts today, across all apps. */
    fun attemptsToday(): Int =
        if (prefs.getString("attempts_day", null) == LocalDate.now().toString()) prefs.getInt("attempts_today", 0) else 0

    /** Blocked attempts during the current focus session. */
    fun sessionAttempts(): Int = prefs.getInt("session_attempts", 0)
}
