package app.focusblocker.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focusblocker.block.BlockerService
import app.focusblocker.data.FocusStore
import app.focusblocker.data.Label
import app.focusblocker.data.LabelRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Focus tab: start a "block until" session, or watch the one that's running. */
@Composable
fun FocusScreen(
    labels: LabelRepository,
    refreshKey: Int,
    onEditLabels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focus = remember { FocusStore.get(context) }
    // Bumped to redraw after starting a session or tapping the emergency unlock.
    var version by remember { mutableIntStateOf(0) }

    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            focus.applyEmergencyIfDue()
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val blockerOn = remember(refreshKey) { BlockerService.isEnabled(context) }
    // How many installed apps are marked Bad or N/A (so would be blocked).
    val blockedCount by produceState<Int?>(null, refreshKey) {
        value = withContext(Dispatchers.IO) {
            val resolver = labels.resolver()
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            context.packageManager.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.packageName }
                .distinct()
                .count { it != context.packageName && resolver.labelOf(it) != Label.Good }
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        version // read so the screen redraws when it changes
        if (focus.isFocusActive(now)) {
            ActiveFocus(focus, now, blockedCount)
        } else {
            StartFocus(
                blockerOn = blockerOn,
                blockedCount = blockedCount,
                onEditLabels = onEditLabels,
                onStart = { until ->
                    focus.startFocus(until)
                    version++
                },
            )
        }
        if (!blockerOn) BlockerOffCard()
        EmergencyRow(focus, now, onChange = { version++ })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartFocus(blockerOn: Boolean, blockedCount: Int?, onEditLabels: () -> Unit, onStart: (Long) -> Unit) {
    val context = LocalContext.current
    var until by remember { mutableLongStateOf(defaultUntil()) }
    var picking by remember { mutableStateOf(false) }

    Text("Focus", fontSize = 28.sp)
    Text(
        "Block bad and N/A apps until a time you choose. Good apps stay open. " +
            "Only an emergency unlock (a 15-minute wait) ends it early.",
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = A2.OnSurfaceVariant,
    )

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(A2.Card)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Block until", fontSize = 14.sp, color = A2.OnSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatClock(until),
                fontSize = 48.sp,
                modifier = Modifier.weight(1f).clickable { picking = true },
            )
            OutlinedButton(onClick = { picking = true }) { Text("Change", color = Color(0xFF00574F)) }
        }
        Text(
            "That's ${formatDuration(until - System.currentTimeMillis())} from now",
            fontSize = 14.sp,
            color = A2.OnSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30, 60, 120).forEach { minutes ->
                QuickChip(if (minutes < 60) "${minutes} min" else "${minutes / 60} h") {
                    until = System.currentTimeMillis() + minutes * 60_000L
                }
            }
        }
    }

    if (blockedCount == 0) {
        InfoCard(
            icon = Icons.Filled.Warning,
            iconColor = A2.Bad,
            title = "Nothing to block yet",
            text = "Every app is Good. Mark distracting apps as Bad or N/A first.",
            background = A2.BadContainer,
            action = "Edit good / bad" to onEditLabels,
        )
    }

    Button(
        onClick = {
            // A time that has already passed means tomorrow.
            val t = if (until <= System.currentTimeMillis()) until + 24 * 3_600_000L else until
            onStart(t)
        },
        enabled = blockerOn,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
    ) {
        Text("Start focus", fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }

    if (picking) {
        val local = java.time.Instant.ofEpochMilli(until).atZone(ZoneId.systemDefault()).toLocalTime()
        val state = rememberTimePickerState(local.hour, local.minute, DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Block until") },
            text = {
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = A2.Card,
                        selectorColor = A2.Primary,
                        timeSelectorSelectedContainerColor = A2.PrimaryContainer,
                        periodSelectorSelectedContainerColor = A2.PrimaryContainer,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    until = nextOccurrence(LocalTime.of(state.hour, state.minute))
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
            containerColor = A2.Background,
        )
    }
}

@Composable
private fun ActiveFocus(focus: FocusStore, now: Long, blockedCount: Int?) {
    val start = focus.focusStart
    val end = focus.focusUntil
    val left = end - now
    val progress = if (end > start) ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f) else 1f

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(A2.PrimaryContainer)
                .heightIn(min = 32.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(A2.Primary))
            Text("Focus on", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = A2.OnPrimaryContainer)
        }
        Text("Started ${formatClock(start)}", fontSize = 14.sp, color = A2.OnSurfaceVariant)
    }

    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 16.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(A2.GoodContainer, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(
                    A2.GoodRow, -90f, 360f * progress, false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (left < 3_600_000L) formatCountdown(left) else formatDuration(left), fontSize = 52.sp)
                Text("left", fontSize = 14.sp, color = A2.OnSurfaceVariant)
            }
        }
        Text(
            "${formatDuration(now - start)} focused so far · ends ${formatClock(end)}",
            fontSize = 14.sp,
            color = A2.OnSurfaceVariant,
        )
    }

    val attempts = focus.sessionAttempts()
    InfoCard(
        icon = Icons.Filled.Lock,
        iconColor = A2.Bad,
        title = when (blockedCount) {
            null -> "Bad and N/A apps blocked"
            1 -> "1 app blocked"
            else -> "$blockedCount bad and N/A apps blocked"
        },
        text = if (attempts == 0) "No attempts stopped yet" else "$attempts attempt${if (attempts == 1) "" else "s"} stopped so far",
        background = A2.Card,
    )
    InfoCard(
        icon = Icons.Filled.Check,
        iconColor = A2.GoodText,
        title = "Good apps still open",
        text = "Anything you marked Good works as normal.",
        background = A2.GoodContainer,
    )
}

