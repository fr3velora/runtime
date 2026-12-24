package id.fr3velora
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun LiveMonitor() {
    val context = LocalContext.current
    val distro by Distro.state.collectAsStateWithLifecycle()
    val service by HostState.serviceActive.collectAsStateWithLifecycle()
    val tunnel by HostState.tunnel.collectAsStateWithLifecycle()
    val connectedSince by HostState.connectedSince.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val samples = remember { mutableStateListOf<Float>() }
    var readout by remember { mutableStateOf(readLiveReadout(context, null)) }

    LaunchedEffect(refreshKey) {
        while (true) {
            val cpu = sampleCpuPercent()
            readout = readLiveReadout(context, cpu)
            if (cpu != null) {
                samples.add(cpu)
                while (samples.size > 28) samples.removeAt(0)
            }
            delay(1750)
        }
    }

    val cursorTransition = rememberInfiniteTransition(label = "monitorCursor")
    val cursorAlpha by cursorTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "monitorCursorAlpha",
    )
    val scan = rememberLoop(3600).value
    val now = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(readout.updatedAt))
    val heapPercent = readout.heapUsed * 100f / readout.heapLimit
    val distroText = when (val state = distro) {
        DistroState.NotInstalled -> "Belum disiapkan"
        DistroState.Ready -> "Siap digunakan"
        is DistroState.Installing -> state.step
        is DistroState.Failed -> "Gagal menyiapkan Linux"
    }
    val tunnelTint = tunnelColor(tunnel)
    val shellShape = RoundedCornerShape(18.dp)

    Column(
        Modifier.fillMaxWidth().clip(shellShape).background(TerminalBg)
            .border(1.dp, LineStrong, shellShape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Danger))
            Box(Modifier.size(8.dp).clip(CircleShape).background(Warning))
            Box(Modifier.size(8.dp).clip(CircleShape).background(Success))
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("fr3velora://system/monitor", fontFamily = Mono, fontSize = 10.sp, color = Text2)
                Text("LIVE  $now", fontFamily = Mono, fontSize = 9.sp, color = Success)
            }
            SmallAction(Ic.Refresh, "Perbarui data sekarang") { refreshKey++ }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterPill("PERANGKAT", selected == 0, Ic.Phone) { selected = 0 }
            FilterPill("APLIKASI", selected == 1, Ic.Terminal) { selected = 1 }
            FilterPill("LAYANAN", selected == 2, Ic.Cloud) { selected = 2 }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("root@fr3velora:~$ ", fontFamily = Mono, fontSize = 11.sp, color = Success)
            Text("monitor --live", fontFamily = Mono, fontSize = 11.sp, color = Text1)
            Text("  ▌", fontFamily = Mono, fontSize = 11.sp, color = Accent, modifier = Modifier.graphicsLayer { alpha = cursorAlpha })
        }

        when (selected) {
            0 -> {
                MetricLine("CPU host Android", readout.cpuPercent?.let { "%.0f%%".format(it) } ?: "N/A", readout.cpuPercent?.div(100f), "Pembacaan aktual dari /proc/stat", Success)
                MetricLine("Baterai", readout.batteryPercent?.let { "$it%" } ?: "N/A", readout.batteryPercent?.div(100f), if (readout.charging) "Sedang mengisi daya" else "Tidak sedang mengisi daya", Accent)
                MetricLine("Suhu dan thermal", readout.batteryTemperature?.let { "${"%.1f".format(it)} C" } ?: readout.thermal, readout.batteryTemperature?.let { (it / 50f).coerceIn(0f, 1f) }, "Status perangkat  ${readout.thermal}", if (readout.thermal == "Kritis" || readout.thermal == "Darurat" || readout.thermal == "Panas") Danger else Warning)
                MonitorTextLine("UPTIME PERANGKAT", formatUptime(readout.uptimeMillis), "Waktu sejak Android terakhir menyala")
            }
            1 -> {
                MetricLine("Heap aplikasi", "${formatBytes(readout.heapUsed)} / ${formatBytes(readout.heapLimit)}", heapPercent / 100f, "Pemakaian memori proses aplikasi Fr3velora", Accent)
                MonitorTextLine("LINGKUNGAN LINUX", distroText, "Status root filesystem yang dipantau aplikasi")
                MonitorTextLine("PERANGKAT", readout.device.ifBlank { "Tidak diketahui" }, "Android ${readout.android}  ${readout.architecture}")
            }
            else -> {
                MonitorStatusLine("SERVER LOKAL", if (service) "AKTIF" else "TIDAK AKTIF", if (service) "Layanan Fr3velora sedang berjalan" else "Layanan Fr3velora sedang berhenti", if (service) Success else Text3)
                MonitorStatusLine("CLOUDFLARE TUNNEL", tunnel.label.uppercase(), "Status dibaca langsung dari koneksi tunnel", tunnelTint)
                MonitorTextLine("DURASI KONEKSI", connectedSince?.let { formatUptime((System.currentTimeMillis() - it).coerceAtLeast(0)) } ?: "Belum terhubung", "Waktu sejak tunnel terakhir tersambung")
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("CPU ACTIVITY", fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = Text3, modifier = Modifier.weight(1f))
                Text("Sampel aktual", fontFamily = Mono, fontSize = 9.sp, color = Text3)
            }
            CpuSparkline(samples.toList(), scan)
        }

        Text(
            "Data diperbarui berkala dari perangkat. Nilai yang tidak dapat dibaca akan ditandai N A.",
            fontSize = 10.sp,
            lineHeight = 15.sp,
            color = Text3,
        )
    }
}

