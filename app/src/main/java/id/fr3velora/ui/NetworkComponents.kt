package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ln
import kotlin.math.max

@Composable
internal fun HeroCard(dev: DeviceInfo, conn: ConnInfo, rxNow: Float, txNow: Float) {
    val shape = RoundedCornerShape(22.dp)
    val typeColor = if (conn.online) Success else Danger
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF173B58), Color(0xFF111C2A), Bg1)))
            .border(1.dp, Brush.linearGradient(listOf(Color(0xFF54C8D4), Line)), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Kicker("NETWORK STATUS", if (conn.online) Success else Danger)
            Text(
                if (conn.online) "Koneksi stabil" else "Jaringan terputus",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = Text1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(dev.name, fontSize = 13.sp, color = Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(dev.android, fontSize = 12.sp, color = Text3, fontFamily = Mono)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiveStat(Ic.ArrowDown, Success, "UNDUH", fmtRate(rxNow), Modifier.weight(1f))
            LiveStat(Ic.ArrowUp, Warning, "UNGGAH", fmtRate(txNow), Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconBadge(if (conn.type == "Wi-Fi") Ic.Wifi else Ic.Globe, typeColor, size = 32.dp)
            Column(Modifier.weight(1f)) {
                Text(conn.type, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Text1, maxLines = 1)
                Text(if (conn.online) conn.localIp else "Tidak ada jaringan aktif", fontSize = 12.sp, color = Text2, fontFamily = Mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Pill(if (conn.online) "AKTIF" else "OFFLINE", typeColor, pulse = conn.online)
        }
    }
}

@Composable
internal fun LiveStat(icon: ImageVector, tint: Color, label: String, value: String, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.28f))
            .border(1.dp, Line, shape)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBadge(icon, tint, size = 30.dp)
        Column {
            Kicker(label, Text3)
            Text(value, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tint, maxLines = 1)
        }
    }
}

@Composable
internal fun PhaseStepper(phase: Phase) {
    val idx = when (phase) {
        Phase.PING -> 1
        Phase.DOWN -> 2
        Phase.UP -> 3
        Phase.DONE -> 4
        else -> 0
    }
    val steps = listOf("PING", "UNDUH", "UNGGAH")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        steps.forEachIndexed { i, label ->
            val n = i + 1
            val done = idx > n
            val active = idx == n
            val c = when {
                done -> Success
                active -> Accent
                else -> Text3
            }
            Row(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(c.copy(alpha = 0.12f))
                    .border(1.dp, c.copy(alpha = if (active || done) 0.45f else 0.2f), CircleShape)
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (done) {
                    AppIcon(Ic.Check, contentDescription = null, tint = c, modifier = Modifier.size(12.dp))
                } else {
                    PulseDot(c, active)
                }
                Spacer(Modifier.width(6.dp))
                Text(label, color = c, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.6.sp)
            }
        }
    }
}

@Composable
internal fun ResultCard(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String,
    unit: String,
    modifier: Modifier,
    big: Boolean,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.16f), Bg2)))
            .border(1.dp, tint.copy(alpha = 0.3f), shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Kicker(label, tint)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                value,
                fontFamily = Mono,
                fontWeight = FontWeight.Bold,
                fontSize = if (big) 28.sp else 20.sp,
                color = Text1,
                maxLines = 1,
            )
            Text(unit, fontSize = 11.sp, color = Text2, modifier = Modifier.padding(bottom = if (big) 5.dp else 3.dp))
        }
    }
}

@Composable
internal fun SignalBars(dbm: Int, color: Color) {
    val level = when {
        dbm == 0 -> 0
        dbm >= -55 -> 4
        dbm >= -67 -> 3
        dbm >= -80 -> 2
        else -> 1
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        for (i in 1..4) {
            Box(
                Modifier
                    .width(5.dp)
                    .height((5 + i * 4).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i <= level) color else Bg3),
            )
        }
    }
}

@Composable
internal fun Ring(label: String, centerText: String, sub: String, frac: Float, color: Color, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(frac.coerceIn(0f, 1f), tween(700), label = "ring")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val s = 9.dp.toPx()
                val inset = s / 2f
                val sz = Size(size.width - s, size.height - s)
                drawArc(
                    color = Bg3,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = sz,
                    style = Stroke(s),
                )
                if (f > 0.003f) {
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = 360f * f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = sz,
                        style = Stroke(s, cap = StrokeCap.Round),
                    )
                }
            }
            Text(centerText, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Text1)
        }
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Text1)
        Text(
            sub,
            fontSize = 12.sp,
            fontFamily = Mono,
            color = Text3,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun InfoRow(label: String, value: String, valueColor: Color = Text1) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, fontSize = 12.sp, color = Text2)
        Text(
            value,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            fontFamily = Mono,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun TrafficRow(label: String, icon: ImageVector, color: Color, history: List<Float>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(icon, color, size = 30.dp)
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Text1, modifier = Modifier.weight(1f))
            Text(
                fmtRate(history.lastOrNull() ?: 0f),
                fontFamily = Mono,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = color,
            )
        }
        Sparkline(history, color)
    }
}

