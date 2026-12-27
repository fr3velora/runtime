package id.fr3velora

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal enum class PixelBiome {
    LAGOON,   // Host / Dashboard — Mossy Lagoon & Axolotl
    WOODLAND, // Site / File Manager — Ancient Twig Woodland
    CRYSTAL,  // Network Console — Crystal Cavern Observatory
    HEARTH,   // Terminal / Shell — Deep Pine Hearth Cave
    AUTUMN,   // Settings — Autumn Maple Camp
    SAKURA,   // Profile & Account — Moonlit Sakura Grove
    FORGE,    // Studio Mode — Mystic Timber Forge
    MARKET,   // Payment Listener — Golden Lantern Market
}

internal enum class DockIconKind {
    HOST,
    SITE,
    NET,
    SHELL,
    PROFILE,
    STUDIO,
    LISTENER,
    SETTINGS,
}

internal data class BiomeSpec(
    val id: PixelBiome,
    val label: String,
    val skyTop: Color,
    val skyMid: Color,
    val skyBottom: Color,
    val surfaceTop: Color,
    val surfaceBottom: Color,
    val accent: Color,
    val accentAlt: Color,
    val border: Color,
    val particle: Color,
    val backdropTop: Color,
    val backdropBottom: Color,
)

internal val PixelBiome.spec: BiomeSpec
    get() = when (this) {
        PixelBiome.LAGOON -> BiomeSpec(
            id = this,
            label = "LAGOON",
            skyTop = Color(0xFF061B24),
            skyMid = Color(0xFF0A2B36),
            skyBottom = Color(0xFF103C47),
            surfaceTop = Color(0xFF0A2229),
            surfaceBottom = Color(0xFF06151B),
            accent = Color(0xFF3AE8FF),
            accentAlt = Color(0xFF4BE374),
            border = Color(0xFF2FA4B8),
            particle = Color(0xFF8CF5FF),
            backdropTop = Color(0xFF061217),
            backdropBottom = Color(0xFF0A1F24),
        )
        PixelBiome.WOODLAND -> BiomeSpec(
            id = this,
            label = "WOODLAND",
            skyTop = Color(0xFF141D12),
            skyMid = Color(0xFF1B2B18),
            skyBottom = Color(0xFF26331C),
            surfaceTop = Color(0xFF192216),
            surfaceBottom = Color(0xFF11180F),
            accent = Color(0xFF6BE078),
            accentAlt = Color(0xFFFFD859),
            border = Color(0xFF7A5438),
            particle = Color(0xFFFFE97D),
            backdropTop = Color(0xFF0B120A),
            backdropBottom = Color(0xFF152012),
        )
        PixelBiome.CRYSTAL -> BiomeSpec(
            id = this,
            label = "CRYSTAL",
            skyTop = Color(0xFF0E1326),
            skyMid = Color(0xFF171E3B),
            skyBottom = Color(0xFF241B40),
            surfaceTop = Color(0xFF141A33),
            surfaceBottom = Color(0xFF0C1022),
            // Dulu cyan (5CE8FF) — kembar persis sama LAGOON, jadi susah dibedain pas
            // sama-sama kelihatan di dock. Sekarang biru-ungu (periwinkle), masih senada
            // sama border & accentAlt-nya yang memang family ungu/kristal.
            accent = Color(0xFF8DA3FF),
            accentAlt = Color(0xFFC993FF),
            border = Color(0xFF5A6BA8),
            particle = Color(0xFFB7C4FF),
            backdropTop = Color(0xFF080B18),
            backdropBottom = Color(0xFF14112B),
        )
        PixelBiome.HEARTH -> BiomeSpec(
            id = this,
            label = "HEARTH",
            skyTop = Color(0xFF07110D),
            skyMid = Color(0xFF0B1913),
            skyBottom = Color(0xFF102219),
            surfaceTop = Color(0xFF09140F),
            surfaceBottom = Color(0xFF050B08),
            // Dulu hijau (56F09A) — kembar sama WOODLAND dan nggak nyambung sama nama
            // "Hearth" (perapian). Sekarang oranye-ember hangat (sedikit ke merah biar beda
            // dari AUTUMN yang juga oranye), serasi sama accentAlt-nya yang emas.
            accent = Color(0xFFFF7A3D),
            accentAlt = Color(0xFFFFC857),
            border = Color(0xFF6B4F3A),
            particle = Color(0xFFFFAE70),
            backdropTop = Color(0xFF040A07),
            backdropBottom = Color(0xFF08140F),
        )
        PixelBiome.AUTUMN -> BiomeSpec(
            id = this,
            label = "AUTUMN",
            skyTop = Color(0xFF1F120C),
            skyMid = Color(0xFF2E1A11),
            skyBottom = Color(0xFF3A2215),
            surfaceTop = Color(0xFF24160F),
            surfaceBottom = Color(0xFF170E09),
            accent = Color(0xFFFFA03A),
            accentAlt = Color(0xFFFFD859),
            border = Color(0xFF8C5630),
            particle = Color(0xFFFFB85C),
            backdropTop = Color(0xFF120A07),
            backdropBottom = Color(0xFF21130C),
        )
        PixelBiome.SAKURA -> BiomeSpec(
            id = this,
            label = "SAKURA",
            skyTop = Color(0xFF1B1124),
            skyMid = Color(0xFF291834),
            skyBottom = Color(0xFF382040),
            surfaceTop = Color(0xFF21142B),
            surfaceBottom = Color(0xFF150D1C),
            accent = Color(0xFFFF9EC9),
            accentAlt = Color(0xFFFFE5B8),
            border = Color(0xFF8E4D6B),
            particle = Color(0xFFFFC2DE),
            backdropTop = Color(0xFF110A17),
            backdropBottom = Color(0xFF21122B),
        )
        PixelBiome.FORGE -> BiomeSpec(
            id = this,
            label = "FORGE",
            skyTop = Color(0xFF1B1416),
            skyMid = Color(0xFF2A1C1C),
            skyBottom = Color(0xFF3B221D),
            surfaceTop = Color(0xFF231819),
            surfaceBottom = Color(0xFF160E0F),
            accent = Color(0xFFFFB444),
            accentAlt = Color(0xFFFF6D4A),
            border = Color(0xFF8F5738),
            particle = Color(0xFFFF944D),
            backdropTop = Color(0xFF120C0D),
            backdropBottom = Color(0xFF261614),
        )
        PixelBiome.MARKET -> BiomeSpec(
            id = this,
            label = "MARKET",
            skyTop = Color(0xFF0D1E19),
            skyMid = Color(0xFF152D25),
            skyBottom = Color(0xFF223626),
            surfaceTop = Color(0xFF12261F),
            surfaceBottom = Color(0xFF0B1814),
            accent = Color(0xFFFFD859),
            accentAlt = Color(0xFF4BE38D),
            border = Color(0xFF8C6B32),
            particle = Color(0xFFFFE885),
            backdropTop = Color(0xFF08120F),
            backdropBottom = Color(0xFF13261D),
        )
    }

