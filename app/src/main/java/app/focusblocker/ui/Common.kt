package app.focusblocker.ui

import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import app.focusblocker.data.Label

/** Text and bar colours for each label. */
fun Label.textColor(): Color = when (this) {
    Label.Bad -> A2.Bad
    Label.Good -> A2.GoodText
    Label.NA -> A2.OnSurfaceVariant
}

fun Label.barColor(): Color = when (this) {
    Label.Bad -> A2.Bad
    Label.Good -> A2.GoodRow
    Label.NA -> A2.NA
}

class AppInfo(val label: String, val icon: ImageBitmap?)

@Composable
fun rememberAppInfo(pkg: String): AppInfo {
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

@Composable
fun AppIcon(info: AppInfo, size: Dp) {
    val icon = info.icon
    if (icon != null) {
        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(size).clip(CircleShape))
    } else {
        Box(
            Modifier.size(size).clip(CircleShape).background(A2.Outline),
            contentAlignment = Alignment.Center,
        ) {
            Text(info.label.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * Good | N/A | Bad picker, as in the A2 mockup. Choices that [allowed] rejects (strict mode)
 * are greyed out; tapping one calls [onLocked] instead of [onPick].
 */
@Composable
fun LabelPicker(
    selected: Label,
    onPick: (Label) -> Unit,
    dimmed: Boolean = false,
    allowed: (Label) -> Boolean = { true },
    onLocked: () -> Unit = {},
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, A2.Outline, RoundedCornerShape(18.dp))
    ) {
        Label.entries.forEach { l ->
            val on = l == selected
            val ok = on || allowed(l)
            val (bg, fg) = when {
                !on && !ok -> A2.Track to A2.Outline
                !on -> Color.White to A2.OnSurfaceVariant
                l == Label.Good -> A2.GoodText to Color.White
                l == Label.Bad -> A2.Bad to Color.White
                else -> A2.NASelected to A2.OnSurface
            }
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .defaultMinSize(minWidth = 48.dp)
                    .background(if (on && dimmed) bg.copy(alpha = 0.55f) else bg)
                    .semantics { this.selected = on }
                    .clickable(role = Role.RadioButton) { if (ok) onPick(l) else onLocked() }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(l.display, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = A2.OnSurfaceVariant,
        modifier = modifier,
    )
}
