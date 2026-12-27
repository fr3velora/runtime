package id.fr3velora

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class AnimeAnimState {
    IDLE,
    WALK,
    WAVE,
    HAPPY_JUMP,
    CHEER,
    SWORD_SLASH,
    CAST_MAGIC,
    DEV_TOOL,
}

private class MascotAtlasParts(bodyAtlas: ImageBitmap, propsAtlas: ImageBitmap) {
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

    // Body parts (anime_mascot_atlas.png)
    val headOpen = slice(bodyAtlas, 0, 0)
    val headBlink = slice(bodyAtlas, 1, 0)
    val torso = slice(bodyAtlas, 2, 0)
    val hairBack = slice(bodyAtlas, 3, 0)
    val armLeft = slice(bodyAtlas, 0, 1)
    val armRight = slice(bodyAtlas, 1, 1)
    val legLeft = slice(bodyAtlas, 2, 1)
    val legRight = slice(bodyAtlas, 3, 1)

    // Props, weapons, tools & FX (anime_props_atlas.png)
    val cyberSword = slice(propsAtlas, 0, 0)
    val magicStaff = slice(propsAtlas, 1, 0)
    val wrenchTool = slice(propsAtlas, 2, 0)
    val shieldOrb = slice(propsAtlas, 3, 0)
    val slashFx = slice(propsAtlas, 0, 1)
    val sparkleFx = slice(propsAtlas, 1, 1)
    val heartFx = slice(propsAtlas, 2, 1)
    val laptopTool = slice(propsAtlas, 3, 1)
}

@Composable
private fun rememberMascotAtlasParts(): MascotAtlasParts {
    val res = LocalContext.current.resources
    return remember(res) {
        MascotAtlasParts(
            bodyAtlas = ImageBitmap.imageResource(res, R.drawable.anime_mascot_atlas),
            propsAtlas = ImageBitmap.imageResource(res, R.drawable.anime_props_atlas),
        )
    }
}

/**
 * Sistem Skeleton 2D Hierarkis dari 2 PNG Texture Atlas (anime_mascot_atlas + anime_props_atlas):
 * RootBone
 *  ├── LegLeftBone  (pivot pinggul: 13/32, 22/32)
 *  ├── LegRightBone (pivot pinggul: 18/32, 22/32)
 *  ├── TorsoBone    (pivot pinggang: 16/32, 22/32)
 *  │    ├── ArmLeftBone (+ OffhandPropBone: shieldOrb)
 *  │    ├── HairBackBone (secondary motion)
 *  │    ├── HeadBone (nod & kedip)
 *  │    └── ArmRightBone (+ HandPropBone: cyberSword / magicStaff / wrenchTool)
 *  └── SummonFxLayer (slashFx / sparkleFx / heartFx / laptopTool)
 */