internal val LocalCurrentBiome = compositionLocalOf { PixelBiome.LAGOON }

internal fun biomeForNavKey(navKey: String): PixelBiome = when (navKey) {
    "host_0" -> PixelBiome.LAGOON
    "host_1" -> PixelBiome.WOODLAND
    "host_2" -> PixelBiome.CRYSTAL
    "host_3" -> PixelBiome.HEARTH
    "host_4", "host_profile", "studio_3", "listener_2" -> PixelBiome.SAKURA
    "host_settings" -> PixelBiome.AUTUMN
    "studio_0", "studio_1", "studio_2" -> PixelBiome.FORGE
    "listener_0", "listener_1" -> PixelBiome.MARKET
    else -> PixelBiome.WOODLAND
}

internal fun navOrderIndex(navKey: String): Int = when (navKey) {
    "host_0" -> 0
    "host_1" -> 1
    "host_2" -> 2
    "host_3" -> 3
    "host_4", "host_profile" -> 4
    "host_settings" -> 5
    "studio_0" -> 10
    "studio_1" -> 11
    "studio_2" -> 12
    "studio_3" -> 13
    "listener_0" -> 20
    "listener_1" -> 21
    "listener_2" -> 22
    else -> 0
}

@Composable
internal fun rememberIsLandscapeLayout(): Boolean {
    val cfg = LocalConfiguration.current
    return cfg.orientation == Configuration.ORIENTATION_LANDSCAPE || cfg.screenWidthDp >= 600
}

/**
 * Bundle lengkap seluruh 10 PNG Texture Atlas 4x2 (FilterQuality.None)
 * agar tidak pernah dialokasi ulang saat perpindahan halaman.
 */