@Composable
internal fun MetricLine(label: String, value: String, progress: Float?, detail: String, tint: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label.uppercase(), fontFamily = Mono, fontSize = 9.sp, color = Text3, modifier = Modifier.weight(1f))
            Text(value, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tint)
        }
        Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(LineStrong)) {
            if (progress != null) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(5.dp).background(tint))
            }
        }
        Text(detail, fontSize = 10.sp, lineHeight = 14.sp, color = Text3)
    }
}

@Composable
internal fun MonitorTextLine(label: String, value: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontFamily = Mono, fontSize = 9.sp, color = Text3)
        Text(value, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Text1)
        Text(detail, fontSize = 10.sp, lineHeight = 14.sp, color = Text3)
    }
}

@Composable
internal fun MonitorStatusLine(label: String, value: String, detail: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        PulseDot(tint, pulse = tint == Success || tint == Warning)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, fontFamily = Mono, fontSize = 9.sp, color = Text3)
            Text(detail, fontSize = 10.sp, lineHeight = 14.sp, color = Text2)
        }
        Text(value, fontFamily = Mono, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tint)
    }
}

@Composable
internal fun CpuSparkline(values: List<Float>, scan: Float) {
    Canvas(Modifier.fillMaxWidth().height(58.dp)) {
        val left = 2.dp.toPx()
        val right = size.width - 2.dp.toPx()
        val top = 4.dp.toPx()
        val bottom = size.height - 4.dp.toPx()
        val path = Path()
        if (values.isNotEmpty()) {
            values.forEachIndexed { index, value ->
                val x = if (values.size == 1) left else left + (right - left) * index / (values.size - 1)
                val y = bottom - (bottom - top) * value.coerceIn(0f, 100f) / 100f
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Success, style = Stroke(width = 2.dp.toPx()))
        }
        val scanX = left + (right - left) * scan
        drawLine(Accent.copy(alpha = 0.38f), Offset(scanX, top), Offset(scanX, bottom), strokeWidth = 1.dp.toPx())
        drawCircle(Accent.copy(alpha = 0.8f), radius = 2.5.dp.toPx(), center = Offset(scanX, top + 2.dp.toPx()))
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes < 1024L * 1024L -> "%.0f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
