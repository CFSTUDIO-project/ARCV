package app.arcv.files.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.arcv.files.core.FileKind
import app.arcv.files.data.AppSettings
import app.arcv.files.data.MotionMode
import app.arcv.files.data.ThemeMode

@Immutable
class ArcvColors(
    val dark: Boolean,
    val bg: Color, val surface: Color, val elevated: Color,
    val accent: Color, val onAccent: Color,
    val text: Color, val textDim: Color, val border: Color,
    val success: Color, val warning: Color, val error: Color, val disabled: Color,
    val folderFront: Color, val folderBack: Color, val scrim: Color,
) {
    val selection: Color get() = accent.copy(alpha = if (dark) 0.20f else 0.14f)
}

val DarkColors = ArcvColors(
    dark = true, bg = Color(0xFF101318), surface = Color(0xFF202630), elevated = Color(0xFF303B49),
    accent = Color(0xFF568BFF), onAccent = Color(0xFF0B1220), text = Color(0xFFE5EAF2), textDim = Color(0xFF9BA7B8),
    border = Color(0xFF2E3744), success = Color(0xFF4CC38A), warning = Color(0xFFE5B454), error = Color(0xFFF0626E),
    disabled = Color(0xFF5B6678), folderFront = Color(0xFF6C94E6), folderBack = Color(0xFF4A6DB0), scrim = Color(0xAA05070A),
)

val LightColors = ArcvColors(
    dark = false, bg = Color(0xFFF2F4F8), surface = Color(0xFFFFFFFF), elevated = Color(0xFFE6EAF1),
    accent = Color(0xFF2F63E0), onAccent = Color.White, text = Color(0xFF151A22), textDim = Color(0xFF586478),
    border = Color(0xFFD6DCE6), success = Color(0xFF1F9D68), warning = Color(0xFFB7791F), error = Color(0xFFD64550),
    disabled = Color(0xFF9AA4B5), folderFront = Color(0xFF6F96E8), folderBack = Color(0xFF4D72BE), scrim = Color(0x77101520),
)

val TagColors = listOf(
    Color(0xFFE0626D), Color(0xFFE59A4F), Color(0xFFE5C250), Color(0xFF55BE86), Color(0xFF568BFF), Color(0xFFA98BE8), Color(0xFF8793A6),
)

fun kindColor(kind: FileKind, dark: Boolean): Color {
    val c = when (kind) {
        FileKind.FOLDER -> 0xFF6C94E6
        FileKind.ARCHIVE -> 0xFF568BFF
        FileKind.IMAGE -> 0xFF4FB3A5
        FileKind.VIDEO -> 0xFF9B86E8
        FileKind.AUDIO -> 0xFFD97DA5
        FileKind.PDF -> 0xFFE0626D
        FileKind.DOCUMENT -> 0xFF6FA0E8
        FileKind.SHEET -> 0xFF55BE86
        FileKind.SLIDES -> 0xFFE59A4F
        FileKind.TEXT -> 0xFF9AA7BA
        FileKind.CODE -> 0xFFD9B05A
        FileKind.APK -> 0xFF8CCB6E
        FileKind.DATA -> 0xFF5FBFD6
        FileKind.FONT -> 0xFFB7A4EB
        FileKind.OTHER -> 0xFF8793A6
    }
    val base = Color(c)
    return if (dark) base else Color(red = base.red * 0.82f, green = base.green * 0.82f, blue = base.blue * 0.82f)
}

@Immutable
class Motion(val scale: Float, val slides: Boolean) {
    val on: Boolean get() = scale > 0f
    fun ms(base: Int): Int = (base * scale).toInt()
    fun <T> tw(base: Int, easing: Easing = Ease.emphasized, delay: Int = 0): FiniteAnimationSpec<T> =
        if (scale <= 0f) snap() else tween(ms(base).coerceAtLeast(1), ms(delay), easing)
    fun <T> sp(): FiniteAnimationSpec<T> = if (scale <= 0f) snap() else spring(dampingRatio = 0.78f, stiffness = 520f)
}

object Ease {
    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val standard = FastOutSlowInEasing
}

val LocalArcv = staticCompositionLocalOf { DarkColors }
val LocalMotion = staticCompositionLocalOf { Motion(1f, true) }
val LocalSettings = compositionLocalOf { AppSettings() }

object Arcv {
    val colors: ArcvColors @Composable @ReadOnlyComposable get() = LocalArcv.current
    val motion: Motion @Composable @ReadOnlyComposable get() = LocalMotion.current
    val settings: AppSettings @Composable @ReadOnlyComposable get() = LocalSettings.current
}

object T {
    val title = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    val name = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)
    val body = TextStyle(fontSize = 14.sp)
    val meta = TextStyle(fontSize = 12.sp)
    val label = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
}

@Composable
fun ArcvTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.theme) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> systemDark }
    val c = if (dark) DarkColors else LightColors
    val ctx = LocalContext.current
    val sys = remember { try { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) } catch (e: Exception) { 1f } }
    // Both are remembered: a new instance here would recompose the entire app on any settings change.
    val motion = remember(settings.motion, sys) {
        when {
            settings.motion == MotionMode.OFF || sys == 0f -> Motion(0f, false)
            settings.motion == MotionMode.REDUCED -> Motion(0.5f, false)
            else -> Motion(1f, true)
        }
    }
    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window
        if (w != null) {
            val ic = WindowCompat.getInsetsController(w, view)
            ic.isAppearanceLightStatusBars = !dark
            ic.isAppearanceLightNavigationBars = !dark
        }
    }
    val scheme = remember(c) {
        if (dark) darkColorScheme(primary = c.accent, onPrimary = c.onAccent, background = c.bg, surface = c.surface, onSurface = c.text, onBackground = c.text, error = c.error)
        else lightColorScheme(primary = c.accent, onPrimary = c.onAccent, background = c.bg, surface = c.surface, onSurface = c.text, onBackground = c.text, error = c.error)
    }
    CompositionLocalProvider(LocalArcv provides c, LocalMotion provides motion, LocalSettings provides settings) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
