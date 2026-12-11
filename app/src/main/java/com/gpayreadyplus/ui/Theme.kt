package com.gpayreadyplus.ui

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.gpayreadyplus.GpayFix
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 4dp spacing grid used everywhere. */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    /** Standard screen gutter. */
    val gutter = 16.dp
    /** Standard minimum touch target. */
    val touch = 48.dp
    /** Content never gets wider than this, so phones in landscape and tablets stay readable. */
    val maxContent = 600.dp
}

/** Semantic state colours (ok / attention / blocked) — separate from the brand scheme. */
@Immutable
class StatusColors(
    val ok: Color, val onOk: Color, val okContainer: Color, val onOkContainer: Color,
    val warn: Color, val onWarn: Color, val warnContainer: Color, val onWarnContainer: Color,
    val bad: Color, val onBad: Color, val badContainer: Color, val onBadContainer: Color,
)

private val LightStatus = StatusColors(
    ok = Color(0xFF1B6B45), onOk = Color.White, okContainer = Color(0xFFD3F1DF), onOkContainer = Color(0xFF00210F),
    warn = Color(0xFF8A5100), onWarn = Color.White, warnContainer = Color(0xFFFFDDB4), onWarnContainer = Color(0xFF2B1700),
    bad = Color(0xFFB3261E), onBad = Color.White, badContainer = Color(0xFFFFDAD6), onBadContainer = Color(0xFF410002),
)
private val DarkStatus = StatusColors(
    ok = Color(0xFF7ED9A4), onOk = Color(0xFF00391E), okContainer = Color(0xFF0C4F2F), onOkContainer = Color(0xFFD3F1DF),
    warn = Color(0xFFFFB95C), onWarn = Color(0xFF492900), warnContainer = Color(0xFF693C00), onWarnContainer = Color(0xFFFFDDB4),
    bad = Color(0xFFFFB4AB), onBad = Color(0xFF690005), badContainer = Color(0xFF93000A), onBadContainer = Color(0xFFFFDAD6),
)

val LocalStatus = staticCompositionLocalOf { LightStatus }

val MaterialTheme.status: StatusColors
    @Composable get() = LocalStatus.current

private val Light: ColorScheme = lightColorScheme(
    primary = Color(0xFF0F5C4D), onPrimary = Color.White,
    primaryContainer = Color(0xFFBDEFE0), onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4A635C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDE8DF), onSecondaryContainer = Color(0xFF05201A),
    tertiary = Color(0xFF8A5100), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDB4), onTertiaryContainer = Color(0xFF2B1700),
    background = Color(0xFFF4F9F6), onBackground = Color(0xFF171D1B),
    surface = Color(0xFFF4F9F6), onSurface = Color(0xFF171D1B),
    surfaceVariant = Color(0xFFDBE5E0), onSurfaceVariant = Color(0xFF3F4945),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEEF4F1),
    surfaceContainer = Color(0xFFE8EFEB),
    surfaceContainerHigh = Color(0xFFE2E9E5),
    surfaceContainerHighest = Color(0xFFDCE4E0),
    outline = Color(0xFF6F7975), outlineVariant = Color(0xFFBFC9C4),
    error = Color(0xFFBA1A1A), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF2B3230), inverseOnSurface = Color(0xFFECF2EE), inversePrimary = Color(0xFF86D6C0),
)

private val Dark: ColorScheme = darkColorScheme(
    primary = Color(0xFF86D6C0), onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF00513F), onPrimaryContainer = Color(0xFFA2F2DC),
    secondary = Color(0xFFB1CCC3), onSecondary = Color(0xFF1C352E),
    secondaryContainer = Color(0xFF334B44), onSecondaryContainer = Color(0xFFCDE8DF),
    tertiary = Color(0xFFFFB95C), onTertiary = Color(0xFF492900),
    tertiaryContainer = Color(0xFF693C00), onTertiaryContainer = Color(0xFFFFDDB4),
    background = Color(0xFF0E1513), onBackground = Color(0xFFDEE4E0),
    surface = Color(0xFF0E1513), onSurface = Color(0xFFDEE4E0),
    surfaceVariant = Color(0xFF3F4945), onSurfaceVariant = Color(0xFFBFC9C4),
    surfaceContainerLowest = Color(0xFF090F0E),
    surfaceContainerLow = Color(0xFF161D1B),
    surfaceContainer = Color(0xFF1A211F),
    surfaceContainerHigh = Color(0xFF242B29),
    surfaceContainerHighest = Color(0xFF2F3634),
    outline = Color(0xFF899390), outlineVariant = Color(0xFF3F4945),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFDEE4E0), inverseOnSurface = Color(0xFF2B3230), inversePrimary = Color(0xFF0F5C4D),
)

private val Sans = FontFamily.SansSerif

private fun ts(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = Sans, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp,
)

