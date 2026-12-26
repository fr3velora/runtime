package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal val Bg0 = Color(0xFF12111F)
internal val Bg1 = Color(0xFF2A2A42)
internal val Bg2 = Color(0xFF1C1B2B)
internal val Bg3 = Color(0xFF3D3D5C)
internal val TerminalBg = Color(0xFF0C0B14)
internal val Accent = Color(0xFFFFCC00)
internal val AccentDim = Color(0xFFB38F00)
internal val Ink = Color(0xFF0C0B14)
internal val Text1 = Color(0xFFF5F4FA)
internal val Text2 = Color(0xFFC3C2DA)
internal val Text3 = Color(0xFF9594B8)
internal val Line = Color(0xFF47476A)
internal val LineStrong = Color(0xFF62628C)
internal val Success = Color(0xFF7DFF9B)
internal val Warning = Color(0xFFFFB020)
internal val Danger = Color(0xFFFF6B6B)
internal val Mono: FontFamily = FontFamily.Monospace

internal val TechFont: FontFamily = FontFamily(
    Font(R.font.astral_evo, FontWeight.Normal),
    Font(R.font.astral_evo, FontWeight.Medium),
    Font(R.font.astral_evo, FontWeight.Bold),
)
/** Warna bingkai utama dan bayangan keras. */
internal val Frame = Color(0xFF4ECDC4)
internal val Shadow = Color(0xFF06050B)
internal val BracketGold = Color(0xFFE8C76A)


internal object Type {
    val kicker = TextStyle(
        fontFamily = Mono,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 1.2.sp,
        color = Accent,
    )
    val title = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = Text1,
        letterSpacing = (-0.2).sp,
    )
    val section = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        color = Text1,
    )
    val body = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = Text2,
        lineHeight = 18.sp,
    )
    val caption = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        color = Text3,
        lineHeight = 16.sp,
    )
    val monoValue = TextStyle(
        fontFamily = Mono,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        color = Text1,
    )
}

internal val Scheme = darkColorScheme(
    primary = Accent,
    onPrimary = Ink,
    secondary = Color(0xFF7EA6FF),
    onSecondary = Color(0xFF0A1018),
    tertiary = Success,
    background = Bg0,
    onBackground = Text1,
    surface = Bg1,
    onSurface = Text1,
    surfaceVariant = Bg2,
    onSurfaceVariant = Text2,
    outline = LineStrong,
    error = Danger,
    onError = Color(0xFF1B080B),
)

// Astral untuk seluruh teks UI; terminal dan editor tetap Mono.
internal val AppTypography = Typography(
    titleLarge = Type.title.tech(),
    titleMedium = Type.section.tech(),
    bodyLarge = Type.body.copy(fontSize = 14.sp).tech(),
    bodyMedium = Type.body.tech(),
    bodySmall = Type.caption.tech(),
    labelLarge = Type.section.tech(),
    labelMedium = Type.caption.tech(),
    labelSmall = Type.caption.copy(fontSize = 11.sp).tech(),
)

private fun TextStyle.tech() = copy(fontFamily = TechFont)
