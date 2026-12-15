package app.focusblocker.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focusblocker.block.BlockPolicy
import app.focusblocker.data.Category
import app.focusblocker.data.FocusStore
import app.focusblocker.data.StrictLock
import app.focusblocker.data.allowsLabel
import app.focusblocker.data.allowsLimit
import app.focusblocker.data.Label
import app.focusblocker.data.LabelRepository
import app.focusblocker.data.SiteStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val limitChoices = listOf(15, 30, 45, 60, 90, 120, 180).map { it * 60_000L }

private class AppEntry(val pkg: String, val name: String, val category: Category?)

/** "Good or bad?": label categories and apps, and set the daily limit for bad apps. */
@Composable
fun LabelsScreen(labels: LabelRepository, onChanged: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val apps by produceState<List<AppEntry>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != context.packageName }
                .map { AppEntry(it.packageName, pm.getApplicationLabel(it).toString(), Category.of(it.category)) }
                .sortedBy { it.name.lowercase() }
        }
    }
    var categoryLabels by remember { mutableStateOf(labels.categoryLabels()) }
    var appLabels by remember { mutableStateOf(labels.appLabels()) }
    var limitMs by remember { mutableLongStateOf(labels.badLimitMs) }
    var pickingLimit by remember { mutableStateOf(false) }
    val siteStore = remember { SiteStore(context) }
    var siteLabels by remember { mutableStateOf(siteStore.all()) }
    var addingSite by remember { mutableStateOf(false) }

    // Strict mode: during focus, or once today's limit is used up, changes can only make
    // blocking stricter. Checked again every 15 s and after every change.
    val focus = remember { FocusStore.get(context) }
    val policy = remember { BlockPolicy(context) }
    var changes by remember { mutableIntStateOf(0) }
    val lock by produceState(if (focus.isFocusActive()) StrictLock.Focus else StrictLock.None, changes) {
        while (true) {
            value = withContext(Dispatchers.IO) {
                StrictLock.of(focus.isFocusActive(), policy.badTimeToday(), labels.badLimitMs)
            }
            delay(15_000)
        }
    }
    // Focus is cheap to check, so check it at the moment of the tap too.
    fun currentLock(): StrictLock = if (focus.isFocusActive()) StrictLock.Focus else lock
    val lockedMessage = {
        val why = if (currentLock() == StrictLock.Focus) "until focus ends" else "until midnight"
        Toast.makeText(context, "Strict mode: you can only make things stricter $why", Toast.LENGTH_SHORT).show()
    }
    val changed = {
        changes++
        onChanged()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Text("Good or bad?", fontSize = 24.sp) }
        item {
            Text(
                "Every app starts as Good. Mark the ones that waste your time as Bad: they count against your daily limit and show in red. Bad and N/A apps are blocked during focus sessions.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = A2.OnSurfaceVariant,
            )
        }
        if (lock.locked) {
            item { StrictCard(lock, focus.focusUntil) }
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(A2.Card)
                    .clickable { pickingLimit = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Daily limit for bad apps", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("Over it, everything turns red", fontSize = 13.sp, color = A2.OnSurfaceVariant)
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .heightIn(min = 36.dp)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(formatDuration(limitMs), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        item { SectionTitle("Categories", Modifier.padding(top = 4.dp)) }
        items(Category.entries, key = { "cat-${it.id}" }) { cat ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Text(cat.display, fontSize = 15.sp, modifier = Modifier.weight(1f))
                val current = categoryLabels[cat] ?: Label.Good
                LabelPicker(
                    selected = current,
                    onPick = { l ->
                        if (!currentLock().allowsLabel(current, l)) {
                            lockedMessage()
                        } else {
                            labels.setCategoryLabel(cat, l)
                            categoryLabels = labels.categoryLabels()
                            changed()
                        }
                    },
                    allowed = { lock.allowsLabel(current, it) },
                    onLocked = lockedMessage,
                )
            }
        }
        siteItems(
            sites = siteLabels,
            allowed = { from, to -> lock.allowsLabel(from, to) },
            onPick = { site, from, to ->
                if (!currentLock().allowsLabel(from, to)) {
                    lockedMessage()
                } else {
                    siteStore.set(site, to)
                    siteLabels = siteStore.all()
                    changed()
                }
            },
            // Removing a site makes it Good again, so strict mode treats it the same way.
            onRemove = { site, label ->
                if (!currentLock().allowsLabel(label, Label.Good)) {
                    lockedMessage()
                } else {
                    siteStore.remove(site)
                    siteLabels = siteStore.all()
                    changed()
                }
            },
            onAdd = { addingSite = true },
            onLocked = lockedMessage,
        )
        item { SectionTitle("Apps (overrides the category)", Modifier.padding(top = 4.dp)) }
        val list = apps
        if (list == null) {
            item { CircularProgressIndicator(Modifier.padding(16.dp)) }
        } else {
            items(list, key = { it.pkg }) { app ->
                val own = appLabels[app.pkg]
                val fromCategory = app.category?.let { categoryLabels[it] } ?: Label.Good
                val effective = own ?: fromCategory
                AppLabelRow(
                    app = app,
                    own = own,
                    effective = effective,
                    onPick = { l ->
                        if (!currentLock().allowsLabel(effective, l)) {
                            lockedMessage()
                        } else {
                            // Picking what the category already says just follows the category.
                            labels.setAppLabel(app.pkg, if (own == null && l == fromCategory) null else l)
                            appLabels = labels.appLabels()
                            changed()
                        }
                    },
                    // Going back to the category's label is only allowed if it is at least as strict.
                    canReset = own != null && lock.allowsLabel(own, fromCategory),
                    onReset = {
                        if (own != null && !currentLock().allowsLabel(own, fromCategory)) {
                            lockedMessage()
                        } else {
                            labels.setAppLabel(app.pkg, null)
                            appLabels = labels.appLabels()
                            changed()
                        }
                    },
                    allowed = { lock.allowsLabel(effective, it) },
                    onLocked = lockedMessage,
                )
            }
        }
    }

    if (addingSite) {
        AddSiteDialog(
            existing = siteLabels.keys,
            // Adding is always allowed: an unlisted site is Good, so any label is as strict or stricter.
            onAdd = { site, label ->
                siteStore.set(site, label)
                siteLabels = siteStore.all()
                changed()
                addingSite = false
            },
            onDismiss = { addingSite = false },
        )
    }

    if (pickingLimit) {
        AlertDialog(
            onDismissRequest = { pickingLimit = false },
            title = { Text("Daily limit for bad apps") },
            text = {
                Column {
                    if (lock.locked) {
                        Text(
                            "Strict mode is on, so the limit can only go down for now.",
                            fontSize = 14.sp,
                            color = A2.OnSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    limitChoices.forEach { ms ->
                        val ok = lock.allowsLimit(limitMs, ms)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(selected = ms == limitMs, enabled = ok, role = Role.RadioButton) {
                                    if (!currentLock().allowsLimit(limitMs, ms)) {
                                        lockedMessage()
                                    } else {
                                        labels.badLimitMs = ms
                                        limitMs = ms
                                        changed()
                                    }
                                    pickingLimit = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = ms == limitMs, onClick = null, enabled = ok)
                            Spacer(Modifier.width(12.dp))
                            Text(formatDuration(ms), color = if (ok) A2.OnSurface else A2.Outline)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingLimit = false }) { Text("Close") } },
            containerColor = A2.Background,
        )
    }
}

@Composable
private fun AppLabelRow(
    app: AppEntry,
    own: Label?,
    effective: Label,
    onPick: (Label) -> Unit,
    canReset: Boolean,
    onReset: () -> Unit,
    allowed: (Label) -> Boolean,
    onLocked: () -> Unit,
) {
    val info = rememberAppInfo(app.pkg)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        AppIcon(info, 32.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (own != null && !canReset) {
                Text("Own choice", fontSize = 12.sp, color = A2.OnSurfaceVariant)
            } else if (own != null) {
                Text(
                    "Own choice · Reset",
                    fontSize = 12.sp,
                    color = A2.Primary,
                    modifier = Modifier.clickable(onClick = onReset),
                )
            } else if (app.category != null) {
                Text("Follows ${app.category.display}", fontSize = 12.sp, color = A2.OnSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        // Choices that only follow the category are shown a little faded.
        LabelPicker(selected = effective, onPick = onPick, dimmed = own == null, allowed = allowed, onLocked = onLocked)
    }
}

/** Explains strict mode at the top of the Good/bad tab while it is on. */
@Composable
private fun StrictCard(lock: StrictLock, focusUntil: Long) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(A2.BadContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            if (lock == StrictLock.Focus) "Strict mode until ${formatClock(focusUntil)}" else "Strict mode until midnight",
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = A2.OnBadContainer,
        )
        Text(
            (if (lock == StrictLock.Focus) "A focus session is running" else "You've used today's limit for bad apps") +
                ", so you can only make things stricter: mark apps or sites Bad or N/A, add sites, or lower the limit. " +
                "Marking them Good, removing sites or raising the limit waits until then.",
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = A2.OnBadContainer,
        )
    }
}
