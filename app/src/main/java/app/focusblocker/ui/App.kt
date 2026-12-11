package app.focusblocker.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.focusblocker.data.UsageRepository

/** Top level: shows setup until Usage access is granted, then the usage screen. */
@Composable
fun App() {
    val context = LocalContext.current
    val repo = remember { UsageRepository(context) }

    // Bumped every time the app comes back to the screen, so data and permissions refresh.
    var resumeCount by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeCount++
        onPauseOrDispose { }
    }

    val hasAccess = remember(resumeCount) { repo.reader.hasUsageAccess() }
    if (hasAccess) {
        UsageScreen(repo = repo, refreshKey = resumeCount)
    } else {
        SetupScreen()
    }
}