@Composable
internal fun Sparkline(data: List<Float>, color: Color) {
    val shape = RoundedCornerShape(12.dp)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(shape)
            .background(Bg2)
            .border(1.dp, Line, shape),
    ) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        for (i in 1..3) {
            val gy = size.height * i / 4f
            drawLine(Line, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f, pathEffect = dash)
        }
        if (data.size < 2) return@Canvas
        val top = max(data.max(), 50_000f)
        val stepX = size.width / 39f
        val startX = size.width - stepX * (data.size - 1)
        fun y(v: Float) = size.height - 8f - (v / top) * (size.height - 16f)

        val line = Path()
        data.forEachIndexed { i, v ->
            val x = startX + stepX * i
            if (i == 0) line.moveTo(x, y(v)) else line.lineTo(x, y(v))
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(startX, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), Color.Transparent)))
        drawPath(line, color.copy(alpha = 0.25f), style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(line, color, style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val end = Offset(size.width, y(data.last()))
        drawCircle(color.copy(alpha = 0.3f), 9f, end)
        drawCircle(color, 4.5f, end)
    }
}

@Composable
internal fun Gauge(value: Float, phase: Phase, running: Boolean) {
    val frac = (ln(1f + value.coerceAtLeast(0f)) / ln(501f)).coerceIn(0f, 1f)
    val anim by animateFloatAsState(frac, tween(300), label = "gauge")
    val shown by animateFloatAsState(value, tween(300), label = "gaugeValue")
    val loop by rememberLoop(1600)
    val phaseColor = when (phase) {
        Phase.UP -> Warning
        Phase.ERROR -> Danger
        Phase.DONE -> Success
        else -> Accent
    }

    Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 18.dp.toPx()
            val d = minOf(size.width - stroke * 2, (size.height - stroke) * 2)
            val tl = Offset((size.width - d) / 2f, stroke)
            val sz = Size(d, d)
            val c = Offset(size.width / 2f, tl.y + d / 2f)

            drawArc(
                color = Line,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = tl,
                size = sz,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )

            if (running) {
                val grow = stroke * 0.6f * loop
                drawArc(
                    color = phaseColor.copy(alpha = 0.4f * (1f - loop)),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = tl - Offset(grow, grow),
                    size = Size(d + grow * 2, d + grow * 2),
                    style = Stroke(3f, cap = StrokeCap.Round),
                )
            }

            if (anim > 0.002f) {
                drawArc(
                    color = phaseColor.copy(alpha = 0.18f),
                    startAngle = 180f,
                    sweepAngle = 180f * anim,
                    useCenter = false,
                    topLeft = tl - Offset(5f, 5f),
                    size = Size(d + 10f, d + 10f),
                    style = Stroke(stroke + 10f, cap = StrokeCap.Round),
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        0.5f to phaseColor.copy(alpha = 0.5f),
                        1f to phaseColor,
                        center = c,
                    ),
                    startAngle = 180f,
                    sweepAngle = 180f * anim,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                val a = Math.toRadians((180f + 180f * anim).toDouble())
                val r = d / 2f
                val tip = Offset(c.x + (r * Math.cos(a)).toFloat(), c.y + (r * Math.sin(a)).toFloat())
                drawCircle(Color.White.copy(alpha = 0.25f), stroke * 0.55f, tip)
                drawCircle(Color.White, stroke * 0.32f, tip)
                drawCircle(phaseColor, stroke * 0.17f, tip)
            }

            val rr = d / 2f - stroke - 8f
            for (i in 0..20) {
                val ang = Math.toRadians(180.0 + 9.0 * i)
                val major = i % 5 == 0
                val len = if (major) 12f else 6f
                val p1 = Offset(c.x + (rr * Math.cos(ang)).toFloat(), c.y + (rr * Math.sin(ang)).toFloat())
                val p2 = Offset(c.x + ((rr - len) * Math.cos(ang)).toFloat(), c.y + ((rr - len) * Math.sin(ang)).toFloat())
                drawLine(if (major) LineStrong else Line, p1, p2, strokeWidth = if (major) 3f else 2f, cap = StrokeCap.Round)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 6.dp)) {
            Text(fmtMbps(shown), fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 46.sp, color = Text1)
            Text("Mbps", fontFamily = Mono, fontSize = 11.sp, letterSpacing = 1.4.sp, color = phaseColor)
        }
    }
}

@Composable
internal fun NetworkKpiStrip(
    pingMs: Int,
    downMbps: Float,
    upMbps: Float,
    running: Boolean,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Bg2)
            .border(1.dp, Line, RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KpiCell("PING", if (pingMs > 0) "${pingMs} ms" else "—", Modifier.weight(1f), running)
        KpiCell("UNDUH", if (downMbps > 0f) String.format("%.1f", downMbps) else "—", Modifier.weight(1f), running)
        KpiCell("UNGGAH", if (upMbps > 0f) String.format("%.1f", upMbps) else "—", Modifier.weight(1f), running)
    }
}

@Composable
private fun KpiCell(label: String, value: String, modifier: Modifier, live: Boolean) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Bg1)
            .border(1.dp, if (live) Accent.copy(alpha = 0.35f) else Line, RoundedCornerShape(10.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontFamily = Mono, fontSize = 11.sp, color = Text3, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Text1, maxLines = 1)
    }
}
