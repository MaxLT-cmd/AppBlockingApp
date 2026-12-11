package app.focusblocker.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reads screen time from Android's own usage history (UsageStatsManager).
 * Everything happens on the phone; nothing is sent anywhere.
 */
class UsageReader(private val context: Context) {

    private val usm = context.getSystemService(UsageStatsManager::class.java)

    /** True when the user has granted "Usage access" to this app. */
    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Foreground time per app for one calendar day, in milliseconds.
     * Home screen (launcher) time is left out, since it isn't "using an app".
     */
    fun foregroundTimeFor(day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Map<String, Long> {
        val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = minOf(dayEnd, System.currentTimeMillis())
        if (end <= dayStart) return emptyMap()

        val totals = HashMap<String, Long>()
        val openSince = HashMap<String, Long>() // app -> time it came to the front
        val seen = HashSet<String>()

        fun close(pkg: String, at: Long) {
            val start = openSince.remove(pkg) ?: return
            if (at > start) totals[pkg] = (totals[pkg] ?: 0L) + (at - start)
        }

        val events = usm.queryEvents(dayStart, end)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val t = event.timeStamp
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    seen += pkg
                    if (pkg !in openSince) openSince[pkg] = t
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (pkg !in seen) {
                        // App was already open when the day started (e.g. at midnight).
                        seen += pkg
                        openSince[pkg] = dayStart
                    }
                    close(pkg, t)
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    openSince.keys.toList().forEach { close(it, t) }
                }
            }
        }
        // Anything still open is counted up to now (or the end of the day).
        openSince.keys.toList().forEach { close(it, end) }

        val excluded = launcherPackages()
        return totals.filterKeys { it !in excluded && it != "android" }
            .filterValues { it >= 1_000L }
    }

    private fun launcherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager
            .queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
            .toSet()
    }
}
