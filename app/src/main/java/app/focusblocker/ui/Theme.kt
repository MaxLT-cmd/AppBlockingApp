package app.focusblocker.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.focusblocker.R

/** Look "A2": calm light teal base, with red for bad time and green for good time. */
object A2 {
    val Background = Color(0xFFF4FBF8)
    val Card = Color(0xFFE3EEEA)
    val Primary = Color(0xFF006A60)
    val PrimaryContainer = Color(0xFF9EF2E4)
    val OnPrimaryContainer = Color(0xFF00201C)
    val OnSurface = Color(0xFF161D1C)
    val OnSurfaceVariant = Color(0xFF3F4947)
    val Muted = Color(0xFF534341)
    val Outline = Color(0xFF6F7977)
    val Track = Color(0xFFDAE5E1)

    val Bad = Color(0xFFB3261E)
    val BadContainer = Color(0xFFFFDAD6)
    val OnBadContainer = Color(0xFF410E0B)

    val GoodText = Color(0xFF146C2E)
    val GoodBar = Color(0xFF6DD58C)
    val GoodRow = Color(0xFF3FA05E)
    val GoodContainer = Color(0xFFC4EED0)
    val OnGoodContainer = Color(0xFF072711)

    val NA = Color(0xFF8A9592)
    val NASelected = Color(0xFFBEC9C6)
}

private val Roboto = FontFamily(
    Font(R.font.roboto_regular, FontWeight.Normal),
    Font(R.font.roboto_medium, FontWeight.Medium),
    Font(R.font.roboto_bold, FontWeight.Bold),
)

private val colors = lightColorScheme(
    primary = A2.Primary,
    onPrimary = Color.White,
    primaryContainer = A2.PrimaryContainer,
    onPrimaryContainer = A2.OnPrimaryContainer,
    secondaryContainer = A2.PrimaryContainer,
    onSecondaryContainer = A2.OnPrimaryContainer,
    background = A2.Background,
    onBackground = A2.OnSurface,
    surface = A2.Background,
    onSurface = A2.OnSurface,
    surfaceVariant = A2.Card,
    onSurfaceVariant = A2.OnSurfaceVariant,
    surfaceContainer = A2.Card,
    surfaceContainerHigh = A2.Card,
    surfaceContainerHighest = A2.Card,
    outline = A2.Outline,
    error = A2.Bad,
    errorContainer = A2.BadContainer,
    onErrorContainer = A2.OnBadContainer,
)

private val typography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = Roboto),
        displayMedium = t.displayMedium.copy(fontFamily = Roboto),
        displaySmall = t.displaySmall.copy(fontFamily = Roboto),
        headlineLarge = t.headlineLarge.copy(fontFamily = Roboto),
        headlineMedium = t.headlineMedium.copy(fontFamily = Roboto),
        headlineSmall = t.headlineSmall.copy(fontFamily = Roboto),
        titleLarge = t.titleLarge.copy(fontFamily = Roboto),
        titleMedium = t.titleMedium.copy(fontFamily = Roboto),
        titleSmall = t.titleSmall.copy(fontFamily = Roboto),
        bodyLarge = t.bodyLarge.copy(fontFamily = Roboto),
        bodyMedium = t.bodyMedium.copy(fontFamily = Roboto),
        bodySmall = t.bodySmall.copy(fontFamily = Roboto),
        labelLarge = t.labelLarge.copy(fontFamily = Roboto),
        labelMedium = t.labelMedium.copy(fontFamily = Roboto),
        labelSmall = t.labelSmall.copy(fontFamily = Roboto),
    )
}

@Composable
fun FocusBlockerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
