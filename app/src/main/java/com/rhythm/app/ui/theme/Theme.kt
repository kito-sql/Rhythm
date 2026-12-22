package com.rhythm.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.rhythm.app.R

/**
 * Matte charcoal-green palette tokens for Rhythm, with a cohesive high-contrast
 * light mode counterpart for daylight LCD readability.
 *
 * Dynamic colour (Material You) is intentionally OFF so state colours and the
 * calm sage-emerald accent stay consistent across devices.
 *
 * All original token names are preserved for compatibility across screens.
 * Note: [shell] is now a neutral matte surface (never saturated blue); use
 * [accent] and [accentInk] for primary actions, active states, and controls.
 */
@Immutable
data class RhythmColors(
    val bg: Color,
    val ink: Color,
    val ink2: Color,
    val shell: Color,
    val shellInk: Color,
    val shellSubInk: Color,
    val soft: Color,
    val line: Color,
    val card: Color,
    val drift: Color,
    val due: Color,
    val dueBar: Color,
    val fresh: Color,
    val tonal: Color,
    val tonalInk: Color,
    val tinyAction: Color,
    val meterTrack: Color,
    val snackBg: Color,
    val snackFg: Color,
    val snackAction: Color,
    val isDark: Boolean,
    val accent: Color = fresh,
    val accentInk: Color = Color(0xFFFFFFFF),
    val accentSoft: Color = tonal,
    val border: Color = line,
    val borderSubtle: Color = line,
    val surfaceCard: Color = card,
    val surfaceInset: Color = soft,
    val iconBgCalm: Color = soft,
    val iconFgCalm: Color = accent,
    val iconBgViolet: Color = soft,
    val iconFgViolet: Color = ink2,
    val iconBgBlue: Color = soft,
    val iconFgBlue: Color = ink2,
    val iconBgAmber: Color = soft,
    val iconFgAmber: Color = due,
    val dueText: Color = due,
    val driftText: Color = drift,
    val checkRing: Color = line,
)

val LightRhythmColors = RhythmColors(
    bg = Color(0xFFF3F6F4),
    ink = Color(0xFF131C18),
    ink2 = Color(0xFF54665E),
    shell = Color(0xFFFFFFFF),
    shellInk = Color(0xFF131C18),
    shellSubInk = Color(0xFF54665E),
    soft = Color(0xFFE9EFEA),
    line = Color(0xFFDCE4DF),
    card = Color(0xFFFFFFFF),
    drift = Color(0xFFC4432E),
    due = Color(0xFF9E6200),
    dueBar = Color(0xFFC87D14),
    fresh = Color(0xFF1F6E4E),
    tonal = Color(0xFFE2F0E9),
    tonalInk = Color(0xFF17543B),
    tinyAction = Color(0xFF1F6E4E),
    meterTrack = Color(0xFFDCE5DF),
    snackBg = Color(0xFF1D2A24),
    snackFg = Color(0xFFF3F6F4),
    snackAction = Color(0xFF7FD1AA),
    isDark = false,
    accent = Color(0xFF1F6E4E),
    accentInk = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFE2F0E9),
    border = Color(0xFFDCE4DF),
    borderSubtle = Color(0xFFE7EDE9),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceInset = Color(0xFFECF1EE),
    iconBgCalm = Color(0xFFE4F2EB),
    iconFgCalm = Color(0xFF1F6E4E),
    iconBgViolet = Color(0xFFECEBF6),
    iconFgViolet = Color(0xFF4E4A84),
    iconBgBlue = Color(0xFFE5EFF5),
    iconFgBlue = Color(0xFF2E5D7C),
    iconBgAmber = Color(0xFFF7ECE1),
    iconFgAmber = Color(0xFF9A5518),
    dueText = Color(0xFF9E6200),
    driftText = Color(0xFFC4432E),
    checkRing = Color(0xFF95A69E),
)

val DarkRhythmColors = RhythmColors(
    bg = Color(0xFF0D1512),
    ink = Color(0xFFEEF3F0),
    ink2 = Color(0xFF90A198),
    shell = Color(0xFF15201C),
    shellInk = Color(0xFFEEF3F0),
    shellSubInk = Color(0xFF90A198),
    soft = Color(0xFF1A2823),
    line = Color(0xFF24332D),
    card = Color(0xFF15201C),
    drift = Color(0xFFE06D58),
    due = Color(0xFFE3A14B),
    dueBar = Color(0xFFD99640),
    fresh = Color(0xFF56BA8C),
    tonal = Color(0xFF1C3329),
    tonalInk = Color(0xFFAADBC3),
    tinyAction = Color(0xFF6BC49B),
    meterTrack = Color(0xFF23332C),
    snackBg = Color(0xFF202F29),
    snackFg = Color(0xFFEEF3F0),
    snackAction = Color(0xFF6BC49B),
    isDark = true,
    accent = Color(0xFF56BA8C),
    accentInk = Color(0xFF0B1410),
    accentSoft = Color(0xFF1C3329),
    border = Color(0xFF24332D),
    borderSubtle = Color(0xFF1D2A25),
    surfaceCard = Color(0xFF15201C),
    surfaceInset = Color(0xFF101916),
    iconBgCalm = Color(0xFF173126),
    iconFgCalm = Color(0xFF63BE93),
    iconBgViolet = Color(0xFF242838),
    iconFgViolet = Color(0xFF9EA6CF),
    iconBgBlue = Color(0xFF1A2A34),
    iconFgBlue = Color(0xFF7FA6C2),
    iconBgAmber = Color(0xFF31241B),
    iconFgAmber = Color(0xFFD6955C),
    dueText = Color(0xFFE3A14B),
    driftText = Color(0xFFE67B67),
    checkRing = Color(0xFF5A6E65),
)

