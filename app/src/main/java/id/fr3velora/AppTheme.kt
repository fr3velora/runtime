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

// Palet enterprise dark: slate dalam, aksen emas soft, bingkai teal muted.
// Hindari neon/arcade supaya terasa produk profesional.
internal val Bg0 = Color(0xFF0B0D12)          // canvas utama
internal val Bg1 = Color(0xFF141821)          // panel / surface
internal val Bg2 = Color(0xFF10141C)          // surface dalam
internal val Bg3 = Color(0xFF1C2330)          // elevated / chip
internal val TerminalBg = Color(0xFF080A0E)
internal val Accent = Color(0xFFD4AF37)       // champagne gold (bukan kuning cerah)
internal val AccentDim = Color(0xFF9A7B2F)
internal val Ink = Color(0xFF0B0D12)
internal val Text1 = Color(0xFFF2F4F7)         // primary text
internal val Text2 = Color(0xFFA8B0BD)         // secondary
internal val Text3 = Color(0xFF6B7380)         // muted / caption
internal val Line = Color(0xFF2A3340)          // divider soft
internal val LineStrong = Color(0xFF3D4A5C)    // border tegas
internal val Success = Color(0xFF3DDC97)       // mint profesional
internal val Warning = Color(0xFFE8A838)
internal val Danger = Color(0xFFE85D5D)
internal val Mono: FontFamily = FontFamily.Monospace

internal val TechFont: FontFamily = FontFamily(
    Font(R.font.astral_evo, FontWeight.Normal),
    Font(R.font.astral_evo, FontWeight.Medium),
    Font(R.font.astral_evo, FontWeight.Bold),
)
/** Bingkai panel & bayangan — teal soft enterprise. */
internal val Frame = Color(0xFF5B8A9A)
internal val Shadow = Color(0xFF050608)
internal val BracketGold = Color(0xFFC9A227)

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
