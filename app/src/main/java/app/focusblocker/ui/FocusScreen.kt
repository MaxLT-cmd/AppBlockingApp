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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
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
import app.focusblocker.data.PairedTag
import app.focusblocker.data.TagStore
import app.focusblocker.nfc.FocusTag
import app.focusblocker.nfc.PairTagActivity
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
    // Bumped to redraw straight after starting a session.
    var version by remember { mutableIntStateOf(0) }

    val now by produceState(System.currentTimeMillis()) {
        while (true) {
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
        val tagStore = remember { TagStore.get(context) }
        val tags = remember(refreshKey, version) { tagStore.all() }
        val active = focus.isFocusActive(now)
        if (active) {
            ActiveFocus(focus, now, blockedCount)
            EndEarlyCard(tagCount = tags.size, endsAt = focus.focusUntil)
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
            TagsCard(
                tags = tags,
                onAdd = { context.startActivity(Intent(context, PairTagActivity::class.java)) },
                onRemove = { tag ->
                    tagStore.remove(tag.id)
                    version++
                },
            )
        }
        val nfcOn = remember(refreshKey) { FocusTag.nfcOn(context) }
        if (FocusTag.hasNfc(context) && !nfcOn) NfcOffCard()
        if (!blockerOn) BlockerOffCard()
    }
}

@Composable
private fun StartFocus(blockerOn: Boolean, blockedCount: Int?, onEditLabels: () -> Unit, onStart: (Long) -> Unit) {
    val context = LocalContext.current
    var until by remember { mutableLongStateOf(defaultUntil(FocusStore.get(context).lastLengthMs)) }

    Text("Focus", fontSize = 28.sp)
    Text(
        "Block bad and N/A apps until a time you choose. Good apps stay open. " +
            "There's no stop button: only a tap of one of your NFC tags ends it early.",
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = A2.OnSurfaceVariant,
    )

    BlockUntilCard(until = until, onChange = { until = it })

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
        onClick = { onStart(futureOrTomorrow(until)) },
        enabled = blockerOn,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
    ) {
        Text("Start focus", fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

/** The "Block until [time]" card: big clock time, a Change button, and 30 min / 1 h / 2 h chips. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockUntilCard(until: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }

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
                    onChange(System.currentTimeMillis() + minutes * 60_000L)
                }
            }
        }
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
                    onChange(nextOccurrence(LocalTime.of(state.hour, state.minute)))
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
    InfoCard(
        icon = Icons.Filled.Lock,
        iconColor = A2.Primary,
        title = "Strict mode is on",
        text = "Until focus ends, labels and the daily limit can only get stricter: you can mark more apps Bad, but not Good.",
        background = A2.Card,
    )
}

/** During focus: how to end early. Tags can't be added or removed until the session ends. */
@Composable
private fun EndEarlyCard(tagCount: Int, endsAt: Long) {
    InfoCard(
        icon = Icons.Filled.Info,
        iconColor = A2.Primary,
        title = if (tagCount == 0) "No NFC tag paired" else "Tap a tag to end early",
        text = if (tagCount == 0) {
            "This session runs until ${formatClock(endsAt)}. Pair a tag after it ends to be able to stop sessions early."
        } else {
            "Unlock your phone and hold it on one of your ${if (tagCount == 1) "paired tag" else "$tagCount paired tags"}. " +
                "Tags can't be added or removed until focus ends."
        },
        background = A2.Card,
    )
}

/** Outside focus: the list of paired NFC tags, with Add and Remove. */
@Composable
private fun TagsCard(tags: List<PairedTag>, onAdd: () -> Unit, onRemove: (PairedTag) -> Unit) {
    var removing by remember { mutableStateOf<PairedTag?>(null) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(A2.Card)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("NFC tags", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(
            if (tags.isEmpty()) {
                "Pair a sticker to start focus by tapping it, and to be able to end a session early. " +
                    "Without a tag, a session always runs to its end time."
            } else {
                "Tap a tag to start focus. During focus, tapping a tag is the only way to end early."
            },
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = A2.OnSurfaceVariant,
        )
        tags.forEach { tag ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(A2.Background)
                    .padding(start = 16.dp, end = 4.dp)
                    .heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tag.name, fontSize = 16.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { removing = tag }) { Text("Remove", color = A2.Bad) }
            }
        }
        OutlinedButton(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = Color(0xFF00574F), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (tags.isEmpty()) "Pair a tag" else "Pair another tag", color = Color(0xFF00574F))
        }
    }

    removing?.let { tag ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${tag.name}?") },
            text = { Text("Tapping this sticker will no longer start or end focus. You can pair it again later.") },
            confirmButton = {
                TextButton(onClick = {
                    onRemove(tag)
                    removing = null
                }) { Text("Remove", color = A2.Bad) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
            containerColor = A2.Background,
        )
    }
}

/** NFC is switched off, so tag taps do nothing. */
@Composable
private fun NfcOffCard() {
    val context = LocalContext.current
    InfoCard(
        icon = Icons.Filled.Warning,
        iconColor = A2.Bad,
        title = "NFC is switched off",
        text = "Tags only work with NFC on.",
        background = A2.BadContainer,
        action = "Turn on" to {
            context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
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

/** [lengthMs] from now (by default the length of the last session), rounded up to the next 5 minutes. */
fun defaultUntil(lengthMs: Long): Long {
    val fiveMin = 5 * 60_000L
    val t = System.currentTimeMillis() + lengthMs
    return (t + fiveMin - 1) / fiveMin * fiveMin
}

/** A time that has already passed (the screen was left open) means the same time tomorrow. */
fun futureOrTomorrow(until: Long): Long =
    if (until <= System.currentTimeMillis()) until + 24 * 3_600_000L else until

/** The next time the clock shows [time]: today if still ahead, otherwise tomorrow. */
private fun nextOccurrence(time: LocalTime): Long {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now().atTime(time).atZone(zone).toInstant().toEpochMilli()
    return if (today > System.currentTimeMillis()) today
    else LocalDate.now().plusDays(1).atTime(time).atZone(zone).toInstant().toEpochMilli()
}
