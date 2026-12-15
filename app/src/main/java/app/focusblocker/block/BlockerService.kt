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
import app.focusblocker.data.FocusStore
import app.focusblocker.data.Sites
import app.focusblocker.work.UsageSaveWorker
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Android tells this service whenever another app's window comes to the front. If that app is
 * blocked, the service shows the blocked screen over it. For other apps it only looks at which
 * app is open. In Chrome it also reads the address bar, so listed websites can be blocked; it
 * reads nothing else on the screen.
 */
class BlockerService : AccessibilityService() {

    companion object {
        /** Browsers whose address bar is read. All Chrome builds use the same layout. */
        private val BROWSERS = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.chrome.canary",
        )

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

    /** Windows from these don't count as "switching app" (notification shade, keyboard). */
    private var passThrough: Set<String> = emptySet()

    /** The app currently in front, as far as we know. */
    @Volatile private var current: String? = null
    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L

    private val recheck = Runnable { checkCurrent() }

    /** The site last checked in the browser in front, so each page is checked once. */
    private var lastHost: String? = null
    private var lastSiteBlock: String? = null
    private var lastSiteBlockAt = 0L
    private var siteCheckPending = false
    private val siteCheck = Runnable {
        siteCheckPending = false
        checkSite(force = false)
    }
    private val siteRecheck = Runnable { checkSite(force = true) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        worker = Executors.newSingleThreadExecutor()
        policy = BlockPolicy(this)
        passThrough = buildSet {
            add("com.android.systemui")
            getSystemService(InputMethodManager::class.java)?.enabledInputMethodList?.mapTo(this) { it.packageName }
        }
        UsageSaveWorker.schedule(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            // Chrome's page or address bar changed. Wait for it to settle, then read the bar.
            if (pkg == current && pkg in BROWSERS && !siteCheckPending) {
                siteCheckPending = true
                main.postDelayed(siteCheck, 400)
            }
            return
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (pkg in passThrough) return
        if (pkg == current && pkg != lastBlockPkg) return // same app, nothing new
        current = pkg
        lastHost = null
        main.removeCallbacks(siteRecheck)
        checkCurrent()
    }

    /**
     * Reads the address bar of the browser in front and blocks the site if it's listed. Skipped
     * while the bar is being typed in, so a half-typed address or search isn't judged.
     */
    private fun checkSite(force: Boolean) {
        val pkg = current ?: return
        if (pkg !in BROWSERS) return
        val host = try {
            readHost(pkg)
        } catch (e: Exception) {
            null
        } ?: return
        if (host == lastHost && !force) return
        lastHost = host
        main.removeCallbacks(siteRecheck)
        worker.execute {
            val verdict = try {
                policy.checkSite(host)
            } catch (e: Exception) {
                Verdict(null, 60_000L)
            }
            main.post { onSiteVerdict(pkg, host, verdict) }
        }
    }

    private fun readHost(pkg: String): String? {
        val root = rootInActiveWindow ?: return null
        if (root.packageName?.toString() != pkg) return null
        val bar = root.findAccessibilityNodeInfosByViewId("$pkg:id/url_bar").firstOrNull() ?: return null
        if (bar.isFocused) return null // the user is typing
        return Sites.hostOf(bar.text?.toString() ?: return null)
    }

    private fun onSiteVerdict(pkg: String, host: String, verdict: Verdict) {
        if (pkg != current || host != lastHost) return // moved on
        val reason = verdict.reason
        if (reason == null) {
            verdict.recheckInMs?.let { main.postDelayed(siteRecheck, it) }
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (host == lastSiteBlock && now - lastSiteBlockAt < 1_500) return
        lastSiteBlock = host
        lastSiteBlockAt = now
        // Leave the page first (Back), so Chrome isn't sitting on it when the user returns.
        // If the previous page is blocked too, it's caught again next time Chrome is opened.
        performGlobalAction(GLOBAL_ACTION_BACK)
        lastHost = null
        FocusStore.get(this).countAttempt()
        // A short wait so the Back lands on Chrome, not on the blocked screen.
        main.postDelayed({ startActivity(BlockedActivity.intent(this, pkg, reason, site = host)) }, 250)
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
            // The browser itself is allowed: check the site it's showing.
            if (pkg in BROWSERS) checkSite(force = true)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        if (::worker.isInitialized) worker.shutdownNow()
        super.onDestroy()
    }
}
