package id.fr3velora

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Palet Pixel Game Aquatic Landscape
internal object LandscapePalette {
    val SkyTop = Color(0xFF061622)
    val SkyMid = Color(0xFF092536)
    val SkyBottom = Color(0xFF0D354A)

    val GrassBright = Color(0xFF4BE374)
    val GrassMid = Color(0xFF28A74E)
    val GrassDark = Color(0xFF145E30)
    val BlossomGold = Color(0xFFFFD859)

    val StoneLight = Color(0xFF42516E)
    val StoneDark = Color(0xFF101D29)

    val WaterTop = Color(0xFF3AE8FF)
    val WaterDeep = Color(0xFF0B4466)
    val WhiteSand = Color(0xFFEAE2CC)
}

internal enum class PixelGameIconKind {
    DEVICE,
    APP_CORE,
    CLOUD_PORTAL,
    COMPASS_MAP,
    SWORD_POWER,
    DUNGEON_SERVER,
}

/**
 * Atlas PNG 4x2 (FilterQuality.None) — sistem yang sama persis seperti MascotAtlasParts di PixelAnimeMascot.kt:
 *  - landscape_flora_atlas.png   (dedaunan bergantung, lumut/rumput, batu dungeon, pakis, bunga, air kolam)
 *  - landscape_axolotl_atlas.png (kepala open/blink, insang kiri/kanan, badan, ekor, gelembung, kunang-kunang)
 *  - landscape_icons_atlas.png   (ikon game pixel-art)
 *  - landscape_aquatic_atlas.png (pasir putih, gelombang air bergerak, cahaya, rumput laut, ikan berenang, koral)
 */
private class LandscapeAtlasParts(
    floraAtlas: ImageBitmap,
    axolotlAtlas: ImageBitmap,
    iconsAtlas: ImageBitmap,
    aquaticAtlas: ImageBitmap,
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

    // Flora & Landscape tiles (landscape_flora_atlas.png)
    val vineLongA = slice(floraAtlas, 0, 0)
    val vineLongB = slice(floraAtlas, 1, 0)
    val vineShort = slice(floraAtlas, 2, 0)
    val mossTurfTile = slice(floraAtlas, 3, 0)
    val stoneBrickTile = slice(floraAtlas, 0, 1)
    val fernBush = slice(floraAtlas, 1, 1)
    val glowFlower = slice(floraAtlas, 2, 1)
    val waterPondTile = slice(floraAtlas, 3, 1)

    // Articulated Axolotl / Excellot parts (landscape_axolotl_atlas.png)
    val axoHeadOpen = slice(axolotlAtlas, 0, 0)
    val axoHeadBlink = slice(axolotlAtlas, 1, 0)
    val axoGillsLeft = slice(axolotlAtlas, 2, 0)
    val axoGillsRight = slice(axolotlAtlas, 3, 0)
    val axoTorso = slice(axolotlAtlas, 0, 1)
    val axoTail = slice(axolotlAtlas, 1, 1)
    val axoBubbleFx = slice(axolotlAtlas, 2, 1)
    val axoFireflyFx = slice(axolotlAtlas, 3, 1)

    // Game Pixel Icons (landscape_icons_atlas.png)
    val iconDevice = slice(iconsAtlas, 0, 0)
    val iconAppCore = slice(iconsAtlas, 1, 0)
    val iconCloudPortal = slice(iconsAtlas, 2, 0)
    val iconCompassMap = slice(iconsAtlas, 3, 0)
    val iconDungeonServer = slice(iconsAtlas, 0, 1)
    val iconSwordPower = slice(iconsAtlas, 1, 1)

    // Aquatic World & Creatures (landscape_aquatic_atlas.png)
    val whiteSandTile = slice(aquaticAtlas, 0, 0)
    val waterWaveTile = slice(aquaticAtlas, 1, 0)
    val lightRayBeam = slice(aquaticAtlas, 2, 0)
    val seagrassKelp = slice(aquaticAtlas, 3, 0)
    val fishClown = slice(aquaticAtlas, 0, 1)
    val fishBlue = slice(aquaticAtlas, 1, 1)
    val coralCluster = slice(aquaticAtlas, 2, 1)
    val waterCaustic = slice(aquaticAtlas, 3, 1)
}

