package app.focusblocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focusblocker.setup.Check
import app.focusblocker.setup.SetupFixes
import app.focusblocker.setup.SetupStatus

/** Setup tab: is everything the blocker relies on switched on? Each line has a button to fix it. */
@Composable
fun ChecklistScreen(
    status: SetupStatus,
    onPairTag: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val problems = status.problems
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Setup", fontSize = 28.sp)
        Text(
            if (problems.isEmpty()) "Everything is on. Blocking will work as expected."
            else "${problems.size} of ${status.shown.size} need fixing. Until then, blocking may silently fail.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = if (problems.isEmpty()) A2.GoodText else A2.Bad,
            fontWeight = FontWeight.Medium,
        )
        status.shown.forEach { check ->
            CheckRow(check, ok = status.isOk(check), onPairTag = onPairTag)
        }
        Text(
            "This list updates by itself when you come back from Settings.",
            fontSize = 13.sp,
            color = A2.OnSurfaceVariant,
        )
    }
}

private class CheckText(val title: String, val okText: String, val offText: String, val button: String)

private fun Check.text(): CheckText = when (this) {
    Check.UsageAccess -> CheckText(
        title = "Usage access",
        okText = "On. Screen time and your daily limit can be read.",
        offText = "Off. The app can't see screen time, so the daily limit can't work. " +
            "Find Focus Blocker in the list and switch on \"Permit usage access\".",
        button = "Open Usage access",
    )
    Check.Accessibility -> CheckText(
        title = "Accessibility (the blocker)",
        okText = "On. Blocked apps get covered as soon as they open.",
        offText = "Off. Nothing gets blocked. Tap Focus Blocker in the list and switch it on. " +
            "It only checks which app is open, never what's on screen.",
        button = "Open Accessibility",
    )
    Check.Battery -> CheckText(
        title = "Battery: unrestricted",
        okText = "On. Android won't pause the app in the background.",
        offText = "Android may pause the app to save battery, which can stop history saving and " +
            "delay blocking. Tap the button and choose Allow.",
        button = "Allow background use",
    )
    Check.Nfc -> CheckText(
        title = "NFC",
        okText = "On. Tapping a tag starts or ends focus.",
        offText = "Off. Tag taps do nothing, so you can't end focus early.",
        button = "Turn on NFC",
    )
    Check.Tag -> CheckText(
        title = "A paired tag",
        okText = "At least one tag is paired.",
        offText = "No tag paired yet. A tag is the only way to end focus before its end time.",
        button = "Pair a tag",
    )
}

@Composable
private fun CheckRow(check: Check, ok: Boolean, onPairTag: () -> Unit) {
    val context = LocalContext.current
    val t = check.text()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (ok) A2.Card else A2.BadContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(ok)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    t.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (ok) A2.OnSurface else A2.OnBadContainer,
                )
                Text(
                    if (ok) t.okText else t.offText,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = if (ok) A2.OnSurfaceVariant else A2.OnBadContainer,
                )
            }
        }
        if (!ok) {
            Button(
                onClick = {
                    when (check) {
                        Check.UsageAccess -> SetupFixes.openUsageAccess(context)
                        Check.Accessibility -> SetupFixes.openAccessibility(context)
                        Check.Battery -> SetupFixes.openBattery(context)
                        Check.Nfc -> SetupFixes.openNfc(context)
                        Check.Tag -> onPairTag()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = A2.Bad),
                modifier = Modifier.padding(start = 42.dp),
            ) { Text(t.button) }
            if (check == Check.Accessibility) {
                Text(
                    "Greyed out? Open App info, tap the ⋮ menu at the top right, choose " +
                        "\"Allow restricted settings\", then try again.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = A2.OnBadContainer,
                    modifier = Modifier.padding(start = 42.dp),
                )
                TextButton(
                    onClick = { SetupFixes.openAppInfo(context) },
                    modifier = Modifier.padding(start = 30.dp),
                ) { Text("Open App info", color = A2.Bad) }
            }
        }
    }
}

@Composable
private fun StatusDot(ok: Boolean) {
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (ok) A2.GoodContainer else A2.Bad),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (ok) Icons.Filled.Check else Icons.Filled.Warning,
            contentDescription = if (ok) "On" else "Needs fixing",
            tint = if (ok) A2.GoodText else Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** Red strip shown at the top of the Usage tab while something in Setup is off. */
@Composable
fun SetupWarningBanner(problemCount: Int, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(A2.BadContainer)
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = A2.Bad, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            if (problemCount == 1) "1 setting needs fixing" else "$problemCount settings need fixing",
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = A2.OnBadContainer,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOpen) { Text("Fix", color = A2.Bad) }
    }
}
