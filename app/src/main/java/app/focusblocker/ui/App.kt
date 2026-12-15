package app.focusblocker.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.focusblocker.data.LabelRepository
import app.focusblocker.data.UsageRepository

private enum class Tab(val title: String) { Usage("Usage"), Focus("Focus"), Labels("Good/bad") }

/** Top level: shows setup until Usage access is granted, then the main tabs. */
@Composable
fun App() {
    val context = LocalContext.current
    val usage = remember { UsageRepository(context) }
    val labels = remember { LabelRepository(context) }

    // Bumped every time the app comes back to the screen, so data and permissions refresh.
    var resumeCount by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeCount++
        onPauseOrDispose { }
    }
    // Bumped when labels or the limit change, so the usage screen recolours.
    var labelsVersion by remember { mutableIntStateOf(0) }

    val hasAccess = remember(resumeCount) { usage.reader.hasUsageAccess() }
    if (!hasAccess) {
        SetupScreen()
        return
    }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        containerColor = A2.Background,
        bottomBar = {
            NavigationBar(containerColor = A2.Card) {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.Usage -> Icons.Outlined.DateRange
                                    Tab.Focus -> Icons.Outlined.Lock
                                    Tab.Labels -> Icons.Outlined.ThumbUp
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(t.title) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = A2.PrimaryContainer),
                    )
                }
            }
        },
    ) { padding ->
        when (Tab.entries[tab]) {
            Tab.Usage -> UsageScreen(
                usage = usage,
                labels = labels,
                refreshKey = resumeCount * 1000 + labelsVersion,
                onEditLabels = { tab = Tab.Labels.ordinal },
                modifier = Modifier.padding(padding),
            )
            Tab.Focus -> FocusScreen(
                labels = labels,
                refreshKey = resumeCount * 1000 + labelsVersion,
                onEditLabels = { tab = Tab.Labels.ordinal },
                modifier = Modifier.padding(padding),
            )
            Tab.Labels -> LabelsScreen(
                labels = labels,
                onChanged = { labelsVersion++ },
                modifier = Modifier.padding(padding),
            )
        }
    }
}