@Composable
private fun rememberLandscapeAtlasParts(): LandscapeAtlasParts {
    val res = LocalContext.current.resources
    return remember(res) {
        LandscapeAtlasParts(
            floraAtlas = ImageBitmap.imageResource(res, R.drawable.landscape_flora_atlas),
            axolotlAtlas = ImageBitmap.imageResource(res, R.drawable.landscape_axolotl_atlas),
            iconsAtlas = ImageBitmap.imageResource(res, R.drawable.landscape_icons_atlas),
            aquaticAtlas = ImageBitmap.imageResource(res, R.drawable.landscape_aquatic_atlas),
        )
    }
}

/**
 * Ikon game pixel-art dari PNG texture atlas `landscape_icons_atlas.png` (FilterQuality.None).
 */
@Composable
internal fun PixelGameIcon(
    kind: PixelGameIconKind,
    @Suppress("UNUSED_PARAMETER") tint: Color,
    modifier: Modifier = Modifier.size(26.dp),
) {
    val parts = rememberLandscapeAtlasParts()
    val painter = when (kind) {
        PixelGameIconKind.DEVICE -> parts.iconDevice
        PixelGameIconKind.APP_CORE -> parts.iconAppCore
        PixelGameIconKind.CLOUD_PORTAL -> parts.iconCloudPortal
        PixelGameIconKind.COMPASS_MAP -> parts.iconCompassMap
        PixelGameIconKind.DUNGEON_SERVER -> parts.iconDungeonServer
        PixelGameIconKind.SWORD_POWER -> parts.iconSwordPower
    }
    Image(
        painter = painter,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}

/**
 * Lapisan dekorasi Landscape Berair dari 4 PNG Texture Atlas:
 * - Berkas cahaya bawah air (`lightRayBeam`) berkilau dari atas
 * - Gelombang air bergerak (`waterWaveTile`) & kaustik cahaya (`waterCaustic`)
 * - Pasir putih (`whiteSandTile`) di dasar dengan rumput laut (`seagrassKelp`) & koral (`coralCluster`)
 * - Ikan pixel (`fishClown` & `fishBlue`) berenang bolak-balik di dalam air
 * - Tepian rumput/lumut atas (`mossTurfTile`) & dedaunan bergantung (`vineLongA/B`, `vineShort`) bergoyang
 * - Bingkai batu dungeon (`stoneBrickTile`) di sisi kiri & kanan
 */
@Composable
internal fun LandscapeAtlasBackdrop(
    accent: Color,
    showFish: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val parts = rememberLandscapeAtlasParts()
    val transition = rememberInfiniteTransition(label = "aquaticLandscape")
    val sway by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
        label = "vineSway",
    )
    val waterFlow by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing)),
        label = "waterFlow",
    )
    val swimLoop by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(9600, easing = LinearEasing)),
        label = "fishSwim",
    )

    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight

        // 1) Berkas cahaya bawah air (sunbeams) dari atas
        listOf(0.12f, 0.44f, 0.72f).forEachIndexed { idx, xFrac ->
            val rayAlpha = 0.25f + 0.22f * abs(sin(sway * 0.7f + idx * 1.1f))
            Image(
                painter = parts.lightRayBeam,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .width(68.dp)
                    .fillMaxHeight()
                    .offset(x = w * xFrac)
                    .alpha(rayAlpha),
            )
        }

        // 2) Kaustik cahaya & gelembung air melayang
        listOf(0.20f to 0.38f, 0.56f to 0.28f, 0.80f to 0.50f).forEachIndexed { idx, (cx, cy) ->
            val ang = (waterFlow * 2 * PI + idx * 1.8).toFloat()
            val dy = sin(ang) * 4f
            val a = 0.30f + 0.35f * abs(cos(ang))
            Image(
                painter = parts.waterCaustic,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(22.dp)
                    .offset(x = w * cx, y = h * cy + dy.dp)
                    .alpha(a),
            )
        }

        // 3) Lapisan air bergerak di bagian bawah
        val waveShift = ((waterFlow * 24f) - 12f).dp
        Row(
            Modifier
                .fillMaxWidth()
                .height(26.dp)
                .align(Alignment.BottomCenter)
                .offset(x = waveShift, y = (-8).dp)
                .alpha(0.65f),
        ) {
            val tileCount = (w.value / 28f).toInt().coerceAtLeast(6) + 2
            repeat(tileCount) {
                Image(
                    painter = parts.waterWaveTile,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }

        // 4) Pasir putih di dasar landscape
        Row(
            Modifier
                .fillMaxWidth()
                .height(14.dp)
                .align(Alignment.BottomCenter),
        ) {
            val tileCount = (w.value / 26f).toInt().coerceAtLeast(5)
            repeat(tileCount) {
                Image(
                    painter = parts.whiteSandTile,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }

        // 5) Rumput laut (seagrass) bergoyang & koral di atas pasir putih
        val kelpSpecs = listOf(0.05f to 28.dp, 0.24f to 24.dp, 0.88f to 26.dp)
        kelpSpecs.forEachIndexed { idx, (kFrac, kSize) ->
            val rot = sin(sway + idx * 1.4f) * 6f
            Image(
                painter = parts.seagrassKelp,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(kSize)
                    .align(Alignment.BottomStart)
                    .offset(x = w * kFrac, y = (-8).dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        rotationZ = rot
                    }
                    .alpha(0.85f),
            )
        }
        Image(
            painter = parts.coralCluster,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(22.dp)
                .align(Alignment.BottomEnd)
                .offset(x = (-10).dp, y = (-9).dp)
                .alpha(0.88f),
        )

        // 6) Makhluk hidup dalam air: ikan berenang bolak-balik
        if (showFish) {
            // Ikan 1 (Clownfish) berenang di lapisan bawah-tengah
            val fish1Norm = (sin(swimLoop) + 1f) / 2f
            val fish1Dir = if (cos(swimLoop) >= 0f) 1f else -1f
            val fish1X = w * (0.08f + 0.72f * fish1Norm)
            val fish1Y = sin(swimLoop * 3f) * 3f
            Image(
                painter = parts.fishClown,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = fish1X, y = (-18).dp + fish1Y.dp)
                    .graphicsLayer { scaleX = fish1Dir }
                    .alpha(0.92f),
            )

            // Ikan 2 (Blue Tropical Fish) berenang berlawanan arah sedikit lebih tinggi
            val fish2Norm = (sin(swimLoop + PI.toFloat() * 0.75f) + 1f) / 2f
            val fish2Dir = if (cos(swimLoop + PI.toFloat() * 0.75f) >= 0f) 1f else -1f
            val fish2X = w * (0.10f + 0.70f * fish2Norm)
            val fish2Y = cos(swimLoop * 2.5f) * 3.5f
            Image(
                painter = parts.fishBlue,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(18.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = fish2X, y = (-32).dp + fish2Y.dp)
                    .graphicsLayer { scaleX = fish2Dir }
                    .alpha(0.86f),
            )
        }

        // 7) Bingkai batu dungeon di sisi kiri & kanan
        Image(
            painter = parts.stoneBrickTile,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.width(5.dp).fillMaxHeight().align(Alignment.CenterStart),
        )
        Image(
            painter = parts.stoneBrickTile,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.width(5.dp).fillMaxHeight().align(Alignment.CenterEnd),
        )

        // 8) Tepian rumput/lumut di atas + dedaunan bergantung bergoyang
        Row(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .align(Alignment.TopCenter),
        ) {
            val tileCount = (w.value / 26f).toInt().coerceAtLeast(4)
            repeat(tileCount) {
                Image(
                    painter = parts.mossTurfTile,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }

        val vineSpecs = listOf(
            Triple(0.05f, parts.vineLongA, 24.dp),
            Triple(0.18f, parts.vineShort, 17.dp),
            Triple(0.35f, parts.vineLongB, 25.dp),
            Triple(0.55f, parts.vineShort, 16.dp),
            Triple(0.73f, parts.vineLongA, 22.dp),
            Triple(0.88f, parts.vineShort, 18.dp),
        )
        vineSpecs.forEachIndexed { idx, (xFrac, painter, vSize) ->
            val rot = sin(sway + idx * 0.9f) * 7.5f
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(vSize)
                    .offset(x = w * xFrac, y = 3.dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        rotationZ = rot
                    },
            )
        }

        // Garis tipis aksen di tepi atas
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(accent.copy(alpha = 0.85f))
                .align(Alignment.TopCenter),
        )

        // Ornamen ranting kayu sudut pada panel yang cukup besar
        if (w >= 160.dp && h >= 72.dp) {
            WoodlandCornerFrame(cornerSize = 14.dp, modifier = Modifier.alpha(0.75f))
        }
    }
}

/**
 * Panel tema Landscape Berair menggunakan PNG Texture Atlas.
 */
@Composable
internal fun LandscapePanel(
    title: String,
    modifier: Modifier = Modifier,
    accent: Color = LandscapePalette.WaterTop,
    showAxolotlPond: Boolean = false,
    showFish: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(end = 4.dp, bottom = 4.dp)
            .drawBehind {
                val d = 4.dp.toPx()
                drawRect(Shadow.copy(alpha = 0.9f), topLeft = Offset(d, d), size = size)
            }
            .clip(RectangleShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        LandscapePalette.SkyTop,
                        LandscapePalette.SkyMid,
                        LandscapePalette.SkyBottom,
                    ),
                ),
            ),
    ) {
        LandscapeAtlasBackdrop(
            accent = accent,
            showFish = showFish,
            modifier = Modifier.matchParentSize(),
        )

        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(8.dp).background(accent))
                    Text(
                        title.uppercase(),
                        fontFamily = Mono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.4.sp,
                        color = accent,
                    )
                }
                if (showAxolotlPond) {
                    PixelAxolotl(size = 34.dp)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(LandscapePalette.WaterTop.copy(alpha = 0.25f)))
            content()
        }
    }
}