internal class BiomeAtlasBundle(
    woodland: ImageBitmap,
    sakura: ImageBitmap,
    crystal: ImageBitmap,
    amber: ImageBitmap,
    dockIcons: ImageBitmap,
    ui: ImageBitmap,
    flora: ImageBitmap,
    aquatic: ImageBitmap,
    icons: ImageBitmap,
) {
    private fun slice(atlas: ImageBitmap, col: Int, row: Int): BitmapPainter {
        val cw = atlas.width / 4
        val ch = atlas.height / 2
        return BitmapPainter(
            image = atlas,
            srcOffset = IntOffset(col * cw, row * ch),
            srcSize = IntSize(cw, ch),
            filterQuality = FilterQuality.None,
        )
    }

    // Woodland (biome_woodland_atlas.png)
    val twigOverhangA = slice(woodland, 0, 0)
    val twigOverhangB = slice(woodland, 1, 0)
    val barkTileV = slice(woodland, 2, 0)
    val plankTurf = slice(woodland, 3, 0)
    val acornLantern = slice(woodland, 0, 1)
    val leafPile = slice(woodland, 1, 1)
    val fireflyOrb = slice(woodland, 2, 1)
    val woodRoot = slice(woodland, 3, 1)

    // Sakura (biome_sakura_atlas.png)
    val sakuraBranchA = slice(sakura, 0, 0)
    val sakuraBranchB = slice(sakura, 1, 0)
    val toriiBeam = slice(sakura, 2, 0)
    val stonePath = slice(sakura, 3, 0)
    val paperLantern = slice(sakura, 0, 1)
    val bonsaiTree = slice(sakura, 1, 1)
    val sakuraPetal = slice(sakura, 2, 1)
    val moonGlow = slice(sakura, 3, 1)

    // Crystal (biome_crystal_atlas.png)
    val stalactiteA = slice(crystal, 0, 0)
    val glowVineCyan = slice(crystal, 1, 0)
    val slateTile = slice(crystal, 2, 0)
    val railPlank = slice(crystal, 3, 0)
    val crystalCyan = slice(crystal, 0, 1)
    val crystalViolet = slice(crystal, 1, 1)
    val signalSpore = slice(crystal, 2, 1)
    val runeAntenna = slice(crystal, 3, 1)

    // Amber / Autumn / Forge / Market (biome_amber_atlas.png)
    val autumnBranch = slice(amber, 0, 0)
    val garlandLights = slice(amber, 1, 0)
    val cedarPlank = slice(amber, 2, 0)
    val forgeStone = slice(amber, 3, 0)
    val campfire = slice(amber, 0, 1)
    val goldenChest = slice(amber, 1, 1)
    val mapleLeaf = slice(amber, 2, 1)
    val emberSpark = slice(amber, 3, 1)

    // Dock Pixel Icons (dock_icons_atlas.png)
    val dockHost = slice(dockIcons, 0, 0)
    val dockSite = slice(dockIcons, 1, 0)
    val dockNet = slice(dockIcons, 2, 0)
    val dockShell = slice(dockIcons, 3, 0)
    val dockProfile = slice(dockIcons, 0, 1)
    val dockStudio = slice(dockIcons, 1, 1)
    val dockListener = slice(dockIcons, 2, 1)
    val dockSettings = slice(dockIcons, 3, 1)

    // UI Twig Ornaments (woodland_ui_atlas.png)
    val twigCornerTL = slice(ui, 0, 0)
    val twigCornerTR = slice(ui, 1, 0)
    val twigCornerBL = slice(ui, 2, 0)
    val twigCornerBR = slice(ui, 3, 0)
    val twigDivider = slice(ui, 0, 1)
    val leafSprout = slice(ui, 1, 1)
    val waxSealGold = slice(ui, 2, 1)
    val woodSignCap = slice(ui, 3, 1)

    // Extra shared Flora/Aquatic/RPG Icons
    val vineLongA = slice(flora, 0, 0)
    val vineLongB = slice(flora, 1, 0)
    val vineShort = slice(flora, 2, 0)
    val mossTurfTile = slice(flora, 3, 0)
    val glowFlower = slice(flora, 2, 1)
    val fernBush = slice(flora, 1, 1)
    val waterWaveTile = slice(aquatic, 1, 0)
    val iconLantern = slice(icons, 2, 1)
    val iconScroll = slice(icons, 3, 1)
}

