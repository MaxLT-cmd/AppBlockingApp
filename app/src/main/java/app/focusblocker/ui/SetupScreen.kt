package app.focusblocker.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** First-run screen: explains and opens the Usage access setting. */
@Composable
fun SetupScreen() {
    val context = LocalContext.current
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Set up Focus Blocker", style = MaterialTheme.typography.headlineMedium)
            Text(
                "To show your screen time, this app needs Usage access. " +
                    "Your data never leaves this phone: the app has no internet permission at all.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "Tap the button, find Focus Blocker in the list, and switch on \"Permit usage access\". " +
                    "Then come back here.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }) {
                Text("Open Usage access settings")
            }
        }
    }
}