@Composable
private fun AnimeSkeletonRig(
    parts: MascotAtlasParts,
    size: Dp,
    animState: AnimeAnimState,
    powered: Boolean,
    facingRight: Boolean = true,
    actionPhase: Float = 0f,
    idlePhase: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val actionRad = actionPhase * 2.0 * PI
    val idleRad = idlePhase * 2.0 * PI
    val sinAction = sin(actionRad).toFloat()
    val sinIdle = sin(idleRad).toFloat()
    val bounce = abs(sinAction)

    var rootBobY = 0f
    var torsoTilt = 0f
    var torsoBreathY = 1f + sinIdle * 0.025f
    var legLeftRot = 0f
    var legRightRot = 0f
    var armLeftRot = 0f
    var armRightRot = 0f
    var headTilt = 0f
    var hairSway = 0f

    var rightHandProp: BitmapPainter? = null
    var leftHandProp: BitmapPainter? = null
    var fxPainter: BitmapPainter? = null
    var fxAlpha = 0f
    var fxOffsetY = 0f
    var fxOffsetX = 0f
    var fxScale = 1f
    var fxRot = 0f

    when (animState) {
        AnimeAnimState.IDLE -> {
            rootBobY = sinIdle * 1.4f
            torsoTilt = sinIdle * 1.5f
            armLeftRot = sinIdle * 5f
            armRightRot = -sinIdle * 5f
            headTilt = sin(idleRad + 0.6).toFloat() * 3.5f
            hairSway = sin(idleRad - 0.5).toFloat() * 4.5f
            if (powered) {
                fxPainter = parts.sparkleFx
                fxAlpha = 0.45f + 0.45f * abs(sinIdle)
                fxOffsetY = -4f * abs(sinIdle)
            }
        }
        AnimeAnimState.WALK -> {
            rootBobY = -bounce * 2.4f
            torsoTilt = sinAction * 3.8f
            legLeftRot = sinAction * 25f
            legRightRot = -sinAction * 25f
            armLeftRot = -sinAction * 22f
            armRightRot = sinAction * 22f
            headTilt = -sinAction * 3.5f
            hairSway = -sin(actionRad - 0.5).toFloat() * 8.5f
        }
        AnimeAnimState.WAVE -> {
            rootBobY = sinIdle * 1.2f
            torsoTilt = -4f + sinIdle * 1.5f
            armLeftRot = 10f + sinIdle * 4f
            armRightRot = -128f + sinAction * 22f
            headTilt = -7f + sinIdle * 2.5f
            hairSway = 6f + sin(idleRad - 0.4).toFloat() * 5f
            fxPainter = parts.heartFx
            fxAlpha = 0.65f + 0.35f * abs(sinAction)
            fxOffsetY = -8f - 4f * bounce
            fxOffsetX = -6f
            fxScale = 0.65f + 0.12f * bounce
        }
        AnimeAnimState.HAPPY_JUMP -> {
            rootBobY = -bounce * 7.5f
            torsoBreathY = 1f + bounce * 0.05f
            torsoTilt = sinAction * 4f
            legLeftRot = bounce * 22f
            legRightRot = -bounce * 22f
            armLeftRot = 122f + bounce * 18f
            armRightRot = -122f - bounce * 18f
            headTilt = -bounce * 6f
            hairSway = bounce * 14f
            fxPainter = parts.sparkleFx
            fxAlpha = 0.85f
            fxOffsetY = -5f * bounce
            fxScale = 0.9f + 0.25f * bounce
        }
        AnimeAnimState.CHEER -> {
            rootBobY = -bounce * 2.6f
            torsoTilt = sinAction * 3f
            legLeftRot = sinAction * 8f
            legRightRot = -sinAction * 8f
            armLeftRot = 95f + sinAction * 20f
            armRightRot = -95f - sinAction * 20f
            headTilt = sinAction * 5f
            hairSway = -sin(actionRad - 0.4).toFloat() * 9f
            fxPainter = parts.sparkleFx
            fxAlpha = 0.6f + 0.4f * bounce
            fxOffsetY = -3f * bounce
        }
        AnimeAnimState.SWORD_SLASH -> {
            val swing = sinAction
            rootBobY = -bounce * 3.2f
            torsoTilt = 6f + swing * 8f
            legLeftRot = -14f
            legRightRot = 16f
            armLeftRot = 35f - swing * 12f
            armRightRot = -65f + swing * 75f
            headTilt = 4f + swing * 4f
            hairSway = -10f - swing * 10f
            rightHandProp = parts.cyberSword
            fxPainter = parts.slashFx
            fxAlpha = if (swing > -0.1f) 0.95f else 0.25f
            fxOffsetX = 4f
            fxOffsetY = 2f * swing
            fxRot = swing * 22f
            fxScale = 1.05f
        }
        AnimeAnimState.CAST_MAGIC -> {
            rootBobY = sinIdle * 2.2f - 1.5f
            torsoTilt = -3f + sinIdle * 2f
            legLeftRot = 6f
            legRightRot = -6f
            armLeftRot = 55f + sinIdle * 8f
            armRightRot = -105f + sinAction * 14f
            headTilt = -5f + sinIdle * 3f
            hairSway = 8f + sinAction * 8f
            rightHandProp = parts.magicStaff
            leftHandProp = parts.shieldOrb
            fxPainter = parts.sparkleFx
            fxAlpha = 0.75f + 0.25f * bounce
            fxOffsetY = -6f * bounce
            fxRot = actionPhase * 45f
            fxScale = 0.95f + 0.2f * bounce
        }
        AnimeAnimState.DEV_TOOL -> {
            rootBobY = sinIdle * 1.0f
            torsoTilt = 4f + sinAction * 3f
            armLeftRot = 35f
            armRightRot = -48f + sinAction * 26f
            headTilt = 6f + sinAction * 3f
            hairSway = -4f + sinIdle * 4f
            rightHandProp = parts.wrenchTool
            fxPainter = parts.laptopTool
            fxAlpha = 0.95f
            fxOffsetX = -7f
            fxOffsetY = 4f + sinIdle * 1.5f
            fxScale = 0.65f
        }
    }

    val isBlinking = idlePhase in 0.78f..0.85f
    val scaleFactor = size.value / 54f

    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = if (facingRight) 1f else -1f
                translationY = rootBobY.dp.toPx() * scaleFactor
            },
    ) {
        // Kaki kiri & kanan
        Image(
            painter = parts.legLeft,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(13f / 32f, 22f / 32f)
                rotationZ = legLeftRot
            },
        )
        Image(
            painter = parts.legRight,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(18f / 32f, 22f / 32f)
                rotationZ = legRightRot
            },
        )

        // TorsoBone (induk bagi lengan, alat di tangan, rambut belakang, dan kepala)
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(16f / 32f, 22f / 32f)
                rotationZ = torsoTilt
                scaleY = torsoBreathY
            },
        ) {
            // ArmLeftBone + OffhandPropBone
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    transformOrigin = TransformOrigin(10f / 32f, 15f / 32f)
                    rotationZ = armLeftRot
                },
            ) {
                Image(
                    painter = parts.armLeft,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                leftHandProp?.let { prop ->
                    Image(
                        painter = prop,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // HairBackBone (secondary motion)
            Image(
                painter = parts.hairBack,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    transformOrigin = TransformOrigin(16f / 32f, 8f / 32f)
                    rotationZ = hairSway
                },
            )

            // Torso
            Image(
                painter = parts.torso,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            // HeadBone
            Image(
                painter = if (isBlinking) parts.headBlink else parts.headOpen,
                contentDescription = "Maskot anime Fr3velora",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    transformOrigin = TransformOrigin(16f / 32f, 14f / 32f)
                    rotationZ = headTilt
                },
            )

            // ArmRightBone + HandPropBone (pedang / tongkat sihir / kunci pas)
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    transformOrigin = TransformOrigin(21f / 32f, 15f / 32f)
                    rotationZ = armRightRot
                },
            ) {
                Image(
                    painter = parts.armRight,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                rightHandProp?.let { prop ->
                    Image(
                        painter = prop,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // SummonFxLayer (efek tebasan, percikan mana, hati, atau mini laptop)
        fxPainter?.let { fx ->
            Image(
                painter = fx,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = fxAlpha
                    translationX = fxOffsetX.dp.toPx() * scaleFactor
                    translationY = fxOffsetY.dp.toPx() * scaleFactor
                    scaleX = fxScale
                    scaleY = fxScale
                    rotationZ = fxRot
                },
            )
        }

        if (powered) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size((size * 0.14f).coerceAtLeast(4.dp))
                    .background(Success, RectangleShape),
            )
        }
    }
}