@Composable
internal fun rememberBiomeAtlasBundle(): BiomeAtlasBundle {
    val res = LocalContext.current.resources
    return remember(res) {
        BiomeAtlasBundle(
            woodland = ImageBitmap.imageResource(res, R.drawable.biome_woodland_atlas),
            sakura = ImageBitmap.imageResource(res, R.drawable.biome_sakura_atlas),
            crystal = ImageBitmap.imageResource(res, R.drawable.biome_crystal_atlas),
            amber = ImageBitmap.imageResource(res, R.drawable.biome_amber_atlas),
            dockIcons = ImageBitmap.imageResource(res, R.drawable.dock_icons_atlas),
            ui = ImageBitmap.imageResource(res, R.drawable.woodland_ui_atlas),
            flora = ImageBitmap.imageResource(res, R.drawable.landscape_flora_atlas),
            aquatic = ImageBitmap.imageResource(res, R.drawable.landscape_aquatic_atlas),
            icons = ImageBitmap.imageResource(res, R.drawable.landscape_icons_atlas),
        )
    }
}

@Composable
internal fun DockPixelIcon(
    kind: DockIconKind,
    modifier: Modifier = Modifier.size(22.dp),
    alpha: Float = 1f,
) {
    val a = rememberBiomeAtlasBundle()
    val painter = when (kind) {
        DockIconKind.HOST -> a.dockHost
        DockIconKind.SITE -> a.dockSite
        DockIconKind.NET -> a.dockNet
        DockIconKind.SHELL -> a.dockShell
        DockIconKind.PROFILE -> a.dockProfile
        DockIconKind.STUDIO -> a.dockStudio
        DockIconKind.LISTENER -> a.dockListener
        DockIconKind.SETTINGS -> a.dockSettings
    }
    Image(
        painter = painter,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.alpha(alpha),
    )
}

/**
 * Latar belakang dinamis halus yang berubah warna & partikel pixel mengikuti biome halaman aktif!
 */
@Composable
internal fun BiomeAmbientBackdrop(
    biome: PixelBiome,
    modifier: Modifier = Modifier,
) {
    val spec = biome.spec
    val topCol by animateColorAsState(spec.backdropTop, tween(520, easing = FastOutSlowInEasing), label = "biomeTop")
    val botCol by animateColorAsState(spec.backdropBottom, tween(520, easing = FastOutSlowInEasing), label = "biomeBot")
    val particleCol by animateColorAsState(spec.particle, tween(520), label = "biomePart")
    val accentCol by animateColorAsState(spec.accent, tween(520), label = "biomeAcc")

    val loop = rememberInfiniteTransition(label = "ambientParticles")
    val t by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing)),
        label = "ambientT",
    )

    val seeds = remember {
        listOf(
            Triple(0.08f, 0.14f, 0.7f),
            Triple(0.22f, 0.62f, 1.0f),
            Triple(0.35f, 0.30f, 0.5f),
            Triple(0.51f, 0.78f, 0.9f),
            Triple(0.64f, 0.18f, 0.8f),
            Triple(0.77f, 0.52f, 1.1f),
            Triple(0.89f, 0.25f, 0.6f),
            Triple(0.15f, 0.86f, 0.9f),
            Triple(0.46f, 0.48f, 0.65f),
            Triple(0.82f, 0.80f, 0.85f),
            Triple(0.29f, 0.08f, 0.55f),
            Triple(0.71f, 0.91f, 0.75f),
        )
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(topCol, botCol))),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Subtle pixel dot grid
            val step = 34.dp.toPx()
            val dotColor = accentCol.copy(alpha = 0.045f)
            val cols = (w / step).toInt() + 1
            val rows = (h / step).toInt() + 1
            for (r in 0..rows) {
                for (c in 0..cols) {
                    drawRect(
                        color = dotColor,
                        topLeft = Offset(c * step, r * step),
                        size = Size(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
            }
            // Floating pixel biome particles (fireflies / petals / spores / embers)
            val fallMode = biome == PixelBiome.SAKURA || biome == PixelBiome.AUTUMN
            seeds.forEachIndexed { i, (sx, sy, speed) ->
                val phase = (t * speed + i * 0.17f) % 1f
                val driftX = sin((phase * 2 * PI + i).toDouble()).toFloat() * 16.dp.toPx()
                val px = (w * sx + driftX + w) % w
                val py = if (fallMode) {
                    ((sy + phase) % 1f) * h
                } else {
                    ((sy - phase * 0.45f) + 1f) % 1f * h
                }
                val glowAlpha = 0.18f + 0.34f * abs(sin((phase * 2 * PI + i * 0.8).toDouble()).toFloat())
                val sz = if (i % 3 == 0) 4.dp.toPx() else 2.5.dp.toPx()
                drawRect(
                    color = particleCol.copy(alpha = glowAlpha * 0.38f),
                    topLeft = Offset(px - sz, py - sz),
                    size = Size(sz * 3f, sz * 3f),
                )
                drawRect(
                    color = particleCol.copy(alpha = glowAlpha),
                    topLeft = Offset(px, py),
                    size = Size(sz, sz),
                )
            }
        }
    }
}

