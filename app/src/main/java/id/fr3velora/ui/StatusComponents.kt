package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun StatusRow(icon: ImageVector, title: String, detail: String, pill: @Composable () -> Unit, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconBadge(icon, tint, size = 34.dp)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Text1)
            Text(detail, fontSize = 11.sp, color = Text2, fontFamily = Mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        pill()
    }
}

@Composable
internal fun PortStatusBanner(port: Int, serverRunning: Boolean, tint: Color) {
    val bannerFx = rememberInfiniteTransition(label = "portBannerFx")
    val glow by bannerFx.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "portBannerGlow",
    )
    val sweep by bannerFx.animateFloat(
        initialValue = -0.25f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
        label = "portBannerSweep",
    )
    val shape = RoundedCornerShape(14.dp)
    val context = LocalContext.current
    val videoView = remember(context) {
        HeroLoopingVideoView(context).apply {
            setVideoUri(Uri.parse("android.resource://${context.packageName}/${R.raw.banner_loop}"))
        }
    }
    DisposableEffect(videoView) {
        onDispose { videoView.release() }
    }
    Box(Modifier.fillMaxWidth().height(76.dp).clip(shape).border(1.dp, tint.copy(alpha = 0.30f), shape)) {
        AndroidView(
            factory = { videoView },
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(Color(0xC6070A10), Color(0x7A10141D), Color(0x2810141D))),
            ),
        )
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.82f, size.height * 0.45f)
            val radius = size.height * 0.34f
            drawCircle(tint.copy(alpha = 0.12f * glow), radius, center, style = Stroke(1.dp.toPx()))
            repeat(4) { index ->
                val angle = (sweep + index / 4f) * (2.0 * PI)
                drawCircle(
                    tint.copy(alpha = (0.26f + (index % 2) * 0.12f) * glow),
                    radius = (1.2f + (index % 2) * 0.6f).dp.toPx(),
                    center = Offset(center.x + cos(angle).toFloat() * radius, center.y + sin(angle).toFloat() * radius * 0.72f),
                )
            }
            val beamX = size.width * sweep
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, tint.copy(alpha = 0.08f), Color.Transparent),
                    start = Offset(beamX - 28.dp.toPx(), 0f),
                    end = Offset(beamX + 28.dp.toPx(), size.height),
                ),
                size = size,
            )
        }
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconBadge(Ic.Server, tint, size = 34.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Aplikasi di Terminal", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Text1)
                Text("Port $port", fontSize = 11.sp, color = Text2, fontFamily = Mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (serverRunning) Pill("TERDETEKSI", Success, pulse = true) else Pill("BELUM JALAN", Text3)
        }
    }
}

@Composable
internal fun LinkRow(label: String, url: String) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Kicker(label, Text3)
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
