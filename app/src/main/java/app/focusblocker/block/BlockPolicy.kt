package app.focusblocker.block

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodManager
import app.focusblocker.data.FocusStore
import app.focusblocker.data.Label
import app.focusblocker.data.LabelRepository
import app.focusblocker.data.LabelResolver
import app.focusblocker.data.SiteStore
import app.focusblocker.data.Sites
import app.focusblocker.data.UsageReader
import java.time.LocalDate

/** Why an app is blocked. */
enum class BlockReason { Focus, Limit }

/** The result of checking one app. */
class Verdict(
    /** Non-null when the app must be blocked now. */
    val reason: BlockReason?,
    /** When to check again while this app stays open, or null if there is no need. */
    val recheckInMs: Long?,
)

/**
 * Decides whether an app is blocked:
 * - during a focus session, Bad and N/A apps are blocked;
 * - outside focus, Bad apps are blocked once today's bad-app time reaches the daily limit.
 * Good apps, and apps the phone needs (home screen, phone, settings, keyboard), are never blocked.
 */
class BlockPolicy(context: Context) {
    private val app = context.applicationContext
    private val labels = LabelRepository(app)
    private val focus = FocusStore.get(app)
    private val reader = UsageReader(app)
    private val sites = SiteStore(app)
    private val safe: Set<String> by lazy { neverBlocked() }

    fun check(pkg: String, now: Long = System.currentTimeMillis()): Verdict {
        if (pkg in safe) return Verdict(null, null)

        val resolver = labels.resolver()
        val label = resolver.labelOf(pkg)
        if (label == Label.Good) return Verdict(null, null)

        if (focus.isFocusActive(now)) return Verdict(BlockReason.Focus, null)

        // N/A apps are only blocked during focus.
        if (label != Label.Bad) return Verdict(null, null)

        val used = badTimeToday(resolver)
        val left = labels.badLimitMs - used
        if (left <= 0) return Verdict(BlockReason.Limit, null)
        // Check again around when the limit runs out (time in this app counts down the limit).
        return Verdict(null, left.coerceIn(5_000L, 60_000L))
    }

    /**
     * Same rules for a website open in Chrome: during focus, Bad and N/A sites are blocked;
     * outside focus, Bad sites are blocked once today's bad-app time reaches the daily limit.
     * Sites that aren't listed are Good. [host] is the address bar's host, e.g. "old.reddit.com".
     */
    fun checkSite(host: String, now: Long = System.currentTimeMillis()): Verdict {
        val label = Sites.match(host, sites.all())?.second ?: Label.Good
        if (label == Label.Good) return Verdict(null, null)

        if (focus.isFocusActive(now)) return Verdict(BlockReason.Focus, null)
        if (label != Label.Bad) return Verdict(null, null)

        val left = labels.badLimitMs - badTimeToday()
        if (left <= 0) return Verdict(BlockReason.Limit, null)
        return Verdict(null, left.coerceIn(5_000L, 60_000L))
    }

    /** Total time in Bad apps today, in ms. */
    fun badTimeToday(resolver: LabelResolver = labels.resolver()): Long =
        reader.foregroundTimeFor(LocalDate.now())
            .filterKeys { resolver.labelOf(it) == Label.Bad }
            .values.sum()

    /** Time in one app today, in ms. */
    fun appTimeToday(pkg: String): Long = reader.foregroundTimeFor(LocalDate.now())[pkg] ?: 0L

    private fun neverBlocked(): Set<String> {
        val pm = app.packageManager
        val result = mutableSetOf(
            app.packageName,
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.server.telecom",
            "com.google.android.dialer",
            "com.android.dialer",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
        )
        // Home screen apps.
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_ALL)
            .mapTo(result) { it.activityInfo.packageName }
        // Keyboards.
        app.getSystemService(InputMethodManager::class.java)?.enabledInputMethodList
            ?.mapTo(result) { it.packageName }
        return result
    }
}
