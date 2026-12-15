package app.focusblocker.nfc

import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focusblocker.data.FocusStore
import app.focusblocker.data.TagStore
import app.focusblocker.ui.A2
import app.focusblocker.ui.FocusBlockerTheme

/**
 * Pairs a sticker: while this screen is open, touching a tag writes the focus link onto it
 * and remembers its serial number. Not allowed during focus, so a new tag can't be used to
 * end a running session.
 */
class PairTagActivity : ComponentActivity(), NfcAdapter.ReaderCallback {

    private sealed interface State {
        object Waiting : State
        class Paired(val name: String) : State
        class Failed(val message: String) : State
    }

    private var state by mutableStateOf<State>(State.Waiting)
    private var name by mutableStateOf("")
    private var nfcOn by mutableStateOf(false)
    private var focusActive by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        name = TagStore.get(this).nextName()
        setContent { FocusBlockerTheme { Content() } }
    }

    override fun onResume() {
        super.onResume()
        nfcOn = FocusTag.nfcOn(this)
        focusActive = FocusStore.get(this).isFocusActive()
        // While this screen is open, tags come straight here instead of opening other apps.
        NfcAdapter.getDefaultAdapter(this)?.enableReaderMode(
            this,
            this,
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V,
            null,
        )
    }

    override fun onPause() {
        NfcAdapter.getDefaultAdapter(this)?.disableReaderMode(this)
        super.onPause()
    }

    /** Called by Android on a background thread when a tag touches the phone. */
    override fun onTagDiscovered(tag: Tag) {
        if (state is State.Paired) return // showing the result; "Pair another" resets
        if (FocusStore.get(this).isFocusActive()) {
            runOnUiThread { focusActive = true }
            return
        }
        val tagName = name.trim().ifEmpty { TagStore.get(this).nextName() }
        val result = try {
            FocusTag.write(this, tag)
            TagStore.get(this).add(FocusTag.idOf(tag), tagName)
            State.Paired(tagName)
        } catch (e: TagWriteException) {
            State.Failed(e.message ?: "Couldn't write to this tag.")
        }
        runOnUiThread { state = result }
    }

    @androidx.compose.runtime.Composable
    private fun Content() {
        Column(
            Modifier
                .fillMaxSize()
                .background(A2.Background)
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text("Pair a tag", fontSize = 28.sp)
            when {
                !FocusTag.hasNfc(this@PairTagActivity) -> Message(
                    "This phone has no NFC", "Tags need a phone with NFC.", bad = true,
                )
                focusActive -> Message(
                    "Focus is running",
                    "Tags can't be paired during focus. Try again once the session ends.",
                    bad = true,
                )
                !nfcOn -> {
                    Message("NFC is switched off", "Switch on NFC, then come back to this screen.", bad = true)
                    Button(
                        onClick = { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                        colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
                    ) { Text("Open NFC settings") }
                }
                else -> when (val s = state) {
                    State.Waiting -> Waiting()
                    is State.Paired -> {
                        Message(
                            "${s.name} is paired",
                            "Tap it any time to start focus. During focus, tapping it lets you end the session early.",
                            bad = false,
                        )
                        Button(
                            onClick = ::finish,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = A2.Primary),
                        ) { Text("Done", fontSize = 16.sp, fontWeight = FontWeight.Medium) }
                        TextButton(onClick = {
                            name = TagStore.get(this@PairTagActivity).nextName()
                            state = State.Waiting
                        }, modifier = Modifier.fillMaxWidth()) { Text("Pair another tag", color = Color(0xFF00574F)) }
                    }
                    is State.Failed -> {
                        Message("Not paired", s.message, bad = true)
                        Waiting()
                    }
                }
            }
            if (state !is State.Paired) {
                TextButton(onClick = ::finish, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancel", color = Color(0xFF00574F))
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Waiting() {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(30) },
            label = { Text("Name, e.g. Desk or Work") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(A2.PrimaryContainer)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Hold the back of your phone on the sticker", fontSize = 18.sp, fontWeight = FontWeight.Medium,
                color = A2.OnPrimaryContainer)
            Text(
                "On a Pixel 6 the NFC reader is around the middle of the back, just below the camera bar. Keep still for a second. " +
                    "The app writes a small link onto the sticker, replacing anything already on it.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = A2.OnPrimaryContainer,
            )
        }
    }

    @androidx.compose.runtime.Composable
    private fun Message(title: String, text: String, bad: Boolean) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (bad) A2.BadContainer else A2.GoodContainer)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(if (bad) A2.Bad else A2.GoodText),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (bad) Icons.Filled.Warning else Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Medium,
                color = if (bad) A2.OnBadContainer else A2.OnGoodContainer)
            Text(text, fontSize = 14.sp, lineHeight = 20.sp,
                color = if (bad) A2.OnBadContainer else A2.OnGoodContainer)
        }
    }
}
