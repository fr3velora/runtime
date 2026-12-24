package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun VisualHeroBanner(
    imageRes: Int,
    title: String,
    subtitle: String,
    label: String,
    accent: Color,
    height: Dp = 148.dp,
    modifier: Modifier = Modifier,
) {
    val phase = rememberLoop(15_000).value
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.fillMaxWidth().height(height).clip(shape)
            .background(Color(0xFF10141D))
            .border(1.dp, accent.copy(alpha = 0.34f), shape),
    ) {
        Image(
            painter = painterResource(imageRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.08f
                scaleY = 1.08f
            },
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    listOf(Color(0xF20A0D13), Color(0xC20A0D13), Color(0x260A0D13), Color.Transparent),
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x18070A10), Color(0x12070A10), Color(0xB8070A10))),
            ),
        )
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width * 0.82f
            val cy = size.height * 0.5f
            drawCircle(
                Brush.radialGradient(listOf(accent.copy(alpha = 0.17f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(cx, cy), radius = size.height * 0.72f),
                radius = size.height * 0.72f,
                center = androidx.compose.ui.geometry.Offset(cx, cy),
            )
            val orbitX = size.width * 0.81f
            val orbitY = size.height * 0.53f
            drawCircle(accent.copy(alpha = 0.2f), radius = size.height * 0.28f, center = androidx.compose.ui.geometry.Offset(orbitX, orbitY), style = Stroke(width = 1.dp.toPx()))
            repeat(5) { i ->
                val angle = phase * (2.0 * PI) + i * (2.0 * PI / 5.0)
                val x = size.width * (0.72f + 0.18f * cos(angle).toFloat())
                val y = size.height * (0.48f + 0.35f * sin(angle).toFloat())
                drawCircle(accent.copy(alpha = 0.46f), radius = (1.3f + (i % 2) * 0.6f).dp.toPx(), center = androidx.compose.ui.geometry.Offset(x, y))
            }
        }
        Column(
            Modifier.align(Alignment.CenterStart).fillMaxWidth(0.7f).padding(start = 18.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(label.uppercase(), color = accent, fontFamily = Mono, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Text2, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
