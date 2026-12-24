package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.net.Uri
import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import kotlin.math.max
import kotlinx.coroutines.delay

@Composable
internal fun Reveal(index: Int, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 70L)
        shown = true
    }
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 12 },
    ) { content() }
}

internal fun formatUptime(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60)
}

@Composable
internal fun ConnectButton(tun: TunnelStatus, active: Boolean, onToggle: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val live = tun == TunnelStatus.CONNECTED
    val busy = tun == TunnelStatus.STARTING || tun == TunnelStatus.RECONNECTING
    val base = if (live || busy || tun == TunnelStatus.NO_BINARY) tunnelColor(tun) else Accent
    val color by animateColorAsState(base, tween(450), label = "connectButtonColor")
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(
        if (pressed) 0.92f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    val wave = if (live || busy) rememberLoop(if (busy) 1500 else 3200).value else 0f
    val context = LocalContext.current
    val videoView = remember(context) {
        HeroLoopingVideoView(context).apply {
            setVideoUri(Uri.parse("android.resource://${context.packageName}/${R.raw.btn_off}"))
        }
    }
    val buttonVideo = if (active || busy) R.raw.btn_on else R.raw.btn_off
    DisposableEffect(videoView) {
        onDispose { videoView.release() }
    }

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(18.dp)
        val ring = if (live || busy) 0.3f + 0.4f * (1f - wave) else 0.0f
        Box(
            Modifier
                .fillMaxWidth()
                .scale(press)
                .height(54.dp)
                .clip(shape)
                .border(1.5.dp, color.copy(alpha = if (active) ring.coerceAtLeast(0.35f) else 0f), shape)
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
            AndroidView(
                factory = { videoView },
                modifier = Modifier.matchParentSize(),
                update = { view ->
                    view.setVideoUri(Uri.parse("android.resource://${context.packageName}/$buttonVideo"))
                },
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            if (active || busy) listOf(Color(0xC008201E), Color(0xB00B171B), Color(0xC009231F))
                            else listOf(Color(0xC02A1014), Color(0xB0171015), Color(0xC0291014)),
                        ),
                    ),
            )
            PixelFireOverlay(live = active || busy)
            val content = if (active) color else Color.White
            Row(
                Modifier.padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                AppIcon(if (active) Ic.Stop else Ic.Power, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
                Text(if (active) "Putuskan tunnel" else "Sambungkan tunnel", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = content)
            }
        }
    }
}

@Composable
private fun PixelFireOverlay(live: Boolean) {
    val transition = rememberInfiniteTransition(label = "pixelFire")
    val flicker by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "pixelFireFlicker",
    )
    val outer = if (live) Color(0xFF31E6B4) else Color(0xFFFF4A35)
    val inner = if (live) Color(0xFF86F7E6) else Color(0xFFFFB04A)
    val pattern = if (flicker < 0.5f) {
        listOf("00011000", "00111100", "00111110", "01111111", "11111111", "11101111", "11000110", "01000010")
    } else {
        listOf("00010000", "00111100", "01111110", "01111111", "11111111", "11101111", "11000110", "01000010")
    }
    Canvas(Modifier.fillMaxSize()) {
        val cell = size.height / 9f
        val margin = cell * 1.25f
        val top = (size.height - cell * 8f) / 2f
        val starts = listOf(margin, size.width - margin - cell * 8f)
        starts.forEach { startX ->
            pattern.forEachIndexed { row, bits ->
                bits.forEachIndexed { column, bit ->
                    if (bit == '1') {
                        val core = row in 3..5 && column in 2..5
                        drawRect(
                            color = if (core) inner else outer.copy(alpha = if (row < 2) 0.82f else 0.94f),
                            topLeft = androidx.compose.ui.geometry.Offset(startX + column * cell, top + row * cell),
                            size = androidx.compose.ui.geometry.Size(cell, cell),
                        )
                    }
                }
            }
        }
    }
}


internal class HeroLoopingVideoView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var source: Uri? = null
    private var videoWidth = 0
    private var videoHeight = 0

    init {
        surfaceTextureListener = this
    }

    fun setVideoUri(uri: Uri) {
        if (source == uri) return
        source = uri
        if (isAvailable) prepareVideo()
    }

    private fun prepareVideo() {
        val uri = source ?: return
        val texture = surfaceTexture ?: return
        releasePlayer()
        val targetSurface = Surface(texture)
        surface = targetSurface
        val media = MediaPlayer()
        try {
            media.setDataSource(context, uri)
            media.setSurface(targetSurface)
            media.isLooping = true
            media.setVolume(0f, 0f)
            media.setOnVideoSizeChangedListener { _, width, height ->
                videoWidth = width
                videoHeight = height
                applyCenterCrop()
            }
            media.setOnPreparedListener {
                applyCenterCrop()
                it.start()
            }
            media.setOnErrorListener { _, _, _ -> true }
            media.prepareAsync()
            player = media
        } catch (_: Exception) {
            runCatching { media.release() }
            releasePlayer()
        }
    }

    private fun applyCenterCrop() {
        if (videoWidth <= 0 || videoHeight <= 0 || width <= 0 || height <= 0) return
        val scale = max(width.toFloat() / videoWidth, height.toFloat() / videoHeight)
        setTransform(Matrix().apply {
            setScale(videoWidth * scale / width, videoHeight * scale / height, width / 2f, height / 2f)
        })
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyCenterCrop()
    }

    fun release() {
        releasePlayer()
        surfaceTextureListener = null
    }

    private fun releasePlayer() {
        player?.let { runCatching { it.release() } }
        player = null
        surface?.let { runCatching { it.release() } }
        surface = null
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) = prepareVideo()
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = applyCenterCrop()
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        releasePlayer()
        return true
    }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}
