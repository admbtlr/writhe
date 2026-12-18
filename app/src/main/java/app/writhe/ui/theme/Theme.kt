package app.writhe.ui.theme

import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import app.writhe.R
import app.writhe.data.FontChoice
import app.writhe.data.ThemeMode
import app.writhe.ui.editor.MdColors

@Immutable
data class WritheColors(
    val background: Color,
    val text: Color,
    val faded: Color,
    val accent: Color,
    val quote: Color,
    val codeBackground: Color,
    val divider: Color,
    val bar: Color,
) {
    fun forEditor() = MdColors(
        background = background.toArgb(),
        text = text.toArgb(),
        faded = faded.toArgb(),
        accent = accent.toArgb(),
        quote = quote.toArgb(),
        codeBackground = codeBackground.toArgb(),
    )
}

val LightColors = WritheColors(
    background = Color(0xFFFBFAF7),
    text = Color(0xFF222222),
    faded = Color(0xFFAAA69E),
    accent = Color(0xFF1E8FE0),
    quote = Color(0xFF6E6A63),
    codeBackground = Color(0xFFEFEDE7),
    divider = Color(0xFFE8E5DE),
    bar = Color(0xFFF3F1EC),
)

val DarkColors = WritheColors(
    background = Color(0xFF1B1B1D),
    text = Color(0xFFDAD9D4),
    faded = Color(0xFF6C6A66),
    accent = Color(0xFF4AB0F0),
    quote = Color(0xFFA19E97),
    codeBackground = Color(0xFF2A2A2D),
    divider = Color(0xFF2C2C2F),
    bar = Color(0xFF232326),
)

val LocalWritheColors = staticCompositionLocalOf { LightColors }

val UiFont = FontFamily(
    Font(R.font.ia_quattro_regular, FontWeight.Normal),
    Font(R.font.ia_quattro_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.ia_quattro_bold, FontWeight.Bold),
)

/** The Android Typeface the editor uses for a font choice (with bold and italic variants). */
fun editorTypeface(context: android.content.Context, font: FontChoice): Typeface = when (font) {
    FontChoice.MONO -> ResourcesCompat.getFont(context, R.font.ia_mono)
    FontChoice.DUO -> ResourcesCompat.getFont(context, R.font.ia_duo)
    FontChoice.QUATTRO -> ResourcesCompat.getFont(context, R.font.ia_quattro)
    FontChoice.SERIF -> Typeface.SERIF
} ?: Typeface.MONOSPACE

@Composable
fun WritheTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val c = if (dark) DarkColors else LightColors

    val activity = LocalContext.current as? ComponentActivity
    DisposableEffect(dark) {
        val transparent = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
        activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        onDispose {}
    }

    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.accent,
        onPrimary = Color.White,
        primaryContainer = c.bar,
        onPrimaryContainer = c.text,
        secondaryContainer = c.codeBackground,
        onSecondaryContainer = c.text,
        background = c.background,
        onBackground = c.text,
        surface = c.background,
        onSurface = c.text,
        onSurfaceVariant = c.quote,
        surfaceVariant = c.bar,
        surfaceContainer = c.bar,
        surfaceContainerLow = c.bar,
        surfaceContainerHigh = c.bar,
        surfaceContainerHighest = c.codeBackground,
        outline = c.faded,
        outlineVariant = c.divider,
    )
    val base = MaterialTheme.typography
    val typography = base.copy(
        titleLarge = base.titleLarge.copy(fontFamily = UiFont),
        titleMedium = base.titleMedium.copy(fontFamily = UiFont),
        bodyLarge = base.bodyLarge.copy(fontFamily = UiFont),
        bodyMedium = base.bodyMedium.copy(fontFamily = UiFont),
        bodySmall = base.bodySmall.copy(fontFamily = UiFont),
        labelLarge = base.labelLarge.copy(fontFamily = UiFont),
        labelMedium = base.labelMedium.copy(fontFamily = UiFont),
        labelSmall = base.labelSmall.copy(fontFamily = UiFont),
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalWritheColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