/**
 * Maskot Axolotl ("Excellot") dengan sistem Skeleton 2D dari PNG Texture Atlas (`landscape_axolotl_atlas.png`):
 * - WaterPondTile + pasir putih di dasar kolam
 * - TailBone (ekor mengibas)
 * - TorsoBone (badan & kaki bobbing)
 * - GillsLeftBone & GillsRightBone (insang bergetar)
 * - HeadBone (kepala berkedip & mengangguk)
 * - BubbleFX saat diketuk
 */
@Composable
internal fun PixelAxolotl(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    interactive: Boolean = true,
) {
    val parts = rememberLandscapeAtlasParts()
    var happyTicks by remember { mutableIntStateOf(0) }
    var blink by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2800)
            blink = 1
            delay(130)
            blink = 0
        }
    }
    LaunchedEffect(happyTicks) {
        if (happyTicks > 0) {
            delay(950)
            happyTicks = 0
        }
    }

    val transition = rememberInfiniteTransition(label = "axolotlAtlas")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
        label = "axoPhase",
    )

    val bobY = sin(phase) * (if (happyTicks > 0) -3.5f else 1.8f)
    val tailRot = sin(phase * 1.6f) * 14f
    val gillRot = sin(phase * 2.0f) * 8f
    val headRot = sin(phase) * 4f

    val clickMod = if (interactive) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) { happyTicks++ }
    } else {
        Modifier
    }

    Box(modifier.size(size).then(clickMod)) {
        // Pasir putih & air kolam di dasar
        Image(
            painter = parts.whiteSandTile,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxWidth()
                .height(size * 0.22f)
                .align(Alignment.BottomCenter),
        )
        Image(
            painter = parts.waterPondTile,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxWidth()
                .height(size * 0.48f)
                .align(Alignment.BottomCenter)
                .alpha(0.75f),
        )

        // RootBone Axolotl
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = bobY },
        ) {
            Image(
                painter = parts.axoTail,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size * 0.56f)
                    .align(Alignment.CenterEnd)
                    .offset(x = size * 0.06f, y = size * 0.08f)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.2f, 0.5f)
                        rotationZ = tailRot
                    },
            )
            Image(
                painter = parts.axoTorso,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size * 0.62f)
                    .align(Alignment.Center)
                    .offset(y = size * 0.14f),
            )
            Image(
                painter = parts.axoGillsLeft,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size * 0.42f)
                    .align(Alignment.TopStart)
                    .offset(x = size * 0.02f, y = size * 0.14f)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.85f, 0.5f)
                        rotationZ = -gillRot
                    },
            )
            Image(
                painter = parts.axoGillsRight,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size * 0.42f)
                    .align(Alignment.TopEnd)
                    .offset(x = (-size) * 0.02f, y = size * 0.14f)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.15f, 0.5f)
                        rotationZ = gillRot
                    },
            )
            Image(
                painter = if (blink == 0) parts.axoHeadOpen else parts.axoHeadBlink,
                contentDescription = "Axolotl",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size * 0.66f)
                    .align(Alignment.TopCenter)
                    .offset(y = size * 0.04f)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 0.85f)
                        rotationZ = headRot
                    },
            )
        }

        if (happyTicks > 0) {
            Image(
                painter = parts.axoBubbleFx,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size * 0.45f)
                    .align(Alignment.TopEnd)
                    .offset(y = (-4).dp),
            )
        }
    }
}

