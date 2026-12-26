package id.fr3velora
import androidx.compose.ui.graphics.RectangleShape
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Bayangan keras, garis luar gelap, lalu garis berwarna: bingkai gaya piksel. */
internal fun Modifier.pixelFrame(color: Color, shadow: Dp = 4.dp): Modifier = this
    .padding(end = shadow, bottom = shadow)
    .drawBehind {
        val d = shadow.toPx()
        drawRect(Shadow, topLeft = Offset(d, d), size = size)
    }
    .border(2.dp, Shadow, RectangleShape)
    .padding(2.dp)
    .border(2.dp, color, RectangleShape)
    .drawWithContent {
        drawContent()
        bolts()
    }

/** Bingkai piksel tanpa mengubah ukuran: garis gelap, garis warna, dan bayangan dalam. */
internal fun DrawScope.bolts(center: Color = Accent) {
    // Baut hanya untuk kotak yang cukup besar, supaya chip kecil tidak penuh.
    if (size.width < 80.dp.toPx() || size.height < 36.dp.toPx()) return
    val outer = 7.dp.toPx()
    val inner = 3.dp.toPx()
    val inset = 6.dp.toPx()
    for (x in listOf(inset, size.width - inset - outer)) {
        for (y in listOf(inset, size.height - inset - outer)) {
            drawRect(Shadow, topLeft = Offset(x, y), size = Size(outer, outer))
            val pad = (outer - inner) / 2
            drawRect(center, topLeft = Offset(x + pad, y + pad), size = Size(inner, inner))
        }
    }
}

internal fun Modifier.pixelBorder(color: Color): Modifier = drawWithContent {
    drawContent()
    val w = 2.dp.toPx()
    fun frame(inset: Float, c: Color) = drawRect(
        c,
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2, size.height - inset * 2),
        style = Stroke(w),
    )
    frame(w / 2, Shadow)
    frame(w * 1.5f, color)
    drawRect(Shadow, topLeft = Offset(0f, size.height - w * 2), size = Size(size.width, w))
    drawRect(Shadow, topLeft = Offset(size.width - w * 2, 0f), size = Size(w, size.height))
    bolts()
}

@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    glow: Color? = null,
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {

    Box(
        modifier
            .fillMaxWidth()
            .pixelFrame(glow ?: Frame)
            .background(if (LocalBgActive.current) Bg1.copy(alpha = 0.9f) else Bg1),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(if (compact) 14.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
            content = content,
        )
    }
}

@Composable
internal fun Kicker(text: String, color: Color = Accent) {
    Text(
        text.uppercase(),
        color = color,
        fontFamily = TechFont,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 2.sp,
    )
}

@Composable
internal fun IconBadge(icon: ImageVector, tint: Color, size: Dp = 38.dp) {
    val shape = RectangleShape
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(tint.copy(alpha = 0.10f))
            .pixelBorder(tint.copy(alpha = 0.32f)),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.47f))
    }
}

@Composable
internal fun rememberLoop(ms: Int): State<Float> {
    val t = rememberInfiniteTransition(label = "loop")
    return t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(ms, easing = LinearEasing)),
        label = "v",
    )
}

@Composable
internal fun PulseDot(color: Color, pulse: Boolean) {
    val a = if (pulse) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(
            initialValue = 1f,
            targetValue = 0.3f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "a",
        )
    } else {
        null
    }
    Box(
        Modifier
            .size(7.dp)
            .graphicsLayer { alpha = a?.value ?: 1f }
            .clip(RectangleShape)
            .background(color),
    )
}

@Composable
internal fun Pill(text: String, color: Color, pulse: Boolean = false, icon: ImageVector? = null) {
    Row(
        Modifier
            .clip(RectangleShape)
            .background(color.copy(alpha = 0.12f))
            .pixelBorder(color.copy(alpha = 0.4f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            AppIcon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
        } else {
            PulseDot(color, pulse)
        }
        Text(text, color = color, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.4.sp)
    }
}

@Composable
internal fun ScreenHeader(kicker: String, title: String, subtitle: String, trailing: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Kicker(kicker)
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Text1)
            Text(subtitle, fontSize = 12.sp, color = Text2)
        }
        trailing?.invoke()
    }
}

@Composable
internal fun SectionHead(icon: ImageVector, title: String, subtitle: String, tint: Color = Accent, compact: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 12.dp)) {
        IconBadge(icon, tint, size = if (compact) 32.dp else 38.dp)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = if (compact) 14.sp else 15.sp, fontWeight = FontWeight.SemiBold, color = Text1)
            Text(subtitle, fontSize = if (compact) 12.sp else 13.sp, color = Text2, lineHeight = 17.sp)
        }
    }
}

@Composable
internal fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
}