/**
 * Maskot anime pixel 2D untuk header — ketuk untuk berganti jurus/alat:
 * Sword Slash -> Cast Magic -> Dev Tool -> Wave -> Happy Jump -> Cheer.
 */
@Composable
internal fun PixelAnimeMascot(
    powered: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 54.dp,
) {
    val parts = rememberMascotAtlasParts()
    var tapIndex by remember { mutableIntStateOf(0) }
    var tapActive by remember { mutableIntStateOf(0) }

    LaunchedEffect(tapActive) {
        if (tapActive > 0) {
            delay(3200)
            tapActive = 0
        }
    }

    val state = when {
        tapActive > 0 -> when (tapIndex % 6) {
            0 -> AnimeAnimState.SWORD_SLASH
            1 -> AnimeAnimState.CAST_MAGIC
            2 -> AnimeAnimState.DEV_TOOL
            3 -> AnimeAnimState.WAVE
            4 -> AnimeAnimState.HAPPY_JUMP
            else -> AnimeAnimState.CHEER
        }
        powered -> AnimeAnimState.CHEER
        else -> AnimeAnimState.IDLE
    }

    val transition = rememberInfiniteTransition(label = "pixelMascotSkeleton")
    val idlePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "mascotIdlePhase",
    )
    val actionPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(720, easing = LinearEasing), RepeatMode.Restart),
        label = "mascotActionPhase",
    )

    Box(
        modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                tapIndex++
                tapActive++
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .size(width = size * 0.56f, height = size * 0.08f)
                .background(if (powered) Frame.copy(alpha = 0.30f) else Accent.copy(alpha = 0.20f), RectangleShape),
        )
        AnimeSkeletonRig(
            parts = parts,
            size = size,
            animState = state,
            powered = powered,
            facingRight = true,
            actionPhase = actionPhase,
            idlePhase = idlePhase,
        )
    }
}

