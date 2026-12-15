package app.focusblocker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.focusblocker.data.LabelRepository
import app.focusblocker.data.UsageRepository
import app.focusblocker.setup.SetupStatus
import kotlinx.coroutines.delay

private enum class Tab(val title: String) { Usage("Usage"), Focus("Focus"), Labels("Good/bad"), Setup("Setup") }

/** Top level: shows setup until Usage access is granted, then the main tabs (the last one is the setup checklist). */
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

    // Setup checklist: read on every return to the app, and every 2 s while the Setup tab is open
    // (NFC can be switched from the quick settings panel without leaving the app).
    val firstSetup = remember { SetupStatus.read(context) }
    val setup by produceState(firstSetup, resumeCount, tab, labelsVersion) {
        value = SetupStatus.read(context)
        while (tab == Tab.Setup.ordinal) {
            delay(2_000)
            value = SetupStatus.read(context)
        }
    }
    val problemCount = setup.problems.size

    Scaffold(
        containerColor = A2.Background,
        bottomBar = {
            NavigationBar(containerColor = A2.Card) {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (t == Tab.Setup && problemCount > 0) Badge(containerColor = A2.Bad) {
                                        Text("$problemCount")
                                    }
                                },
                            ) {
                                Icon(
                                    when (t) {
                                        Tab.Usage -> Icons.Outlined.DateRange
                                        Tab.Focus -> Icons.Outlined.Lock
                                        Tab.Labels -> Icons.Outlined.ThumbUp
                                        Tab.Setup -> Icons.Outlined.Settings
                                    },
                                    contentDescription = null,
                                )
                            }
                        },
                        label = { Text(t.title) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = A2.PrimaryContainer),
                    )
                }
            }
        },
    ) { padding ->
        when (Tab.entries[tab]) {
            Tab.Usage -> Column(Modifier.padding(padding)) {
                if (problemCount > 0) {
                    SetupWarningBanner(problemCount, onOpen = { tab = Tab.Setup.ordinal })
                }
                UsageScreen(
                    usage = usage,
                    labels = labels,
                    refreshKey = resumeCount * 1000 + labelsVersion,
                    onEditLabels = { tab = Tab.Labels.ordinal },
                    modifier = Modifier.weight(1f),
                )
            }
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
            Tab.Setup -> ChecklistScreen(
                status = setup,
                // Tags are paired from the Focus tab, which also handles "not during focus".
                onPairTag = { tab = Tab.Focus.ordinal },
                modifier = Modifier.padding(padding),
            )
        }
    }
}
