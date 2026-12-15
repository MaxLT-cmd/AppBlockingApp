package app.focusblocker.block.reels

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import app.focusblocker.data.FocusStore
import app.focusblocker.data.ReelsSettings
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Watches Instagram and moves you off Reels, leaving the rest of Instagram alone:
 * - on the Reels tab it taps Instagram's Home tab;
 * - on a reel opened full screen (from the feed, Explore, a profile or a DM) it presses Back;
 * - if you're still on Reels after a few tries in a row, it goes to the phone's home screen.
 *
 * It only looks up the view ids in [InstagramIds]. It never reads text, captions, names or messages.
 */
class ReelsGuard(private val service: AccessibilityService) {

    private companion object {
        /** Wait for Instagram to settle after an event before looking. */
        const val SCAN_DELAY_MS = 150L
        /** Look again this long after acting, to check it worked. */
        const val VERIFY_DELAY_MS = 900L
        /** Minimum gap between two actions, so one swipe doesn't trigger several Backs. */
        const val ACTION_GAP_MS = 700L
        /** Tries closer together than this count as one attempt. */
        const val STREAK_RESET_MS = 5_000L
        /** After this many tries in a row, leave Instagram altogether. */
        const val TRIES_BEFORE_HOME = 3
        /** While capturing, record Instagram's screen this often. */
        const val CAPTURE_DELAY_MS = 3_000L
        const val MAX_CAPTURE_NODES = 4_000
    }

    private val settings = ReelsSettings.get(service)
    private val focus = FocusStore.get(service)
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("reels-guard").apply { start() }
    private val handler = Handler(thread.looper)
    private val scanQueued = AtomicBoolean(false)

    // Only touched on [thread].
    private var lastActionAt = 0L
    private var streak = 0
    private var lastToastAt = 0L
    private var captureQueued = false
    private var toastedRound = 0L

    private val scan = Runnable {
        scanQueued.set(false)
        try {
            scanNow()
        } catch (e: Exception) {
            // Instagram's window can vanish mid-scan. Never crash the blocker over it.
        }
    }
    private val capture = Runnable {
        captureQueued = false
        try {
            captureNow()
        } catch (e: Exception) {
        }
    }

    /** Called (on the main thread) for every accessibility event that comes from Instagram. */
    fun onInstagramEvent() {
        if (!settings.blockingNow() && !settings.capturing()) return
        if (scanQueued.compareAndSet(false, true)) handler.postDelayed(scan, SCAN_DELAY_MS)
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        thread.quitSafely()
    }

    private fun scanNow() {
        val root = service.rootInActiveWindow ?: return
        if (root.packageName?.toString() != InstagramIds.PACKAGE) return

        if (settings.capturing() && !captureQueued) {
            // While capturing, record Instagram every few seconds; the newest capture wins.
            captureQueued = true
            handler.postDelayed(capture, CAPTURE_DELAY_MS)
        }
        if (!settings.blockingNow()) return

        val screen = ReelsDetector.classify(findViews(root))
        if (screen == ReelsScreen.Other) return
        act(screen, root)
    }

    private fun findViews(root: AccessibilityNodeInfo): List<SeenView> {
        val bounds = Rect()
        return InstagramIds.all.flatMap { name ->
            root.findAccessibilityNodeInfosByViewId(InstagramIds.fullId(name)).map { node ->
                node.getBoundsInScreen(bounds)
                SeenView(name, onScreen = node.isVisibleToUser && !bounds.isEmpty, selected = node.isSelected)
            }
        }
    }

    private fun act(screen: ReelsScreen, root: AccessibilityNodeInfo) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastActionAt < ACTION_GAP_MS) {
            queueScan(VERIFY_DELAY_MS)
            return
        }
        streak = if (now - lastActionAt > STREAK_RESET_MS) 1 else streak + 1
        lastActionAt = now

        when {
            streak >= TRIES_BEFORE_HOME -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            screen == ReelsScreen.ReelsTab && tapHomeTab(root) -> Unit
            else -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        if (streak == 1) focus.countAttempt()
        settings.lastBlockedAt = System.currentTimeMillis()
        if (now - lastToastAt > 4_000L) {
            lastToastAt = now
            main.post { Toast.makeText(service, "Reels are blocked", Toast.LENGTH_SHORT).show() }
        }
        queueScan(VERIFY_DELAY_MS)
    }

    /** Taps Instagram's own Home tab, which leaves Reels without leaving Instagram. */
    private fun tapHomeTab(root: AccessibilityNodeInfo): Boolean =
        root.findAccessibilityNodeInfosByViewId(InstagramIds.fullId(InstagramIds.HOME_TAB))
            .firstOrNull { it.isVisibleToUser }
            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true

    private fun queueScan(delayMs: Long) {
        if (scanQueued.compareAndSet(false, true)) handler.postDelayed(scan, delayMs)
    }

    // ---- Capture ------------------------------------------------------------------------

    /**
     * Writes Instagram's current layout as a list of view ids, with what the detector decided,
     * so a broken detection can be fixed by updating [InstagramIds]. No text is recorded.
     */
    private fun captureNow() {
        if (!settings.capturing()) return
        val root = service.rootInActiveWindow ?: return
        if (root.packageName?.toString() != InstagramIds.PACKAGE) return

        val lines = mutableListOf<String>()
        var count = 0
        val bounds = Rect()
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (count++ >= MAX_CAPTURE_NODES || depth > 60) return
            val id = node.viewIdResourceName
            if (id != null) {
                node.getBoundsInScreen(bounds)
                val flags = buildList {
                    if (node.isVisibleToUser && !bounds.isEmpty) add("on screen")
                    if (node.isSelected) add("selected")
                    if (node.isClickable) add("clickable")
                }
                val name = id.removePrefix("${InstagramIds.PACKAGE}:id/")
                val cls = node.className?.toString()?.substringAfterLast('.') ?: "?"
                lines += "  ".repeat(depth.coerceAtMost(30)) + "$name ($cls) ${flags.joinToString(", ")}".trimEnd()
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)

        val verdict = ReelsDetector.classify(findViews(root))
        settings.captureReport = buildString {
            appendLine("Focus Blocker: Instagram screen capture")
            appendLine("Captured: ${DateFormat.getDateTimeInstance().format(Date())}")
            appendLine("Instagram version: ${instagramVersion(service)}")
            appendLine("Detector says: $verdict")
            appendLine("Reels setting: ${settings.mode.display}, blocking now: ${settings.blockingNow()}")
            appendLine("View ids (${lines.size}):")
            lines.forEach { appendLine(it) }
        }
        // Say so once; later captures in the same round just replace this one quietly.
        if (toastedRound != settings.captureUntil) {
            toastedRound = settings.captureUntil
            main.post { Toast.makeText(service, "Capturing Instagram's screen", Toast.LENGTH_SHORT).show() }
        }
    }
}

/** Instagram's version name, or "not installed". */
fun instagramVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(InstagramIds.PACKAGE, 0).versionName ?: "unknown"
} catch (e: Exception) {
    "not installed"
}