/**
 * Banner status port aplikasi bertema aquatic-game (menggantikan banner video/frame lama di halaman utama).
 */
@Composable
internal fun AquaticPortBanner(port: Int, serverRunning: Boolean, tint: Color) {
    val parts = rememberLandscapeAtlasParts()
    val transition = rememberInfiniteTransition(label = "aquaticPort")
    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
        label = "portWave",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RectangleShape)
            .background(LandscapePalette.StoneDark.copy(alpha = 0.85f))
            .landscapeBorder(if (serverRunning) LandscapePalette.GrassBright else LandscapePalette.WaterTop.copy(alpha = 0.55f)),
    ) {
        Image(
            painter = parts.waterWaveTile,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .align(Alignment.BottomCenter)
                .offset(x = ((wave * 16f) - 8f).dp)
                .alpha(0.35f),
        )
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RectangleShape)
                    .background(LandscapePalette.SkyTop)
                    .landscapeBorder(tint),
                contentAlignment = Alignment.Center,
            ) {
                PixelGameIcon(PixelGameIconKind.APP_CORE, tint, Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Aplikasi di Terminal", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Text1)
                Text("Port $port", fontSize = 11.sp, color = LandscapePalette.WhiteSand, fontFamily = Mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (serverRunning) Pill("TERDETEKSI", Success, pulse = true) else Pill("BELUM JALAN", Text3)
        }
    }
}

