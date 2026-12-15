package app.focusblocker.data

import android.content.Context
import java.time.LocalDate

/**
 * Focus sessions, the emergency unlock and a count of blocked attempts. Kept in the app's
 * private settings on the phone, so they survive the app or the phone restarting.
 */
class FocusStore private constructor(context: Context) {

    companion object {
        /** How long an emergency unlock makes you wait. */
        const val EMERGENCY_WAIT_MS = 15 * 60_000L

        @Volatile private var instance: FocusStore? = null

        fun get(context: Context): FocusStore =
            instance ?: synchronized(this) {
                instance ?: FocusStore(context.applicationContext).also { instance = it }
            }
    }

    private val prefs = context.getSharedPreferences("focus", Context.MODE_PRIVATE)

    /** When the current (or last) focus session started, in epoch ms. */
    val focusStart: Long get() = prefs.getLong("focus_start", 0L)

    /** Focus blocks apps until this time, in epoch ms. 0 or a past time means no session. */
    val focusUntil: Long get() = prefs.getLong("focus_until", 0L)

    fun isFocusActive(now: Long = System.currentTimeMillis()): Boolean = now < focusUntil

    fun startFocus(until: Long, now: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong("focus_start", now)
            .putLong("focus_until", until)
            .putInt("session_attempts", 0)
            .remove("emergency_ready_at")
            .apply()
    }

    // ---- Emergency unlock -------------------------------------------------------------
    // Asking for it starts a 15-minute wait. When the wait is over, the focus session ends
    // and the bad-app limit is lifted for the rest of the day. It can be cancelled while waiting.

    /** When a requested emergency unlock takes effect, or 0 if none is pending. */
    val emergencyReadyAt: Long get() = prefs.getLong("emergency_ready_at", 0L)

    fun isEmergencyPending(): Boolean = emergencyReadyAt > 0L

    fun requestEmergency(now: Long = System.currentTimeMillis()) {
        if (!isEmergencyPending()) prefs.edit().putLong("emergency_ready_at", now + EMERGENCY_WAIT_MS).apply()
    }

    fun cancelEmergency() {
        prefs.edit().remove("emergency_ready_at").apply()
    }

    /** Applies a pending unlock once its wait is over. Returns true if it just took effect. */
    fun applyEmergencyIfDue(now: Long = System.currentTimeMillis()): Boolean {
        val readyAt = emergencyReadyAt
        if (readyAt == 0L || now < readyAt) return false
        prefs.edit()
            .remove("emergency_ready_at")
            .putLong("focus_until", minOf(focusUntil, now))
            .putString("limit_off_day", LocalDate.now().toString())
            .apply()
        return true
    }

    /** True if an emergency unlock lifted today's bad-app limit. */
    fun isLimitLiftedToday(): Boolean = prefs.getString("limit_off_day", null) == LocalDate.now().toString()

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
