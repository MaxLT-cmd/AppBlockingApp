package app.focusblocker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focusblocker.data.DayUsage
import app.focusblocker.data.Label
import app.focusblocker.data.LabelRepository
import app.focusblocker.data.LabelResolver
import app.focusblocker.data.UsageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** One day split into bad, good and N/A time. */
private class DaySplit(val day: DayUsage, resolver: LabelResolver) {
    val byLabel: Map<Label, Long> = day.perApp.entries
        .groupBy({ resolver.labelOf(it.key) }, { it.value })
        .mapValues { it.value.sum() }
    val bad get() = byLabel[Label.Bad] ?: 0L
    val good get() = byLabel[Label.Good] ?: 0L
    val na get() = byLabel[Label.NA] ?: 0L
}

private class UsageState(val days: List<DaySplit>, val resolver: LabelResolver, val limitMs: Long)

@Composable
fun UsageScreen(
    usage: UsageRepository,
    labels: LabelRepository,
    refreshKey: Int,
    onEditLabels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by produceState<UsageState?>(initialValue = null, refreshKey) {
        value = withContext(Dispatchers.IO) {
            val resolver = labels.resolver()
            UsageState(usage.lastDays(7).map { DaySplit(it, resolver) }, resolver, labels.badLimitMs)
        }
    }
    var selected by rememberSaveable { mutableIntStateOf(6) } // last bar = today

    val s = state
    if (s == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val today = LocalDate.now()
    val split = s.days[selected.coerceIn(s.days.indices)]
    val apps = split.day.perApp.entries.sortedByDescending { it.value }
    val topMs = apps.firstOrNull()?.value ?: 1L

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    longDayName(split.day.day, today).substringBefore(","),
                    fontSize = 28.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    split.day.day.format(DateTimeFormatter.ofPattern("EEE d MMM")),
                    style = MaterialTheme.typography.bodyMedium,
                    color = A2.OnSurfaceVariant,
                )
            }
        }
        item {
            SummaryCard(
                days = s.days,
                selected = selected,
                isToday = split.day.day == today,
                limitMs = s.limitMs,
                today = today,
                onSelect = { selected = it },
            )
        }
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                SectionTitle("Most used", Modifier.weight(1f))
                OutlinedButton(
                    onClick = onEditLabels,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00574F)),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(36.dp),
                ) { Text("Edit good / bad") }
            }
            if (apps.isEmpty()) {
                Text(
                    "No app use recorded for this day.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(4.dp),
                )
            }
        }
        items(apps, key = { it.key }) { (pkg, ms) ->
            AppRow(pkg = pkg, ms = ms, label = s.resolver.labelOf(pkg), fraction = ms.toFloat() / topMs)
        }
    }
}

/** The big card: over/under the bad-app limit, Bad and Good tiles, and the week chart. */
@Composable
private fun SummaryCard(
    days: List<DaySplit>,
    selected: Int,
    isToday: Boolean,
    limitMs: Long,
    today: LocalDate,
    onSelect: (Int) -> Unit,
) {
    val split = days[selected]
    val over = split.bad > limitMs
    val bg = if (over) A2.BadContainer else A2.GoodContainer
    val fg = if (over) A2.OnBadContainer else A2.OnGoodContainer
    val accent = if (over) A2.Bad else A2.GoodText

    val message = when {
        over -> "${formatDuration(split.bad - limitMs)} over your bad-app limit"
        isToday -> "${formatDuration(limitMs - split.bad)} left of your bad-app limit"
        else -> "Stayed under your bad-app limit"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(bg)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusIcon(color = accent, alert = over)
            Text(message, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Bad", A2.Bad, formatDuration(split.bad), "limit ${formatDuration(limitMs)}", Modifier.weight(1f))
            Tile("Good", A2.GoodText, formatDuration(split.good), "+${formatDuration(split.na)} N/A", Modifier.weight(1f))
        }
        WeekBars(days, selected, today, onSelect)
    }
}

@Composable
private fun Tile(title: String, color: Color, value: String, note: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(value, fontSize = 30.sp, color = A2.OnSurface)
        Text(note, fontSize = 12.sp, color = A2.Muted)
    }
}

/** Circle with "!" when over the limit, or a tick when under. */
@Composable
private fun StatusIcon(color: Color, alert: Boolean) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val stroke = w * 0.1f
        drawCircle(color, radius = w * 0.4f, style = Stroke(stroke))
        if (alert) {
            drawLine(color, Offset(w / 2, w * 0.3f), Offset(w / 2, w * 0.56f), stroke)
            drawCircle(color, radius = stroke * 0.7f, center = Offset(w / 2, w * 0.7f))
        } else {
            drawLine(color, Offset(w * 0.32f, w * 0.52f), Offset(w * 0.45f, w * 0.65f), stroke)
            drawLine(color, Offset(w * 0.45f, w * 0.65f), Offset(w * 0.7f, w * 0.38f), stroke)
        }
    }
}

/** Seven tappable stacked bars: red bad time on top, green good time below. */
@Composable
private fun WeekBars(days: List<DaySplit>, selected: Int, today: LocalDate, onSelect: (Int) -> Unit) {
    val maxMs = (days.maxOfOrNull { it.bad + it.good } ?: 0L).coerceAtLeast(60_000L)
    Row(
        modifier = Modifier.fillMaxWidth().height(112.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEachIndexed { i, d ->
            val label = shortDayName(d.day.day, today)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onSelect(i) }
                    .semantics {
                        contentDescription =
                            "$label: ${formatDuration(d.bad)} bad, ${formatDuration(d.good)} good"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    // Explicit heights, so red and green are both to the same scale.
                    val badH = (maxHeight - 2.dp) * (d.bad.toFloat() / maxMs)
                    val goodH = (maxHeight - 2.dp) * (d.good.toFloat() / maxMs)
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
                        if (d.bad > 0) {
                            Box(
                                Modifier.fillMaxWidth().height(badH.coerceAtLeast(3.dp))
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                    .background(A2.Bad)
                            )
                        }
                        if (d.bad > 0 && d.good > 0) Spacer(Modifier.height(2.dp))
                        if (d.good > 0) {
                            Box(
                                Modifier.fillMaxWidth().height(goodH.coerceAtLeast(3.dp))
                                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                                    .background(A2.GoodBar)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (label == "Today") label.take(3) else label.take(1),
                    fontSize = 12.sp,
                    color = A2.Muted,
                    fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AppRow(pkg: String, ms: Long, label: Label, fraction: Float) {
    val info = rememberAppInfo(pkg)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    ) {
        AppIcon(info, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildAnnotatedString {
                        append(info.label)
                        withStyle(SpanStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = label.textColor())) {
                            append(" · ${label.display}")
                        }
                    },
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(formatDuration(ms), fontSize = 15.sp, color = A2.OnSurfaceVariant)
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(A2.Track)) {
                Box(
                    Modifier.fillMaxWidth(fraction.coerceIn(0.01f, 1f)).height(4.dp)
                        .clip(RoundedCornerShape(2.dp)).background(label.barColor())
                )
            }
        }
    }
}