/**
 * Baris tautan Endpoint bertema aquatic-game dengan tombol aksi rapi.
 */
@Composable
internal fun AquaticLinkRow(label: String, url: String) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RectangleShape)
            .background(LandscapePalette.StoneDark.copy(alpha = 0.70f))
            .border(1.dp, LandscapePalette.WaterTop.copy(alpha = 0.25f), RectangleShape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Kicker(label, LandscapePalette.BlossomGold)
            Text(url, fontFamily = Mono, fontSize = 12.sp, color = Text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SmallAction(Ic.Copy, "Salin tautan") {
            clipboard.setText(AnnotatedString(url))
            PopupFeedbackBus.show("Tautan disalin")
        }
        SmallAction(Ic.External, "Buka tautan") {
            AppLock.suspendOnce()
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }
    }
}

/**
 * Tombol utama Sambungkan / Putuskan Tunnel bertema Aquatic Game Landscape.
 */
@Composable
internal fun AquaticConnectButton(tun: TunnelStatus, active: Boolean, onToggle: () -> Unit) {
    val parts = rememberLandscapeAtlasParts()
    val haptic = LocalHapticFeedback.current
    val live = tun == TunnelStatus.CONNECTED
    val busy = tun == TunnelStatus.STARTING || tun == TunnelStatus.RECONNECTING
    val targetColor = when {
        live -> LandscapePalette.GrassBright
        busy -> LandscapePalette.BlossomGold
        active -> LandscapePalette.WaterTop
        else -> LandscapePalette.WaterTop
    }
    val accent by animateColorAsState(targetColor, tween(400), label = "btnAccent")
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(
        if (pressed) 0.96f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "btnPress",
    )

    val transition = rememberInfiniteTransition(label = "btnShimmer")
    val flow by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3800, easing = LinearEasing)),
        label = "btnFlow",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .scale(press)
            .padding(end = 4.dp, bottom = 4.dp)
            .drawBehind {
                val d = 4.dp.toPx()
                drawRect(Shadow.copy(alpha = 0.92f), topLeft = Offset(d, d), size = size)
            }
            .height(54.dp)
            .clip(RectangleShape)
            .background(
                Brush.horizontalGradient(
                    if (active || busy) {
                        listOf(Color(0xFF0A2A24), Color(0xFF0E3A36), Color(0xFF0A2A24))
                    } else {
                        listOf(LandscapePalette.SkyTop, LandscapePalette.SkyBottom, LandscapePalette.SkyTop)
                    },
                ),
            )
            .landscapeBorder(accent)
            .clickable(
                interactionSource = src,
                indication = null,
                role = Role.Button,
                onClickLabel = if (active) "Putuskan tunnel" else "Sambungkan tunnel",
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle()
            },
        contentAlignment = Alignment.Center,
    ) {
        // Gelombang air halus di bagian bawah tombol
        Image(
            painter = parts.waterWaveTile,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .align(Alignment.BottomCenter)
                .offset(x = ((flow * 18f) - 9f).dp)
                .alpha(if (active || busy) 0.48f else 0.25f),
        )

        Row(
            Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            PixelGameIcon(PixelGameIconKind.SWORD_POWER, accent, Modifier.size(22.dp))
            Text(
                if (active) "Putuskan tunnel" else "Sambungkan tunnel",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) accent else Text1,
            )
        }
    }
}

internal fun Modifier.landscapeBorder(accent: Color): Modifier =
    this.border(1.5.dp, accent.copy(alpha = 0.85f), RectangleShape)