/**
 * Ornamen ranting kayu sudut panel dari `woodland_ui_atlas.png`.
 *
 * PENTING: pakai `matchParentSize()`, BUKAN `fillMaxSize()`. Komponen ini selalu
 * dipanggil sebagai child terakhir di dalam sebuah Box bersama elemen lain (Row,
 * dsb). `fillMaxSize()` meminta ruang maksimum yang tersedia dari constraint
 * parent (yang di beberapa pemanggil seperti NavigationDock.kt tidak dibatasi
 * tingginya), sehingga Box pembungkusnya ikut melar mengisi sisa layar dan
 * elemen lain yang ikut jadi anak Box tersebut (border, background) terdorong
 * ukurannya mengikuti tinggi itu. `matchParentSize()` mengambil ukuran yang
 * SUDAH ditentukan oleh sibling lain di Box yang sama, tanpa ikut memperbesarnya.
 */
@Composable
internal fun BoxScope.WoodlandCornerFrame(modifier: Modifier = Modifier, cornerSize: Dp = 18.dp) {
    val a = rememberBiomeAtlasBundle()
    Box(modifier.matchParentSize()) {
        Image(a.twigCornerTL, null, contentScale = ContentScale.Fit, modifier = Modifier.size(cornerSize).align(Alignment.TopStart))
        Image(a.twigCornerTR, null, contentScale = ContentScale.Fit, modifier = Modifier.size(cornerSize).align(Alignment.TopEnd))
        Image(a.twigCornerBL, null, contentScale = ContentScale.Fit, modifier = Modifier.size(cornerSize).align(Alignment.BottomStart))
        Image(a.twigCornerBR, null, contentScale = ContentScale.Fit, modifier = Modifier.size(cornerSize).align(Alignment.BottomEnd))
    }
}

/**
 * Pembatas horizontal ranting kayu seamless dari `woodland_ui_atlas.png`.
 */