/** Static Overpass signage typeface bundled under `res/font/`. */
val Overpass = FontFamily(
    Font(R.font.overpass_regular, FontWeight.Normal),
    Font(R.font.overpass_semibold, FontWeight.SemiBold),
    Font(R.font.overpass_extrabold, FontWeight.ExtraBold),
)

/** Returns a copy of this [TextStyle] with OpenType tabular figures (`tnum`) enabled. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/** Standard Material 3 typography mapped onto Overpass with tabular figures. */
val RhythmTypography: Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.01).em,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.01).em,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.01).em,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum",
    ),
    titleMedium = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum",
    ),
    titleSmall = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    bodyLarge = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum",
    ),
    bodyMedium = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum",
    ),
    bodySmall = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontFeatureSettings = "tnum",
    ),
    labelLarge = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = Overpass,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
)

/** Matte card shape scale: 16dp on hairline cards, 12dp on icon tiles/sheets, full pills on buttons. */
val RhythmShapes: Shapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val LocalRhythmColors = staticCompositionLocalOf { LightRhythmColors }

/** Accessor for Rhythm custom tokens inside any `@Composable`. */
object RhythmThemeTokens {
    val colors: RhythmColors
        @Composable @ReadOnlyComposable get() = LocalRhythmColors.current
}

/** Convenience alias for Rhythm custom tokens inside any `@Composable`. */
object RhythmDesign {
    val colors: RhythmColors
        @Composable @ReadOnlyComposable get() = LocalRhythmColors.current
}

@Composable
fun RhythmTheme(
    dark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val c = if (dark) DarkRhythmColors else LightRhythmColors
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = c.accent,
            onPrimary = c.accentInk,
            primaryContainer = c.tonal,
            onPrimaryContainer = c.tonalInk,
            secondary = c.accent,
            onSecondary = c.accentInk,
            secondaryContainer = c.tonal,
            onSecondaryContainer = c.tonalInk,
            background = c.bg,
            onBackground = c.ink,
            surface = c.bg,
            onSurface = c.ink,
            surfaceVariant = c.soft,
            onSurfaceVariant = c.ink2,
            outline = c.border,
            outlineVariant = c.borderSubtle,
            surfaceContainerLowest = c.surfaceInset,
            surfaceContainerLow = c.bg,
            surfaceContainer = c.surfaceCard,
            surfaceContainerHigh = c.soft,
            surfaceContainerHighest = c.tonal,
            error = c.drift,
            onError = Color(0xFF131C18),
            inverseSurface = c.snackBg,
            inverseOnSurface = c.snackFg,
            inversePrimary = c.snackAction,
        )
    } else {
        lightColorScheme(
            primary = c.accent,
            onPrimary = c.accentInk,
            primaryContainer = c.tonal,
            onPrimaryContainer = c.tonalInk,
            secondary = c.accent,
            onSecondary = c.accentInk,
            secondaryContainer = c.tonal,
            onSecondaryContainer = c.tonalInk,
            background = c.bg,
            onBackground = c.ink,
            surface = c.bg,
            onSurface = c.ink,
            surfaceVariant = c.soft,
            onSurfaceVariant = c.ink2,
            outline = c.border,
            outlineVariant = c.borderSubtle,
            surfaceContainerLowest = c.surfaceInset,
            surfaceContainerLow = c.bg,
            surfaceContainer = c.surfaceCard,
            surfaceContainerHigh = c.soft,
            surfaceContainerHighest = c.tonal,
            error = c.drift,
            onError = Color(0xFFFFFFFF),
            inverseSurface = c.snackBg,
            inverseOnSurface = c.snackFg,
            inversePrimary = c.snackAction,
        )
    }

    CompositionLocalProvider(LocalRhythmColors provides c) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RhythmTypography,
            shapes = RhythmShapes,
        ) {
            CompositionLocalProvider(
                LocalTextStyle provides TextStyle(
                    fontFamily = Overpass,
                    color = c.ink,
                    fontFeatureSettings = "tnum",
                ),
                content = content,
            )
        }
    }
}
