package app.focusblocker.block

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import app.focusblocker.block.reels.InstagramIds
import app.focusblocker.block.reels.ReelsGuard
import app.focusblocker.data.FocusStore
import app.focusblocker.work.UsageSaveWorker
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Android tells this service whenever another app's window comes to the front. If that app is
 * blocked, the service shows the blocked screen over it. For apps it only looks at which app is
 * open. Inside Instagram it also checks a few view ids to spot Reels ([ReelsGuard]); it never
 * reads text, captions, names or messages.
 */
class BlockerService : AccessibilityService() {

    companion object {
        /** True if the user has switched this service on in Accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            val am = context.getSystemService(AccessibilityManager::class.java) ?: return false
            val me = ComponentName(context, BlockerService::class.java)
            return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
                val si = it.resolveInfo.serviceInfo
                ComponentName(si.packageName, si.name) == me
            }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var worker: ExecutorService
    private lateinit var policy: BlockPolicy
    private var reels: ReelsGuard? = null

    /** Windows from these don't count as "switching app" (notification shade, keyboard). */
    private var passThrough: Set<String> = emptySet()

    /** The app currently in front, as far as we know. */
    @Volatile private var current: String? = null
    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L

    private val recheck = Runnable { checkCurrent() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        worker = Executors.newSingleThreadExecutor()
        policy = BlockPolicy(this)
        passThrough = buildSet {
            add("com.android.systemui")
            getSystemService(InputMethodManager::class.java)?.enabledInputMethodList?.mapTo(this) { it.packageName }
        }
        reels = ReelsGuard(this)
        UsageSaveWorker.schedule(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.packageName?.toString() == InstagramIds.PACKAGE) reels?.onInstagramEvent()
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in passThrough) return
        if (pkg == current && pkg != lastBlockPkg) return // same app, nothing new
        current = pkg
        checkCurrent()
    }

    private fun checkCurrent() {
        main.removeCallbacks(recheck)
        val pkg = current ?: return
        worker.execute {
            val verdict = try {
                policy.check(pkg)
            } catch (e: Exception) {
                Verdict(null, 60_000L) // never crash the service; try again later
            }
            main.post { onVerdict(pkg, verdict) }
        }
    }

    private fun onVerdict(pkg: String, verdict: Verdict) {
        if (pkg != current) return // the user already moved on
        val reason = verdict.reason
        if (reason != null) {
            val now = SystemClock.elapsedRealtime()
            // Some apps fire several window events as they open; only react once.
            if (pkg == lastBlockPkg && now - lastBlockAt < 1_500) return
            lastBlockPkg = pkg
            lastBlockAt = now
            FocusStore.get(this).countAttempt()
            startActivity(BlockedActivity.intent(this, pkg, reason))
        } else {
            if (pkg == lastBlockPkg) lastBlockPkg = null
            verdict.recheckInMs?.let { main.postDelayed(recheck, it) }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        reels?.stop()
        if (::worker.isInitialized) worker.shutdownNow()
        super.onDestroy()
    }
}