@Composable
internal fun BiomeTwigDivider(modifier: Modifier = Modifier) {
    val a = rememberBiomeAtlasBundle()
    BoxWithConstraints(modifier.fillMaxWidth().height(12.dp)) {
        val count = (maxWidth.value / 32f).toInt().coerceAtLeast(4)
        Row(Modifier.fillMaxSize()) {
            repeat(count) {
                Image(
                    painter = a.twigDivider,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

/**
 * Dekorasi panel adaptif sesuai BIOME halaman — tidak monoton!
 * Setiap biome memakai aset PNG texture atlas berbeda (twig/bark, sakura, crystal, autumn/forge/market, lagoon, hearth).
 */
@Composable
internal fun BiomeDecorBackdrop(
    biome: PixelBiome,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val a = rememberBiomeAtlasBundle()
    val loop = rememberInfiniteTransition(label = "biomeDecor_${biome.name}")
    val sway by loop.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4600, easing = LinearEasing)),
        label = "sway",
    )

    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight

        // 1) Top tiled rim per biome
        val topTile = when (biome) {
            PixelBiome.LAGOON -> a.mossTurfTile
            PixelBiome.WOODLAND -> a.plankTurf
            PixelBiome.CRYSTAL -> a.slateTile
            PixelBiome.HEARTH -> a.plankTurf
            PixelBiome.AUTUMN, PixelBiome.FORGE, PixelBiome.MARKET -> a.cedarPlank
            PixelBiome.SAKURA -> a.toriiBeam
        }
        Row(Modifier.fillMaxWidth().height(10.dp).align(Alignment.TopCenter)) {
            val tiles = (w.value / 32f).toInt().coerceAtLeast(4)
            repeat(tiles) {
                Image(topTile, null, contentScale = ContentScale.FillBounds, modifier = Modifier.weight(1f).fillMaxHeight().alpha(0.85f))
            }
        }

        // 2) Left & right vertical accents
        val sideAlpha = if (biome == PixelBiome.HEARTH) 0.35f else 0.72f
        Image(a.barkTileV, null, contentScale = ContentScale.FillBounds, modifier = Modifier.width(5.dp).fillMaxHeight().align(Alignment.CenterStart).alpha(sideAlpha))
        Image(a.barkTileV, null, contentScale = ContentScale.FillBounds, modifier = Modifier.width(5.dp).fillMaxHeight().align(Alignment.CenterEnd).alpha(sideAlpha))

        // 3) Biome-specific hanging & floor props
        when (biome) {
            PixelBiome.WOODLAND -> {
                Image(
                    a.twigOverhangA, null, contentScale = ContentScale.Fit,
                    modifier = Modifier.size(44.dp).align(Alignment.TopStart).offset(x = 4.dp, y = 2.dp)
                        .graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); rotationZ = sin(sway) * 2.5f },
                )
                Image(
                    a.twigOverhangB, null, contentScale = ContentScale.Fit,
                    modifier = Modifier.size(42.dp).align(Alignment.TopEnd).offset(x = (-4).dp, y = 2.dp)
                        .graphicsLayer { transformOrigin = TransformOrigin(1f, 0f); rotationZ = -sin(sway + 1f) * 2.5f },
                )
                Image(
                    a.acornLantern, null, contentScale = ContentScale.Fit,
                    modifier = Modifier.size(22.dp).align(Alignment.TopEnd).offset(x = (-36).dp, y = 6.dp)
                        .graphicsLayer { transformOrigin = TransformOrigin(0.5f, 0f); rotationZ = sin(sway * 1.2f) * 6f },
                )
                Image(a.leafPile, null, contentScale = ContentScale.Fit, modifier = Modifier.size(26.dp).align(Alignment.BottomEnd).offset(x = (-10).dp, y = (-2).dp).alpha(0.85f))
                Image(a.woodRoot, null, contentScale = ContentScale.Fit, modifier = Modifier.size(24.dp).align(Alignment.BottomStart).offset(x = 8.dp, y = (-2).dp).alpha(0.75f))
            }
            PixelBiome.SAKURA -> {
                Image(
                    a.sakuraBranchA, null, contentScale = ContentScale.Fit,
                    modifier = Modifier.size(48.dp).align(Alignment.TopStart).offset(x = 2.dp, y = 1.dp)
                        .graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); rotationZ = sin(sway) * 2f },
                )
                Image(
                    a.sakuraBranchB, null, contentScale = ContentScale.Fit,
                    modifier = Modifier.size(46.dp).align(Alignment.TopEnd).offset(x = (-2).dp, y = 1.dp)
                        .graphicsLayer { transformOrigin = TransformOrigin(1f, 0f); rotationZ = -sin(sway + 0.8f) * 2f },
                )
                Image(
                    a.paperLantern, null, contentScale = ContentScale.Fit,
                    modifier = Modifier.size(24.dp).align(Alignment.TopEnd).offset(x = (-42).dp, y = 8.dp)
                        .graphicsLayer { transformOrigin = TransformOrigin(0.5f, 0f); rotationZ = sin(sway * 1.1f) * 5f },
                )
                Image(a.bonsaiTree, null, contentScale = ContentScale.Fit, modifier = Modifier.size(30.dp).align(Alignment.BottomEnd).offset(x = (-10).dp, y = (-2).dp).alpha(0.82f))
                Image(a.moonGlow, null, contentScale = ContentScale.Fit, modifier = Modifier.size(22.dp).align(Alignment.TopCenter).offset(y = 10.dp).alpha(0.55f))
            }
            PixelBiome.CRYSTAL -> {
                listOf(0.08f, 0.42f, 0.78f).forEachIndexed { i, xf ->
                    Image(
                        a.stalactiteA, null, contentScale = ContentScale.Fit,
                        modifier = Modifier.size(26.dp).align(Alignment.TopStart).offset(x = w * xf, y = 2.dp).alpha(0.78f),
                    )
                    if (i % 2 == 0) {
                        Image(
                            a.glowVineCyan, null, contentScale = ContentScale.Fit,
                            modifier = Modifier.size(20.dp).align(Alignment.TopStart).offset(x = w * (xf + 0.14f), y = 4.dp)
                                .graphicsLayer { transformOrigin = TransformOrigin(0.5f, 0f); rotationZ = sin(sway + i) * 5f },
                        )
                    }
                }
                Image(a.crystalCyan, null, contentScale = ContentScale.Fit, modifier = Modifier.size(26.dp).align(Alignment.BottomStart).offset(x = 10.dp, y = (-2).dp).alpha(0.85f))
                Image(a.crystalViolet, null, contentScale = ContentScale.Fit, modifier = Modifier.size(26.dp).align(Alignment.BottomEnd).offset(x = (-10).dp, y = (-2).dp).alpha(0.85f))
            }
            PixelBiome.AUTUMN -> {
                Image(a.autumnBranch, null, contentScale = ContentScale.Fit, modifier = Modifier.size(44.dp).align(Alignment.TopStart).offset(x = 4.dp, y = 2.dp))
                Image(a.garlandLights, null, contentScale = ContentScale.Fit, modifier = Modifier.width(66.dp).height(24.dp).align(Alignment.TopEnd).offset(x = (-6).dp, y = 4.dp).alpha(0.9f))
                Image(a.mapleLeaf, null, contentScale = ContentScale.Fit, modifier = Modifier.size(18.dp).align(Alignment.BottomStart).offset(x = 12.dp, y = (-4).dp).alpha(0.8f))
                Image(a.campfire, null, contentScale = ContentScale.Fit, modifier = Modifier.size(26.dp).align(Alignment.BottomEnd).offset(x = (-10).dp, y = (-2).dp).alpha(0.85f))
            }
            PixelBiome.FORGE -> {
                Image(a.garlandLights, null, contentScale = ContentScale.Fit, modifier = Modifier.width(64.dp).height(24.dp).align(Alignment.TopStart).offset(x = 6.dp, y = 4.dp).alpha(0.85f))
                Image(a.autumnBranch, null, contentScale = ContentScale.Fit, modifier = Modifier.size(42.dp).align(Alignment.TopEnd).offset(x = (-4).dp, y = 2.dp).graphicsLayer { scaleX = -1f })
                Image(a.campfire, null, contentScale = ContentScale.Fit, modifier = Modifier.size(26.dp).align(Alignment.BottomStart).offset(x = 10.dp, y = (-2).dp).alpha(0.82f))
                Image(a.emberSpark, null, contentScale = ContentScale.Fit, modifier = Modifier.size(18.dp).align(Alignment.BottomEnd).offset(x = (-14).dp, y = (-6).dp).alpha(0.5f + 0.4f * abs(sin(sway * 1.4f))))
            }
            PixelBiome.MARKET -> {
                Image(a.garlandLights, null, contentScale = ContentScale.Fit, modifier = Modifier.width(70.dp).height(24.dp).align(Alignment.TopStart).offset(x = 4.dp, y = 4.dp).alpha(0.9f))
                Image(a.acornLantern, null, contentScale = ContentScale.Fit, modifier = Modifier.size(22.dp).align(Alignment.TopEnd).offset(x = (-14).dp, y = 6.dp).graphicsLayer { transformOrigin = TransformOrigin(0.5f, 0f); rotationZ = sin(sway) * 5f })
                Image(a.goldenChest, null, contentScale = ContentScale.Fit, modifier = Modifier.size(26.dp).align(Alignment.BottomEnd).offset(x = (-10).dp, y = (-2).dp).alpha(0.85f))
                Image(a.leafPile, null, contentScale = ContentScale.Fit, modifier = Modifier.size(22.dp).align(Alignment.BottomStart).offset(x = 10.dp, y = (-2).dp).alpha(0.75f))
            }
            PixelBiome.HEARTH -> {
                Image(a.twigOverhangA, null, contentScale = ContentScale.Fit, modifier = Modifier.size(34.dp).align(Alignment.TopStart).offset(x = 4.dp, y = 2.dp).alpha(0.55f))
                Image(a.emberSpark, null, contentScale = ContentScale.Fit, modifier = Modifier.size(14.dp).align(Alignment.TopEnd).offset(x = (-14).dp, y = 8.dp).alpha(0.35f + 0.35f * abs(sin(sway))))
            }
            PixelBiome.LAGOON -> {
                Image(a.vineLongA, null, contentScale = ContentScale.Fit, modifier = Modifier.size(24.dp).align(Alignment.TopStart).offset(x = 10.dp, y = 4.dp).graphicsLayer { transformOrigin = TransformOrigin(0.5f, 0f); rotationZ = sin(sway) * 6f })
                Image(a.vineShort, null, contentScale = ContentScale.Fit, modifier = Modifier.size(18.dp).align(Alignment.TopEnd).offset(x = (-14).dp, y = 4.dp).graphicsLayer { transformOrigin = TransformOrigin(0.5f, 0f); rotationZ = -sin(sway + 1f) * 6f })
                Image(a.glowFlower, null, contentScale = ContentScale.Fit, modifier = Modifier.size(24.dp).align(Alignment.BottomEnd).offset(x = (-10).dp, y = (-2).dp).alpha(0.85f))
            }
        }

        // 4) Bottom highlight & top accent line
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(accent.copy(alpha = 0.85f))
                .align(Alignment.TopCenter),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(accent.copy(alpha = 0.22f))
                .align(Alignment.BottomCenter),
        )

        // 5) Crisp twig corner brackets on tall-enough panels
        if (h >= 72.dp && w >= 160.dp) {
            WoodlandCornerFrame(cornerSize = 14.dp, modifier = Modifier.alpha(0.82f))
        }
    }
}