/** Explains how to switch the blocker on in Accessibility settings. */
@Composable
private fun BlockerOffCard() {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(A2.BadContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Blocking is switched off", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = A2.OnBadContainer)
        Text(
            "Focus Blocker uses Android's Accessibility setting to see which app is open. It only checks the app's " +
                "name, never what's on screen. Open the settings, tap Focus Blocker, and switch it on.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = A2.OnBadContainer,
        )
        Button(
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = A2.Bad),
        ) { Text("Open Accessibility settings") }
        Text(
            "Greyed out? Open App info, tap the ⋮ menu at the top right, choose \"Allow restricted settings\", then try again.",
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = A2.OnBadContainer,
        )
        TextButton(onClick = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }) { Text("Open App info", color = A2.Bad) }
    }
}

/** Emergency unlock: shown during focus, or while an unlock is counting down. */
@Composable
private fun EmergencyRow(focus: FocusStore, now: Long, onChange: () -> Unit) {
    val readyAt = focus.emergencyReadyAt
    if (readyAt == 0L && !focus.isFocusActive(now)) return
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (readyAt == 0L) {
            TextButton(onClick = { focus.requestEmergency(); onChange() }, modifier = Modifier.heightIn(min = 44.dp)) {
                Text("Need out? Emergency unlock (wait 15 min)", color = Color(0xFF00574F), fontWeight = FontWeight.Medium)
            }
        } else {
            Text(
                "Emergency unlock in ${formatCountdown(readyAt - now)}",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                "Then focus ends and the bad-app limit is off for the rest of today.",
                fontSize = 13.sp,
                color = A2.OnSurfaceVariant,
            )
            TextButton(onClick = { focus.cancelEmergency(); onChange() }, modifier = Modifier.heightIn(min = 44.dp)) {
                Text("Cancel unlock", color = Color(0xFF00574F), fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun InfoCard(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    text: String,
    background: Color,
    action: Pair<String, () -> Unit>? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(background)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(text, fontSize = 14.sp, color = A2.OnSurfaceVariant)
        }
        if (action != null) {
            TextButton(onClick = action.second) { Text(action.first, color = Color(0xFF00574F)) }
        }
    }
}

@Composable
private fun QuickChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
}

/** One hour from now, rounded up to the next 5 minutes. */
private fun defaultUntil(): Long {
    val fiveMin = 5 * 60_000L
    val t = System.currentTimeMillis() + 3_600_000L
    return (t + fiveMin - 1) / fiveMin * fiveMin
}

/** The next time the clock shows [time]: today if still ahead, otherwise tomorrow. */
private fun nextOccurrence(time: LocalTime): Long {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now().atTime(time).atZone(zone).toInstant().toEpochMilli()
    return if (today > System.currentTimeMillis()) today
    else LocalDate.now().plusDays(1).atTime(time).atZone(zone).toInstant().toEpochMilli()
}