@Composable
internal fun SmallAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    val shape = RectangleShape
    Box(
        Modifier
            .size(40.dp)
            .pixelFrame(LineStrong, 3.dp)
            .background(Bg3)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(icon, contentDescription = description, tint = Text1, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun GhostButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Text1,
    compact: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(if (compact) 44.dp else 50.dp).pixelFrame(if (enabled) LineStrong else Line, 3.dp),
        shape = RectangleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Bg3,
            contentColor = tint,
            disabledContainerColor = Bg2,
            disabledContentColor = Text3,
        ),
        contentPadding = PaddingValues(horizontal = if (compact) 12.dp else 14.dp),
    ) {
        AppIcon(icon, contentDescription = null, modifier = Modifier.size(if (compact) 14.dp else 16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = if (compact) 12.sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun Banner(icon: ImageVector, text: String, color: Color) {
    val shape = RectangleShape
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color.copy(alpha = 0.1f))
            .pixelBorder(color.copy(alpha = 0.35f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppIcon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(text, fontSize = 12.sp, color = Text1, modifier = Modifier.weight(1f))
    }
}

internal fun tunnelColor(t: TunnelStatus): Color = when (t) {
    TunnelStatus.CONNECTED -> Success
    TunnelStatus.STARTING, TunnelStatus.RECONNECTING -> Warning
    TunnelStatus.NO_BINARY -> Danger
    TunnelStatus.NO_TOKEN, TunnelStatus.STOPPED -> Text3
}

internal fun humanSize(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "%.1f KB".format(b / 1024.0)
    else -> "%.1f MB".format(b / 1048576.0)
}

internal fun isIgnoringBattery(ctx: Context): Boolean =
    ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

@SuppressLint("BatteryLife")
internal fun requestIgnoreBattery(ctx: Context) {
    AppLock.suspendOnce()
    runCatching {
        ctx.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")),
        )
    }
}

@Composable
internal fun PipeNode(icon: ImageVector, label: String, color: Color) {
    val shape = RectangleShape
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(56.dp)
                .clip(shape)
                .background(Bg2)
                .pixelBorder(color.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        }
        Text(label, fontFamily = Mono, fontSize = 10.sp, color = Text2, maxLines = 1)
    }
}

private const val PIPE_TILE_LEN_DP = 90f

private fun buildPipeWaveTile(density: Density, seed: Long): Path {
    var s = seed
    fun rnd(): Float {
        s = (s * 9301 + 49297) % 233280
        return s / 233280f
    }
    val amps = floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f, 3f, 5f, 7f)
    val path = Path()
    path.moveTo(0f, 0f)
    var dir = 1f
    with(density) {
        val tileLenPx = PIPE_TILE_LEN_DP.dp.toPx()
        var x = 0f
        while (x < tileLenPx) {
            val segW = ((2 + (rnd() * 4).toInt()) * 1.05f).dp.toPx()
            val amp = amps[(rnd() * amps.size).toInt().coerceIn(0, amps.size - 1)].dp.toPx()
            val sharp = rnd() > 0.4f
            if (rnd() > 0.7f) dir *= -1f
            val midX = x + segW / 2f
            val endX = x + segW
            val peakY = -dir * amp
            if (sharp) {
                path.lineTo(midX, peakY)
                path.lineTo(endX, 0f)
            } else {
                path.quadraticBezierTo(midX, peakY, endX, 0f)
            }
            x = endX
            dir *= -1f
        }
    }
    return path
}