/**
 * Header banner tematik per biome — kompak, animasi halus, dan sangat rapi di Portrait maupun Landscape!
 */
@Composable
internal fun BiomeBannerHeader(
    biome: PixelBiome,
    kicker: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val spec = biome.spec
    val isWide = rememberIsLandscapeLayout()
    val a = rememberBiomeAtlasBundle()
    val companionPainter = when (biome) {
        PixelBiome.WOODLAND -> a.acornLantern
        PixelBiome.CRYSTAL -> a.runeAntenna
        PixelBiome.SAKURA -> a.bonsaiTree
        PixelBiome.AUTUMN -> a.campfire
        PixelBiome.FORGE -> a.dockStudio
        PixelBiome.MARKET -> a.goldenChest
        PixelBiome.HEARTH -> a.iconScroll
        PixelBiome.LAGOON -> a.glowFlower
    }

    Box(
        modifier
            .fillMaxWidth()
            .padding(end = 4.dp, bottom = 4.dp)
            .drawBehind {
                val d = 4.dp.toPx()
                drawRect(Shadow.copy(alpha = 0.88f), topLeft = Offset(d, d), size = size)
            }
            .clip(RectangleShape)
            .background(Brush.horizontalGradient(listOf(spec.skyTop, spec.skyMid, spec.skyBottom)))
            .border(1.5.dp, spec.border.copy(alpha = 0.9f), RectangleShape),
    ) {
        BiomeDecorBackdrop(biome = biome, accent = spec.accent, modifier = Modifier.matchParentSize())

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isWide) 18.dp else 14.dp, vertical = if (isWide) 14.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(if (isWide) 44.dp else 40.dp)
                    .clip(RectangleShape)
                    .background(spec.surfaceBottom.copy(alpha = 0.86f))
                    .border(1.5.dp, spec.accent.copy(alpha = 0.78f), RectangleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = companionPainter,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(if (isWide) 30.dp else 28.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Image(a.leafSprout, null, contentScale = ContentScale.Fit, modifier = Modifier.size(12.dp))
                    Text(
                        "${spec.label} • ${kicker.uppercase()}",
                        fontFamily = Mono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.1.sp,
                        color = spec.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    title,
                    fontSize = if (isWide) 20.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Text1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    color = Text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (trailing != null) trailing()
        }
    }
}

/**
 * Panel biome yang dapat dipakai di halaman mana pun — otomatis memadukan bingkai kayu & dekorasi biome!
 */
@Composable
internal fun BiomePanel(
    biome: PixelBiome,
    title: String,
    modifier: Modifier = Modifier,
    accentOverride: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spec = biome.spec
    val accent = accentOverride ?: spec.accent
    Box(
        modifier
            .fillMaxWidth()
            .padding(end = 4.dp, bottom = 4.dp)
            .drawBehind {
                val d = 4.dp.toPx()
                drawRect(Shadow.copy(alpha = 0.88f), topLeft = Offset(d, d), size = size)
            }
            .clip(RectangleShape)
            .background(Brush.verticalGradient(listOf(spec.surfaceTop, spec.surfaceBottom)))
            .border(1.5.dp, spec.border.copy(alpha = 0.88f), RectangleShape),
    ) {
        BiomeDecorBackdrop(biome = biome, accent = accent, modifier = Modifier.matchParentSize())

        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 20.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).background(accent))
                Text(
                    title.uppercase(),
                    fontFamily = Mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.3.sp,
                    color = accent,
                )
            }
            BiomeTwigDivider()
            content()
        }
    }
}
