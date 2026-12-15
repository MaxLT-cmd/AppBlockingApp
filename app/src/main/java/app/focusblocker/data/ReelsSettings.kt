package app.focusblocker.data

import android.content.Context

/** When Instagram Reels are blocked. */
enum class ReelsMode(val display: String) {
    Always("Always"),
    DuringFocus("During focus"),
    Off("Off"),
}

/** The Reels blocking setting, plus a little state the Focus tab shows. All on the phone. */
class ReelsSettings private constructor(context: Context) {

    companion object {
        @Volatile private var instance: ReelsSettings? = null

        fun get(context: Context): ReelsSettings =
            instance ?: synchronized(this) {
                instance ?: ReelsSettings(context.applicationContext).also { instance = it }
            }

        /** How long "Capture Instagram screen" keeps listening. */
        const val CAPTURE_WINDOW_MS = 2 * 60_000L
    }

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val focus = FocusStore.get(context)

    /** Blocks Reels by default: it's the reason this feature exists. */
    var mode: ReelsMode
        get() = runCatching { ReelsMode.valueOf(prefs.getString("reels_mode", null)!!) }.getOrDefault(ReelsMode.Always)
        set(value) = prefs.edit().putString("reels_mode", value.name).apply()

    /** True if Reels should be blocked right now. */
    fun blockingNow(now: Long = System.currentTimeMillis()): Boolean = when (mode) {
        ReelsMode.Always -> true
        ReelsMode.DuringFocus -> focus.isFocusActive(now)
        ReelsMode.Off -> false
    }

    /** When Reels were last blocked, in epoch ms (0 if never). */
    var lastBlockedAt: Long
        get() = prefs.getLong("reels_last_blocked", 0L)
        set(value) = prefs.edit().putLong("reels_last_blocked", value).apply()

    // ---- Capturing Instagram's screen layout, to fix detection after an Instagram update ----

    /** Until when the service records Instagram's view ids (0 if not capturing). */
    var captureUntil: Long
        get() = prefs.getLong("reels_capture_until", 0L)
        set(value) = prefs.edit().putLong("reels_capture_until", value).apply()

    fun capturing(now: Long = System.currentTimeMillis()) = now < captureUntil

    /** The last capture, as plain text: view ids and flags only, never what's written on screen. */
    var captureReport: String?
        get() = prefs.getString("reels_capture_report", null)
        set(value) = prefs.edit().putString("reels_capture_report", value).apply()
}
