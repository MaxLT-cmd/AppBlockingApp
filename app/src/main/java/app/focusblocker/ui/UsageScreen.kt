package app.focusblocker.ui

import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.focusblocker.data.DayUsage
import app.focusblocker.data.UsageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun UsageScreen(repo: UsageRepository, refreshKey: Int) {
    val days by produceState<List<DayUsage>?>(initialValue = null, refreshKey) {
        value = withContext(Dispatchers.IO) { repo.lastDays(7) }
    }
    var selected by remember { mutableIntStateOf(6) } // last bar = today

    Scaffold { padding ->
        val list = days
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        val today = LocalDate.now()
        val day = list[selected.coerceIn(list.indices)]
        val apps = day.perApp.entries.sortedByDescending { it.value }
        val topMs = apps.firstOrNull()?.value ?: 1L

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(longDayName(day.day, today), style = MaterialTheme.typography.titleMedium)
                Text(formatDuration(day.totalMs), style = MaterialTheme.typography.displayMedium)
                Text("screen time", style = MaterialTheme.typography.bodyMedium)
            }
            item {
                WeekChart(
                    days = list,
                    today = today,
                    selected = selected,
                    onSelect = { selected = it },
                )
            }
            item {
                Text("Apps", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                if (apps.isEmpty()) {
                    Text("No app use recorded for this day.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(apps, key = { it.key }) { (pkg, ms) ->
                AppRow(pkg = pkg, ms = ms, fraction = ms.toFloat() / topMs)
            }
        }
    }
}

/** Seven tappable bars, one per day. */
@Composable
private fun WeekChart(days: List<DayUsage>, today: LocalDate, selected: Int, onSelect: (Int) -> Unit) {
    val maxMs = (days.maxOfOrNull { it.totalMs } ?: 0L).coerceAtLeast(60_000L)
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().height(180.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEachIndexed { i, d ->
            val label = shortDayName(d.day, today)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onSelect(i) }
                    .semantics { contentDescription = "$label, ${formatDuration(d.totalMs)}" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    val fraction = (d.totalMs.toFloat() / maxMs).coerceIn(0.02f, 1f)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(fraction)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(if (i == selected) colors.primary else colors.primaryContainer)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == selected) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AppRow(pkg: String, ms: Long, fraction: Float) {
    val info = rememberAppInfo(pkg)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        val icon = info.icon
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(36.dp))
        } else {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(
                    info.label,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(formatDuration(ms), style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                drawStopIndicator = {},
            )
        }
    }
}

private class AppInfo(val label: String, val icon: ImageBitmap?)

@Composable
private fun rememberAppInfo(pkg: String): AppInfo {
    val pm = LocalContext.current.packageManager
    return remember(pkg) {
        try {
            val ai = pm.getApplicationInfo(pkg, 0)
            AppInfo(
                label = pm.getApplicationLabel(ai).toString(),
                icon = pm.getApplicationIcon(ai).toBitmap(96, 96).asImageBitmap(),
            )
        } catch (e: PackageManager.NameNotFoundException) {
            AppInfo(label = pkg, icon = null) // app was uninstalled
        }
    }
}