@Composable
internal fun PipeWire(live: Boolean, color: Color, modifier: Modifier) {
    val density = LocalDensity.current
    val tilePath = remember(density) { buildPipeWaveTile(density, seed = 21) }
    val tileLenPx = remember(density) { with(density) { PIPE_TILE_LEN_DP.dp.toPx() } }

    val offsetPx = if (live) {
        val t = rememberInfiniteTransition(label = "wire-flow")
        t.animateFloat(
            initialValue = 0f,
            targetValue = tileLenPx,
            animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
            label = "offset",
        )
    } else null

    Canvas(modifier.height(56.dp)) {
        val pad = 8.dp.toPx()
        val y = size.height / 2
        if (offsetPx == null) {
            drawLine(
                color = color.copy(alpha = 0.25f),
                start = Offset(pad, y),
                end = Offset(size.width - pad, y),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        } else {
            drawLine(
                color = color.copy(alpha = 0.18f),
                start = Offset(pad, y),
                end = Offset(size.width - pad, y),
                strokeWidth = 1.dp.toPx(),
            )
            val span = size.width - pad * 2
            val tilesAhead = (span / tileLenPx).toInt() + 2
            val flowing = Path()
            for (i in -2..tilesAhead) {
                flowing.addPath(tilePath, Offset(pad + i * tileLenPx + offsetPx.value, y))
            }
            clipRect(left = pad, top = 0f, right = size.width - pad, bottom = size.height) {
                drawPath(
                    flowing,
                    color.copy(alpha = 0.85f),
                    style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

@Composable
internal fun SetupReadyStrip(
    tokenReady: Boolean,
    linuxReady: Boolean,
    loggedIn: Boolean,
    listenerOn: Boolean,
    onOpenToken: () -> Unit = {},
    onOpenLinux: () -> Unit = {},
    onOpenAccount: () -> Unit = {},
    onOpenListener: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val items = listOf(
        Triple("Token", tokenReady, onOpenToken),
        Triple("Linux", linuxReady, onOpenLinux),
        Triple("Akun", loggedIn, onOpenAccount),
        Triple("Listener", listenerOn, onOpenListener),
    )
    val done = items.count { it.second }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RectangleShape)
            .background(Bg2)
            .pixelBorder(Line)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                "STATUS SETUP",
                fontFamily = Mono,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp,
                color = BracketGold,
            )
            Text("$done/4 SIAP", style = Type.monoValue, color = if (done == 4) Success else Text2)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (label, ok, onClick) ->
                val c = if (ok) Success else Text3
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RectangleShape)
                        .background(c.copy(alpha = 0.10f))
                        .pixelBorder(c.copy(alpha = 0.35f))
                        .clickable(onClick = onClick)
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(8.dp).clip(RectangleShape).background(c))
                    Spacer(Modifier.height(6.dp))
                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (ok) Text1 else Text2)
                }
            }
        }
        if (done < 4) {
            Text(
                "Ketuk item yang belum siap untuk membuka setelan terkait.",
                style = Type.caption,
            )
        }
    }
}

@Composable
internal fun CollapsibleGroup(
    title: String,
    subtitle: String,
    icon: ImageVector,
    initiallyOpen: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RectangleShape)
                .background(Bg2)
                .pixelBorder(Line)
                .clickable { open = !open }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconBadge(icon, Accent, size = 34.dp)
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Text1)
                Text(subtitle, fontSize = 12.sp, color = Text2)
            }
            Text(if (open) "Sembunyi" else "Buka", fontSize = 12.sp, color = Accent, fontWeight = FontWeight.SemiBold)
        }
        AnimatedVisibility(visible = open) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}


@Composable
internal fun LiveStatusBadge(
    label: String = "LIVE",
    live: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val c = if (live) Success else Text3
    Row(
        modifier
            .pixelBorder(c.copy(alpha = 0.85f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).clip(RectangleShape).background(c))
        Text(
            label.uppercase(),
            fontFamily = TechFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 1.1.sp,
            color = c,
        )
    }
}


@Composable
internal fun RoleOutlineBadge(label: String, modifier: Modifier = Modifier) {
    if (label.isBlank()) return
    Text(
        label.uppercase(),
        modifier = modifier
            .pixelBorder(Text1.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        fontFamily = Mono,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 1.4.sp,
        color = Text1,
    )
}


@Composable
internal fun BrandTitleText(text: String, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = 22.sp) {
    Text(
        text.uppercase(),
        modifier = modifier,
        fontFamily = TechFont,
        fontWeight = FontWeight.Bold,
        fontSize = size,
        letterSpacing = 3.sp,
        color = Text1,
        maxLines = 1,
    )
}


// --- Motif "bracket" (kotak kecil di sudut + judul berpagar) untuk beranda ---

@Composable
internal fun CornerMarks(color: Color, modifier: Modifier = Modifier, inset: Dp = 7.dp, mark: Dp = 6.dp) {
    Box(modifier) {
        Box(Modifier.align(Alignment.TopStart).padding(inset).size(mark).background(Shadow).padding(2.dp).background(color))
        Box(Modifier.align(Alignment.TopEnd).padding(inset).size(mark).background(Shadow).padding(2.dp).background(color))
        Box(Modifier.align(Alignment.BottomStart).padding(inset).size(mark).background(Shadow).padding(2.dp).background(color))
        Box(Modifier.align(Alignment.BottomEnd).padding(inset).size(mark).background(Shadow).padding(2.dp).background(color))
    }
}

@Composable
internal fun BracketHeader(title: String, color: Color = BracketGold, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(6.dp).background(color))
            Box(Modifier.size(6.dp).background(Text3.copy(alpha = 0.5f)))
        }
        Text(
            title.uppercase(),
            fontFamily = TechFont,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.6.sp,
            color = color,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(6.dp).background(Text3.copy(alpha = 0.5f)))
            Box(Modifier.size(6.dp).background(color))
        }
    }
}

@Composable
internal fun CreditBar(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Box(
        modifier
            .fillMaxWidth()
            .pixelBorder(LineStrong)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 12.sp,
            color = Text2,
            maxLines = 1,
            fontWeight = FontWeight.Medium,
        )
    }
}
