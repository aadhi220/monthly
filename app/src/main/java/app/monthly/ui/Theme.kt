package app.monthly.ui

import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.app
import app.monthly.data.ThemeMode

private val Teal = Color(0xFF00695C)

/** The app's light and dark schemes: wallpaper colours on Android 12+, teal before. */
internal fun appSchemes(context: android.content.Context, pureBlack: Boolean): Pair<ColorScheme, ColorScheme> {
    val light = if (Build.VERSION.SDK_INT >= 31) dynamicLightColorScheme(context) else lightColorScheme(primary = Teal)
    val dark = if (Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(context) else darkColorScheme(primary = Color(0xFF80CBC4))
    return light to if (pureBlack) dark.pureBlack() else dark
}

/**
 * The app theme. Follows Settings → Theme (system, light or dark) and, when dark, the
 * "Pure black" switch. Wallpaper colours are used on Android 12 and newer.
 */
@Composable
fun SpendTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val choice by context.app.repo.settings.theme.collectAsStateWithLifecycle()
    val dark = when (choice.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val (light, darkScheme) = appSchemes(context, choice.pureBlack)
    val scheme = if (dark) darkScheme else light

    // Status and navigation bar icons follow the app's mode, not only the system's.
    (context as? ComponentActivity)?.let { activity ->
        LaunchedEffect(dark) {
            val style = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark }
            activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/**
 * True black background for AMOLED screens. Cards, sheets and dialogs stay a step above
 * black so they remain visible; accents are unchanged.
 */
internal fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0B0B),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF222222),
    surfaceBright = Color(0xFF2A2A2A),
    surfaceVariant = Color(0xFF242424),
)
