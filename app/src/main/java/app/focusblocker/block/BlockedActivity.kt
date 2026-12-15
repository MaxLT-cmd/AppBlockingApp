package app.focusblocker.block

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focusblocker.data.FocusStore
import app.focusblocker.data.LabelRepository
import app.focusblocker.data.TagStore
import app.focusblocker.ui.A2
import app.focusblocker.ui.FocusBlockerTheme
import app.focusblocker.ui.formatClock
import app.focusblocker.ui.formatDuration
import app.focusblocker.ui.rememberAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The full-screen "this app is blocked" page, in look A2. */
class BlockedActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_REASON = "reason"
        private const val EXTRA_SITE = "site"

        /** [site] is set when a website (open in the browser [pkg]) is blocked, not the app. */
        fun intent(context: Context, pkg: String, reason: BlockReason, site: String? = null): Intent =
            Intent(context, BlockedActivity::class.java)
                .putExtra(EXTRA_PKG, pkg)
                .putExtra(EXTRA_REASON, reason.name)
                .putExtra(EXTRA_SITE, site)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }

    private class Blocked(val pkg: String, val reason: BlockReason, val site: String?)

    private var blocked by mutableStateOf<Blocked?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readIntent(intent)
        // Back goes to the home screen, never back into the blocked app.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        setContent {
            FocusBlockerTheme {
                val b = blocked
                if (b != null) BlockedScreen(b.pkg, b.reason, b.site, onHome = ::goHome, onOpen = ::openApp)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent) {
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: return finish()
        val reason = runCatching { BlockReason.valueOf(intent.getStringExtra(EXTRA_REASON)!!) }
            .getOrDefault(BlockReason.Focus)
        blocked = Blocked(pkg, reason, intent.getStringExtra(EXTRA_SITE))
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    private fun openApp(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
        finish()
    }
}

private class BlockedInfo(
    val appToday: Long,
    val badToday: Long,
    val limitMs: Long,
    val attemptsToday: Int,
)

@Composable
private fun BlockedScreen(
    pkg: String,
    reason: BlockReason,
    site: String?,
    onHome: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val focus = FocusStore.get(context)
    val app = rememberAppInfo(pkg)

    val info by produceState<BlockedInfo?>(null, pkg, reason) {
        value = withContext(Dispatchers.IO) {
            val policy = BlockPolicy(context)
            BlockedInfo(
                appToday = policy.appTimeToday(pkg),
                badToday = policy.badTimeToday(),
                limitMs = LabelRepository(context).badLimitMs,
                attemptsToday = focus.attemptsToday(),
            )
        }
    }
    // Ticks so the screen notices when a focus session ends while it is showing.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val stillBlocked = reason == BlockReason.Limit || focus.isFocusActive(now)

    Box(
        Modifier.fillMaxSize().background(if (stillBlocked) A2.BadContainer else A2.GoodContainer).safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(A2.Background)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(if (stillBlocked) A2.Bad else A2.GoodText),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
            }

            val name = site ?: app.label
            val title = when {
                !stillBlocked -> "$name is unlocked"
                reason == BlockReason.Focus -> "$name is blocked"
                site != null -> "$site is a bad site"
                else -> "${app.label} is a bad app"
            }
            Text(title, fontSize = 24.sp, textAlign = TextAlign.Center, color = A2.OnSurface)

            val i = info
            val body = when {
                !stillBlocked -> "Your focus session has ended."
                reason == BlockReason.Focus ->
                    "Focus runs until ${formatClock(focus.focusUntil)}. " +
                        (if (site != null) "Bad and N/A sites" else "Bad and N/A apps") + " are blocked until then." +
                        if (TagStore.get(context).all().isNotEmpty()) " Tap one of your NFC tags to end early." else ""
                i == null -> "You've reached today's limit for bad apps."
                else -> "You've had ${formatDuration(i.badToday)} of bad apps today, over your " +
                    "${formatDuration(i.limitMs)} limit. It resets at midnight."
            }
            Text(body, fontSize = 16.sp, lineHeight = 24.sp, color = A2.OnSurfaceVariant, textAlign = TextAlign.Center)

            if (i != null && stillBlocked) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Time is only known per app, so a blocked site shows no time of its own.
                    if (site == null) Chip("${formatDuration(i.appToday)} today", A2.Bad)
                    if (i.attemptsToday > 0) Chip("${ordinal(i.attemptsToday)} try today", A2.Outline, A2.OnSurface)
                }
            }

            if (stillBlocked) {
                Button(
                    onClick = onHome,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
                ) { Text("Go to home screen", fontSize = 16.sp, fontWeight = FontWeight.Medium) }
            } else {
                Button(
                    onClick = { onOpen(pkg) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
                ) { Text("Open ${app.label}", fontSize = 16.sp, fontWeight = FontWeight.Medium) }
                LinkButton("Go to home screen", onHome)
            }
        }
    }
}

@Composable
private fun Chip(text: String, border: Color, textColor: Color = border) {
    Box(
        Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 14.sp, color = textColor) }
}

@Composable
private fun LinkButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 44.dp)) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF00574F))
    }
}

private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
        1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th"
    }
    return "$n$suffix"
}