/**
 * Karakter anime pixel 2D berbasis skeleton yang berjalan mondar-mandir di atas Navigation Dock,
 * lalu berhenti sejenak mengeluarkan pedang / tongkat sihir / alat dev / melambai.
 */
@Composable
internal fun PixelAnimeWalkerBar(
    powered: Boolean,
    modifier: Modifier = Modifier,
    spriteSize: Dp = 30.dp,
) {
    val parts = rememberMascotAtlasParts()
    val transition = rememberInfiniteTransition(label = "pixelWalkerSkeleton")
    val patrol by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(13000, easing = LinearEasing), RepeatMode.Restart),
        label = "walkerPatrol",
    )
    val actionPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Restart),
        label = "walkerCycle",
    )
    val idlePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "walkerBlink",
    )

    // Jalan -> aksi pedang/sihir -> jalan balik -> aksi alat dev/melambai
    val (goingRight, progress, state) = when {
        patrol < 0.38f -> Triple(true, patrol / 0.38f, AnimeAnimState.WALK)
        patrol < 0.50f -> Triple(true, 1f, if (powered) AnimeAnimState.SWORD_SLASH else AnimeAnimState.CAST_MAGIC)
        patrol < 0.88f -> Triple(false, 1f - (patrol - 0.50f) / 0.38f, AnimeAnimState.WALK)
        else -> Triple(false, 0f, if (powered) AnimeAnimState.DEV_TOOL else AnimeAnimState.WAVE)
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(spriteSize)) {
        val density = LocalDensity.current
        val maxTravelPx = with(density) { (maxWidth - spriteSize - 16.dp).coerceAtLeast(0.dp).toPx() }
        val startPadPx = with(density) { 8.dp.toPx() }
        val xPx = (startPadPx + maxTravelPx * progress).roundToInt()

        AnimeSkeletonRig(
            parts = parts,
            size = spriteSize,
            animState = state,
            powered = powered,
            facingRight = goingRight,
            actionPhase = actionPhase,
            idlePhase = idlePhase,
            modifier = Modifier.offset { IntOffset(xPx, 0) },
        )
    }
}

/**
 * Panel pratinjau interaktif untuk menguji animasi skeleton & properti atlas (.mtn-style).
 */
@Composable
internal fun PixelAnimeStudioPreview(powered: Boolean) {
    val parts = rememberMascotAtlasParts()
    var selected by remember { mutableStateOf(AnimeAnimState.SWORD_SLASH) }

    val transition = rememberInfiniteTransition(label = "pixelStudioPreview")
    val idlePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "studioIdle",
    )
    val actionPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(720, easing = LinearEasing), RepeatMode.Restart),
        label = "studioAction",
    )

    val presets = listOf(
        AnimeAnimState.SWORD_SLASH to "Pedang",
        AnimeAnimState.CAST_MAGIC to "Sihir",
        AnimeAnimState.DEV_TOOL to "Alat Dev",
        AnimeAnimState.WAVE to "Sapa",
        AnimeAnimState.HAPPY_JUMP to "Lompat",
        AnimeAnimState.CHEER to "Sorak",
        AnimeAnimState.WALK to "Jalan",
        AnimeAnimState.IDLE to "Diam",
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Bg0.copy(alpha = 0.72f), RectangleShape)
                .pixelBorder(Frame.copy(alpha = 0.45f))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(72.dp)
                    .background(Bg1, RectangleShape)
                    .pixelBorder(Accent.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                AnimeSkeletonRig(
                    parts = parts,
                    size = 62.dp,
                    animState = selected,
                    powered = powered,
                    facingRight = true,
                    actionPhase = actionPhase,
                    idlePhase = idlePhase,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kicker("SKELETON MOTION (.MTN)", Accent)
                Text(
                    presets.first { it.first == selected }.second,
                    style = Type.section,
                )
                Text(
                    "2 Atlas PNG (tubuh + senjata/alat/FX) disusun dengan 8 tulang hierarkis.",
                    style = Type.caption,
                    color = Text2,
                )
            }
        }

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            presets.forEach { (state, label) ->
                FilterPill(label = label, selected = selected == state) {
                    selected = state
                }
            }
        }
    }
}
