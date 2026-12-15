package app.focusblocker.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focusblocker.block.reels.InstagramIds
import app.focusblocker.block.reels.instagramVersion
import app.focusblocker.data.ReelsMode
import app.focusblocker.data.ReelsSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Focus tab card: when to block Instagram Reels (Always / During focus / Off), and a
 * "Not working?" section that captures Instagram's screen layout to fix detection.
 */
@Composable
fun ReelsCard(focusActive: Boolean, now: Long, refreshKey: Int) {
    val context = LocalContext.current
    val settings = remember { ReelsSettings.get(context) }
    var version by remember { mutableIntStateOf(0) }
    var showHelp by remember { mutableStateOf(false) }
    val installed = remember(refreshKey) { instagramVersion(context) != "not installed" }

    version // read so the card redraws after a change
    val mode = settings.mode

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(A2.Card)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Instagram Reels", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(
            when (mode) {
                ReelsMode.Always -> "Reels are always blocked. The rest of Instagram works as normal."
                ReelsMode.DuringFocus -> "Reels are blocked during focus. The rest of Instagram works as normal."
                ReelsMode.Off -> "Reels aren't blocked."
            } + " This covers the Reels tab and reels opened full screen from your feed, Explore, profiles or DMs.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = A2.OnSurfaceVariant,
        )

        // During focus you can make it stricter but not switch it off.
        val offLocked = focusActive && mode != ReelsMode.Off
        ModePicker(selected = mode, offLocked = offLocked) {
            settings.mode = it
            version++
        }
        if (offLocked) {
            Text("Can't be switched off until focus ends.", fontSize = 13.sp, color = A2.OnSurfaceVariant)
        }

        val last = settings.lastBlockedAt
        if (last > 0 && Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate() == LocalDate.now()) {
            Text("Last blocked at ${formatClock(last)}", fontSize = 13.sp, color = A2.Bad)
        }
        if (!installed) {
            Text("Instagram isn't installed on this phone.", fontSize = 13.sp, color = A2.OnSurfaceVariant)
        }

        TextButton(onClick = { showHelp = !showHelp }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text(if (showHelp) "Hide" else "Reels not blocked?", color = Color(0xFF00574F), fontSize = 14.sp)
        }
        if (showHelp) {
            Text(
                "Instagram updates can rename the parts of the screen this checks. To help fix it: tap Capture, " +
                    "go to the Reels screen that isn't blocked and stay on it for 3 seconds, then come back and " +
                    "tap Copy report. Paste it in your message. It lists only the names of Instagram's screen " +
                    "parts, never text, names or messages.",
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = A2.OnSurfaceVariant,
            )
            val capturing = settings.capturing(now)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        settings.captureUntil = System.currentTimeMillis() + ReelsSettings.CAPTURE_WINDOW_MS
                        version++
                        context.packageManager.getLaunchIntentForPackage(InstagramIds.PACKAGE)
                            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            ?.let { context.startActivity(it) }
                    },
                    enabled = installed,
                ) { Text(if (capturing) "Capturing…" else "Capture", color = Color(0xFF00574F)) }
                if (settings.captureReport != null) {
                    OutlinedButton(onClick = {
                        val clip = ClipData.newPlainText("Instagram screen capture", settings.captureReport)
                        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                        Toast.makeText(context, "Report copied", Toast.LENGTH_SHORT).show()
                    }) { Text("Copy report", color = Color(0xFF00574F)) }
                }
            }
        }
    }
}

/** Always | During focus | Off, styled like the Good / N/A / Bad picker. */
@Composable
private fun ModePicker(selected: ReelsMode, offLocked: Boolean, onPick: (ReelsMode) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, A2.Outline, RoundedCornerShape(18.dp))
    ) {
        ReelsMode.entries.forEach { m ->
            val on = m == selected
            val enabled = !(offLocked && m == ReelsMode.Off)
            val (bg, fg) = when {
                on && m == ReelsMode.Off -> A2.NASelected to A2.OnSurface
                on -> A2.Primary to Color.White
                !enabled -> Color.White to A2.Outline.copy(alpha = 0.5f)
                else -> Color.White to A2.OnSurfaceVariant
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .background(bg)
                    .semantics { this.selected = on }
                    .clickable(enabled = enabled, role = Role.RadioButton) { onPick(m) },
                contentAlignment = Alignment.Center,
            ) {
                Text(m.display, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }
        }
    }
}
