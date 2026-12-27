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

// Palet Cyber-RPG / Game HUD: midnight indigo dalam, emas arcade, bingkai cyber cyan.
internal val Bg0 = Color(0xFF070913)          // canvas utama (deep arcade void)
internal val Bg1 = Color(0xFF10162B)          // panel / HUD surface
internal val Bg2 = Color(0xFF0B1020)          // surface dalam / slot
internal val Bg3 = Color(0xFF192242)          // elevated / button / chip
internal val TerminalBg = Color(0xFF05070E)
internal val Accent = Color(0xFFFFC83D)       // arcade gold
internal val AccentDim = Color(0xFFB5821A)
internal val Ink = Color(0xFF070913)
internal val Text1 = Color(0xFFF4F7FF)        // primary text
internal val Text2 = Color(0xFFAEC0DE)        // secondary
internal val Text3 = Color(0xFF6B7DA3)        // muted / caption
internal val Line = Color(0xFF233154)         // HUD divider
internal val LineStrong = Color(0xFF3A5286)   // border tegas
internal val Success = Color(0xFF2EFF9E)      // HP / Online neon mint
internal val Warning = Color(0xFFFFB020)      // Mana / Alert amber
internal val Danger = Color(0xFFFF4D6D)       // Critical crimson
internal val Mono: FontFamily = FontFamily.Monospace

internal val TechFont: FontFamily = FontFamily(
    Font(R.font.astral_evo, FontWeight.Normal),
    Font(R.font.astral_evo, FontWeight.Medium),
    Font(R.font.astral_evo, FontWeight.Bold),
)
/** Bingkai panel & bayangan — Cyber Cyan HUD & hard pixel shadow. */
internal val Frame = Color(0xFF36D1FF)
internal val Shadow = Color(0xFF03040A)
internal val BracketGold = Color(0xFFFFC83D)

/**
 * Skala tipografi enterprise (HP):
 * display 20 · title 16 · section 14 · body 13 · caption 12 · label 11 · micro 10
 * Minimal 10sp supaya tetap terbaca di layar kecil.
 */
internal object Type {
    val display = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        color = Text1,
        letterSpacing = (-0.2).sp,
        lineHeight = 26.sp,
    )
    val kicker = TextStyle(
        fontFamily = Mono,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 1.4.sp,
        color = Accent,
    )
    val title = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = Text1,
        letterSpacing = (-0.15).sp,
        lineHeight = 22.sp,
    )
    val section = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        color = Text1,
        lineHeight = 20.sp,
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
    val label = TextStyle(
        fontFamily = Mono,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        color = Text2,
        lineHeight = 14.sp,
    )
    val micro = TextStyle(
        fontFamily = Mono,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.5.sp,
        color = Text3,
        lineHeight = 13.sp,
    )
    val monoValue = TextStyle(
        fontFamily = Mono,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        color = Text1,
        lineHeight = 16.sp,
    )
    val button = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = Text1,
        letterSpacing = 0.2.sp,
    )
}

internal val Scheme = darkColorScheme(
    primary = Accent,
    onPrimary = Ink,
    secondary = Color(0xFF6B8CAE),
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
    onError = Color(0xFF1A0A0A),
)

// Astral untuk seluruh teks UI; terminal dan editor tetap Mono.
internal val AppTypography = Typography(
    headlineSmall = Type.display.tech(),
    titleLarge = Type.title.tech(),
    titleMedium = Type.section.tech(),
    titleSmall = Type.section.copy(fontSize = 13.sp).tech(),
    bodyLarge = Type.body.copy(fontSize = 14.sp).tech(),
    bodyMedium = Type.body.tech(),
    bodySmall = Type.caption.tech(),
    labelLarge = Type.button.tech(),
    labelMedium = Type.label.tech(),
    labelSmall = Type.micro.tech(),
)

private fun TextStyle.tech() = copy(fontFamily = TechFont)
