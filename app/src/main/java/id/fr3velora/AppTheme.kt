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

// Palet Pixel Woodland RPG: forest bark dalam, lumut zamrud, lentera emas, bingkai kayu & cyan rune.
internal val Bg0 = Color(0xFF0A120F)          // canvas utama (deep mossy twilight)
internal val Bg1 = Color(0xFF13201B)          // panel / HUD surface (bark-moss slate)
internal val Bg2 = Color(0xFF0E1814)          // surface dalam / slot
internal val Bg3 = Color(0xFF1E3028)          // elevated / button / chip
internal val TerminalBg = Color(0xFF070C0A)
internal val Accent = Color(0xFFFFD859)       // lantern honey gold
internal val AccentDim = Color(0xFFB5821A)
internal val Ink = Color(0xFF0D140F)
internal val Text1 = Color(0xFFF6F4EC)        // warm parchment white
internal val Text2 = Color(0xFFBDD0C4)        // soft sage secondary
internal val Text3 = Color(0xFF7B9486)        // muted fern caption
internal val Line = Color(0xFF284035)         // woodland HUD divider
internal val LineStrong = Color(0xFF5A4230)   // rustic oak border
internal val Success = Color(0xFF4BE374)      // moss emerald online
internal val Warning = Color(0xFFFFB03A)      // warm amber alert
internal val Danger = Color(0xFFFF5C6D)       // crimson berry danger
internal val Mono: FontFamily = FontFamily.Monospace

internal val TechFont: FontFamily = FontFamily(
    Font(R.font.astral_evo, FontWeight.Normal),
    Font(R.font.astral_evo, FontWeight.Medium),
    Font(R.font.astral_evo, FontWeight.Bold),
)
/** Bingkai panel & bayangan — oak wood + moss glow & hard pixel shadow. */
internal val Frame = Color(0xFF7A5438)
internal val Shadow = Color(0xFF050806)
internal val BracketGold = Color(0xFFFFD859)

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
