package app.focusblocker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focusblocker.data.Label
import app.focusblocker.data.Sites

/**
 * The "Websites in Chrome" part of the Good/bad tab. Listed sites follow the same rules as
 * apps. [allowed] says whether a label change is allowed under strict mode; removing a site
 * counts as marking it Good.
 */
fun LazyListScope.siteItems(
    sites: Map<String, Label>,
    allowed: (from: Label, to: Label) -> Boolean,
    onPick: (site: String, from: Label, to: Label) -> Unit,
    onRemove: (site: String, label: Label) -> Unit,
    onAdd: () -> Unit,
    onLocked: () -> Unit,
) {
    item(key = "sites-title") { SectionTitle("Websites in Chrome", Modifier.padding(top = 4.dp)) }
    item(key = "sites-help") {
        Text(
            "Add the sites you want blocked. A site covers its subdomains too (reddit.com includes old.reddit.com). " +
                "Bad sites are blocked once you pass your daily limit, and Bad and N/A sites during focus. " +
                "Time on sites isn't counted separately: Chrome's time counts as Chrome.",
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = A2.OnSurfaceVariant,
        )
    }
    items(sites.entries.sortedBy { it.key }, key = { "site-${it.key}" }) { (site, label) ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(site, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            LabelPicker(
                selected = label,
                onPick = { onPick(site, label, it) },
                allowed = { allowed(label, it) },
                onLocked = onLocked,
            )
            val canRemove = allowed(label, Label.Good)
            IconButton(onClick = { if (canRemove) onRemove(site, label) else onLocked() }) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Remove $site",
                    tint = if (canRemove) A2.OnSurfaceVariant else A2.Outline,
                )
            }
        }
    }
    item(key = "sites-add") {
        OutlinedButton(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = Color(0xFF00574F), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (sites.isEmpty()) "Add a website" else "Add another website", color = Color(0xFF00574F))
        }
    }
}

/** Asks for a website and its label. New sites start as Bad. */
@Composable
fun AddSiteDialog(existing: Set<String>, onAdd: (site: String, label: Label) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var label by remember { mutableStateOf(Label.Bad) }
    val site = Sites.normalize(text)
    val error = when {
        text.isBlank() -> null
        site == null -> "Type a website, like reddit.com"
        site in existing -> "$site is already listed"
        else -> null
    }
    val ok = site != null && site !in existing
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a website") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(100) },
                    label = { Text("Website, e.g. reddit.com") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = if (error != null) { { Text(error) } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Label", fontSize = 15.sp, modifier = Modifier.weight(1f))
                    LabelPicker(selected = label, onPick = { label = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (site != null && ok) onAdd(site, label) }, enabled = ok) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = A2.Background,
    )
}