private val AppTypography = Typography(
    displaySmall = ts(36, 44, FontWeight.SemiBold, -0.5),
    headlineLarge = ts(32, 40, FontWeight.SemiBold, -0.4),
    headlineMedium = ts(28, 36, FontWeight.SemiBold, -0.3),
    headlineSmall = ts(24, 32, FontWeight.SemiBold, -0.2),
    titleLarge = ts(22, 28, FontWeight.SemiBold),
    titleMedium = ts(16, 24, FontWeight.SemiBold, 0.1),
    titleSmall = ts(14, 20, FontWeight.SemiBold, 0.1),
    bodyLarge = ts(16, 24, FontWeight.Normal, 0.15),
    bodyMedium = ts(14, 20, FontWeight.Normal, 0.2),
    bodySmall = ts(12, 16, FontWeight.Normal, 0.3),
    labelLarge = ts(14, 20, FontWeight.Medium, 0.1),
    labelMedium = ts(12, 16, FontWeight.Medium, 0.4),
    labelSmall = ts(11, 16, FontWeight.Medium, 0.5),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

/** Accent choices. [hue] null = the built-in green; [dynamic] = Material You wallpaper colours (Android 12+). */
enum class Accent(val label: String, val hue: Float?, val dynamic: Boolean = false) {
    Green("Green", null),
    Blue("Blue", 215f),
    Indigo("Indigo", 245f),
    Purple("Purple", 285f),
    Pink("Pink", 330f),
    Red("Red", 5f),
    Orange("Orange", 25f),
    Gold("Gold", 45f),
    Teal("Teal", 185f),
    Wallpaper("Wallpaper", null, dynamic = true),
}

/** The user's appearance choice, persisted and observable so the whole UI re-themes instantly. */
object Appearance {
    private const val K_MODE = "theme_mode"
    private const val K_ACCENT = "theme_accent"
    var mode by mutableStateOf(ThemeMode.System); private set
    var accent by mutableStateOf(Accent.Green); private set
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = GpayFix.prefs(ctx)
        mode = runCatching { ThemeMode.valueOf(p.getString(K_MODE, null) ?: "") }.getOrDefault(ThemeMode.System)
        accent = runCatching { Accent.valueOf(p.getString(K_ACCENT, null) ?: "") }.getOrDefault(Accent.Green)
        if (accent.dynamic && Build.VERSION.SDK_INT < 31) accent = Accent.Green
    }

    fun set(ctx: Context, m: ThemeMode) { mode = m; GpayFix.prefs(ctx).edit().putString(K_MODE, m.name).apply() }
    fun set(ctx: Context, a: Accent) { accent = a; GpayFix.prefs(ctx).edit().putString(K_ACCENT, a.name).apply() }
}

private fun hsl(h: Float, s: Float, l: Float) = Color(android.graphics.Color.HSVToColor(hslToHsv(h, s, l)))

private fun hslToHsv(h: Float, s: Float, l: Float): FloatArray {
    val v = l + s * minOf(l, 1 - l)
    val sv = if (v == 0f) 0f else 2 * (1 - l / v)
    return floatArrayOf(h, sv, v)
}

/** Re-tints the base green scheme to another hue, keeping the same tonal structure. */
private fun tinted(base: ColorScheme, hue: Float, dark: Boolean): ColorScheme =
    if (!dark) base.copy(
        primary = hsl(hue, .66f, .27f), onPrimary = Color.White,
        primaryContainer = hsl(hue, .62f, .88f), onPrimaryContainer = hsl(hue, .80f, .09f),
        secondary = hsl(hue, .20f, .35f), onSecondary = Color.White,
        secondaryContainer = hsl(hue, .34f, .88f), onSecondaryContainer = hsl(hue, .50f, .10f),
        background = hsl(hue, .30f, .97f), surface = hsl(hue, .30f, .97f),
        surfaceVariant = hsl(hue, .20f, .89f), onSurfaceVariant = hsl(hue, .12f, .28f),
        surfaceContainerLow = hsl(hue, .26f, .94f), surfaceContainer = hsl(hue, .24f, .92f),
        surfaceContainerHigh = hsl(hue, .22f, .90f), surfaceContainerHighest = hsl(hue, .20f, .88f),
        outline = hsl(hue, .08f, .46f), outlineVariant = hsl(hue, .14f, .78f),
        inversePrimary = hsl(hue, .55f, .72f),
    ) else base.copy(
        primary = hsl(hue, .58f, .74f), onPrimary = hsl(hue, .80f, .14f),
        primaryContainer = hsl(hue, .60f, .24f), onPrimaryContainer = hsl(hue, .75f, .86f),
        secondary = hsl(hue, .30f, .76f), onSecondary = hsl(hue, .40f, .16f),
        secondaryContainer = hsl(hue, .26f, .26f), onSecondaryContainer = hsl(hue, .40f, .88f),
        background = hsl(hue, .20f, .07f), surface = hsl(hue, .20f, .07f),
        surfaceVariant = hsl(hue, .10f, .26f), onSurfaceVariant = hsl(hue, .14f, .80f),
        surfaceContainerLowest = hsl(hue, .22f, .05f),
        surfaceContainerLow = hsl(hue, .18f, .10f), surfaceContainer = hsl(hue, .16f, .12f),
        surfaceContainerHigh = hsl(hue, .14f, .16f), surfaceContainerHighest = hsl(hue, .12f, .20f),
        outline = hsl(hue, .08f, .58f), outlineVariant = hsl(hue, .10f, .28f),
        inversePrimary = hsl(hue, .66f, .27f),
    )

/** The swatch colour shown for an accent in the picker. */
fun Accent.swatch(): Color = when {
    dynamic -> Color(0xFF6C7A89)
    hue == null -> Light.primary
    else -> hsl(hue, .62f, .36f)
}

@Composable
fun GPayTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    remember { Appearance.load(ctx); true }
    val dark = when (Appearance.mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val accent = Appearance.accent
    val scheme = when {
        accent.dynamic && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        accent.hue != null -> tinted(if (dark) Dark else Light, accent.hue, dark)
        else -> if (dark) Dark else Light
    }
    // System bar icons follow the app's own theme, not the phone's.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window ?: return@SideEffect
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalStatus provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}

val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp)
