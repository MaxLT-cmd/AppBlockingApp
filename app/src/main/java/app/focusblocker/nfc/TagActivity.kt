package app.focusblocker.nfc

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focusblocker.MainActivity
import app.focusblocker.block.BlockerService
import app.focusblocker.data.FocusStore
import app.focusblocker.data.PairedTag
import app.focusblocker.data.TagStore
import app.focusblocker.ui.A2
import app.focusblocker.ui.BlockUntilCard
import app.focusblocker.ui.FocusBlockerTheme
import app.focusblocker.ui.defaultUntil
import app.focusblocker.ui.formatClock
import app.focusblocker.ui.formatDuration
import app.focusblocker.ui.futureOrTomorrow

/**
 * Opens when the phone touches a sticker carrying the focus link (see [FocusTag]).
 * If the sticker is paired: outside focus it offers to start a session, during focus it
 * offers to end it. Anything else (an unpaired sticker, or the link sent without a real tag)
 * does nothing.
 */
class TagActivity : ComponentActivity() {

    private sealed interface Screen {
        object NotPaired : Screen
        class Start(val tag: PairedTag) : Screen
        class End(val tag: PairedTag) : Screen
        class Started(val until: Long) : Screen
        class Ended(val ranMs: Long) : Screen
    }

    private var screen by mutableStateOf<Screen>(Screen.NotPaired)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readIntent(intent)
        setContent {
            FocusBlockerTheme {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(A2.Background)
                        .safeDrawingPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    when (val s = screen) {
                        Screen.NotPaired -> NotPaired()
                        is Screen.Start -> StartFromTag(s.tag)
                        is Screen.End -> EndFromTag(s.tag)
                        is Screen.Started -> Done(
                            "Focus is on",
                            "Bad and N/A apps are blocked until ${formatClock(s.until)}. Tap a tag again to end early.",
                        )
                        is Screen.Ended -> Done(
                            "Focus ended",
                            "You focused for ${formatDuration(s.ranMs)}. Your apps are unblocked.",
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    /** Works out what this tap means. Only a real tag with a paired serial number counts. */
    private fun readIntent(intent: Intent) {
        val tag = FocusTag.tagFrom(intent)
        val paired = tag?.let { TagStore.get(this).find(FocusTag.idOf(it)) }
        screen = when {
            paired == null -> Screen.NotPaired
            FocusStore.get(this).isFocusActive() -> Screen.End(paired)
            else -> Screen.Start(paired)
        }
    }

    @Composable
    private fun StartFromTag(tag: PairedTag) {
        val context = LocalContext.current
        val focus = remember { FocusStore.get(context) }
        var until by remember(tag) { mutableLongStateOf(defaultUntil(focus.lastLengthMs)) }
        val blockerOn = remember { BlockerService.isEnabled(context) }

        Text("Start focus", fontSize = 28.sp)
        Text(
            "${tag.name} tapped. Bad and N/A apps will be blocked until the time below. " +
                "Only a tap of one of your tags can end it early.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = A2.OnSurfaceVariant,
        )
        BlockUntilCard(until = until, onChange = { until = it })
        if (!blockerOn) {
            Text(
                "Blocking is switched off in Accessibility settings, so nothing would be blocked. " +
                    "Open the app's Focus tab to switch it on.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = A2.Bad,
            )
        }
        Button(
            onClick = {
                // Check again: a session may have started from the app while this screen was open.
                if (focus.isFocusActive()) {
                    screen = Screen.End(tag)
                } else {
                    val t = futureOrTomorrow(until)
                    focus.startFocus(t)
                    screen = Screen.Started(t)
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
        ) { Text("Start focus", fontSize = 16.sp, fontWeight = FontWeight.Medium) }
        TextButton(onClick = ::finish, modifier = Modifier.fillMaxWidth()) {
            Text("Not now", color = Color(0xFF00574F))
        }
    }

    @Composable
    private fun EndFromTag(tag: PairedTag) {
        val focus = FocusStore.get(LocalContext.current)
        val now = System.currentTimeMillis()

        Text("End focus early?", fontSize = 28.sp)
        Text(
            "${tag.name} tapped. Focus started at ${formatClock(focus.focusStart)} and runs until " +
                "${formatClock(focus.focusUntil)}, ${formatDuration(focus.focusUntil - now)} from now.",
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = A2.OnSurfaceVariant,
        )
        Button(
            onClick = { screen = Screen.Ended(focus.endFocus()) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = A2.Bad),
        ) { Text("End focus now", fontSize = 16.sp, fontWeight = FontWeight.Medium) }
        Button(
            onClick = ::finish,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
        ) { Text("Keep focusing", fontSize = 16.sp, fontWeight = FontWeight.Medium) }
    }

    @Composable
    private fun NotPaired() {
        Text("Tag not paired", fontSize = 28.sp)
        Text(
            "This sticker isn't one of your paired tags, so it can't start or end focus. " +
                "To pair it, open the Focus tab when no session is running and tap \"Pair a tag\".",
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = A2.OnSurfaceVariant,
        )
        Button(
            onClick = {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
        ) { Text("Open Focus Blocker", fontSize = 16.sp, fontWeight = FontWeight.Medium) }
        TextButton(onClick = ::finish, modifier = Modifier.fillMaxWidth()) {
            Text("Close", color = Color(0xFF00574F))
        }
    }

    @Composable
    private fun Done(title: String, body: String) {
        Text(title, fontSize = 28.sp)
        Text(body, fontSize = 16.sp, lineHeight = 24.sp, color = A2.OnSurfaceVariant)
        Button(
            onClick = ::finish,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
        ) { Text("Done", fontSize = 16.sp, fontWeight = FontWeight.Medium) }
    }
}
