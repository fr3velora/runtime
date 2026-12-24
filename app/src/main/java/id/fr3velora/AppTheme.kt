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

internal val Bg0 = Color(0xFF06080D)
internal val Bg1 = Color(0xFF0B0F16)
internal val Bg2 = Color(0xFF121821)
internal val Bg3 = Color(0xFF1A222E)
internal val TerminalBg = Color(0xFF05070B)
internal val Accent = Color(0xFF5FE9C5)
internal val AccentDim = Color(0xFF2A9F84)
internal val Ink = Color(0xFF06140F)
internal val Text1 = Color(0xFFF2F5F8)
internal val Text2 = Color(0xFFB4BECB)
internal val Text3 = Color(0xFF8B97A8)
internal val Line = Color(0xFF1E2733)
internal val LineStrong = Color(0xFF2E3A4A)
internal val Success = Color(0xFF4FD6A0)
internal val Warning = Color(0xFFE8C06A)
internal val Danger = Color(0xFFFF6B7D)
internal val Mono: FontFamily = FontFamily.Monospace

// Font custom bergaya techno untuk judul/brand di beranda.
// CATATAN LISENSI: font sumbernya (MADE Evolve Sans EVO, file res/font/astral_evo.ttf)
// berlisensi "Free for personal use ONLY" — jangan dipakai di build yang didistribusikan
// ke orang lain / dipublikasikan tanpa lisensi komersial. Ganti ke font open-license
// (mis. Orbitron, Chakra Petch) kalau APK ini akan dibagikan.
internal val TechFont: FontFamily = FontFamily(
    Font(R.font.astral_evo, FontWeight.Normal),
    Font(R.font.astral_evo, FontWeight.Medium),
    Font(R.font.astral_evo, FontWeight.Bold),
)

// Aksen dekoratif untuk motif "bracket" di beranda — kotak-kotak kecil di sudut
// panel dan garis judul, dipakai di DashboardScreen.kt saja.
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

internal val AppTypography = Typography(
    titleLarge = Type.title,
    titleMedium = Type.section,
    bodyLarge = Type.body.copy(fontSize = 14.sp),
    bodyMedium = Type.body,
    bodySmall = Type.caption,
    labelLarge = Type.section,
    labelMedium = Type.caption,
    labelSmall = Type.caption.copy(fontSize = 11.sp),
)
