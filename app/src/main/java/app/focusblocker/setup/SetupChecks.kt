package app.focusblocker.setup

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import app.focusblocker.block.BlockerService
import app.focusblocker.data.TagStore
import app.focusblocker.data.UsageReader
import app.focusblocker.nfc.FocusTag

/** One line of the setup checklist. */
enum class Check {
    /** Screen time can't be read without it. */
    UsageAccess,

    /** Nothing gets blocked without it. */
    Accessibility,

    /** Stops Android from pausing the app in the background (history saving, the blocker). */
    Battery,

    /** Tag taps do nothing with NFC off. */
    Nfc,

    /** A tag is the only way to end focus early, so it's worth pairing one before the first session. */
    Tag,
}

/** Result of every check, read fresh from Android each time. */
class SetupStatus(private val ok: Map<Check, Boolean>, val hasNfc: Boolean) {
    fun isOk(check: Check): Boolean = ok[check] ?: true

    /** The checks shown on this phone (no NFC lines on a phone without NFC). */
    val shown: List<Check> = Check.entries.filter { hasNfc || (it != Check.Nfc && it != Check.Tag) }

    val problems: List<Check> get() = shown.filter { !isOk(it) }

    companion object {
        fun read(context: Context): SetupStatus {
            val hasNfc = FocusTag.hasNfc(context)
            val power = context.getSystemService(PowerManager::class.java)
            return SetupStatus(
                ok = mapOf(
                    Check.UsageAccess to UsageReader(context).hasUsageAccess(),
                    Check.Accessibility to BlockerService.isEnabled(context),
                    Check.Battery to (power?.isIgnoringBatteryOptimizations(context.packageName) ?: true),
                    Check.Nfc to (!hasNfc || FocusTag.nfcOn(context)),
                    Check.Tag to (!hasNfc || TagStore.get(context).all().isNotEmpty()),
                ),
                hasNfc = hasNfc,
            )
        }
    }
}

/** Opens the Android setting that fixes each check. */
object SetupFixes {
    fun openUsageAccess(context: Context) = open(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

    fun openAccessibility(context: Context) = open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openAppInfo(context: Context) =
        open(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))

    fun openNfc(context: Context) = open(context, Intent(Settings.ACTION_NFC_SETTINGS))

    /**
     * Shows Android's "Let app always run in background?" dialog, which sets battery use to
     * Unrestricted. Falls back to the full battery optimisation list if that dialog isn't available.
     */
    @SuppressLint("BatteryLife") // sideloaded personal app; Play Store policy doesn't apply
    fun openBattery(context: Context) {
        val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        if (!open(context, ask)) open(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    private fun open(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}
