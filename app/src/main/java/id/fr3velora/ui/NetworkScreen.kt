package id.fr3velora
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.roundToInt

@Composable
fun NetworkScreen() {
    val vm: NetViewModel = viewModel()
    val conn by vm.conn.collectAsStateWithLifecycle()
    val dev by vm.device.collectAsStateWithLifecycle()
    val rx by vm.rx.collectAsStateWithLifecycle()
    val tx by vm.tx.collectAsStateWithLifecycle()
    val sp by vm.speed.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        vm.startSampling()
        onDispose { vm.stopSampling() }
    }

    val running = sp.phase == Phase.PING || sp.phase == Phase.DOWN || sp.phase == Phase.UP
    val typeColor = if (conn.online) Success else Danger
    val isWide = rememberIsLandscapeLayout()
    val crystal = PixelBiome.CRYSTAL.spec

    val speedTestBlock: @Composable () -> Unit = {
        BiomePanel(biome = PixelBiome.CRYSTAL, title = "Tes Kecepatan", accentOverride = if (running) Accent else crystal.accent) {
            SectionHead(Ic.Gauge, "Tes Kecepatan", "Ukur performa koneksi saat ini", tint = if (running) Accent else crystal.accent)
            PhaseStepper(sp.phase)
            Gauge(value = sp.live, phase = sp.phase, running = running)
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0", fontFamily = Mono, fontSize = 11.sp, color = Text3)
                Text("500 Mbps", fontFamily = Mono, fontSize = 11.sp, color = Text3)
            }

            if (sp.phase == Phase.DONE) {
                val (t, c) = rating(sp.downMbps)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Pill(t, c, icon = Ic.CircleCheck)
                }
            }
            if (sp.phase == Phase.ERROR) {
                Banner(Ic.Alert, sp.error ?: "Tes gagal", Danger)
            }

            PrimaryActionButton(
                text = if (running) sp.phase.label.lowercase().replaceFirstChar { it.uppercase() } + "…" else "Mulai Tes",
                icon = Ic.Zap,
                container = crystal.accent,
                content = Ink,
                enabled = !running,
                onClick = { vm.runTest() },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ResultCard(Ic.ArrowDown, Success, "Unduh", fmtMbps(sp.downMbps), "Mbps", Modifier.weight(1f), big = true)
                ResultCard(Ic.ArrowUp, Warning, "Unggah", fmtMbps(sp.upMbps), "Mbps", Modifier.weight(1f), big = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ResultCard(Ic.Activity, Accent, "Ping", if (sp.pingMs >= 0) "${sp.pingMs}" else "—", "ms", Modifier.weight(1f), big = false)
                ResultCard(Ic.Hash, crystal.accentAlt, "Jitter", if (sp.jitterMs >= 0) "${sp.jitterMs}" else "—", "ms", Modifier.weight(1f), big = false)
            }

            if (sp.ip.isNotBlank() || sp.isp.isNotBlank()) {
                BiomeTwigDivider()
                if (sp.ip.isNotBlank()) InfoRow("IP publik", sp.ip)
                if (sp.isp.isNotBlank()) InfoRow("Penyedia", sp.isp)
                if (sp.city.isNotBlank()) InfoRow("Lokasi", sp.city)
            }
        }
    }

    val trafficBlock: @Composable () -> Unit = {
        Panel(glow = Success) {
            SectionHead(Ic.Activity, "Lalu Lintas Langsung", "Trafik perangkat · diperbarui tiap detik", tint = Success)
            TrafficRow("Unduh", Ic.ArrowDown, Success, rx)
            Divider()
            TrafficRow("Unggah", Ic.ArrowUp, Warning, tx)
        }
    }

    val detailBlock: @Composable () -> Unit = {
        Panel(glow = typeColor) {
            SectionHead(Ic.Wifi, "Detail Koneksi", "Jaringan dan konfigurasi aktif", tint = typeColor)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(Ic.Wifi, typeColor)
                Column(Modifier.weight(1f)) {
                    Text(conn.type, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Text1)
                    Text(
                        if (conn.online) conn.localIp else "Tidak ada jaringan aktif",
                        fontSize = 11.sp,
                        color = Text2,
                        fontFamily = Mono,
                    )
                }
                if (conn.type == "Wi-Fi") SignalBars(conn.signalDbm, signalLabel(conn.signalDbm).second)
            }
            Divider()
            InfoRow("DNS", conn.dns)
            if (conn.type == "Wi-Fi") {
                InfoRow("Kecepatan link", if (conn.linkMbps > 0) "${conn.linkMbps} Mbps" else "—")
                val (lbl, c) = signalLabel(conn.signalDbm)
                InfoRow("Sinyal", if (conn.signalDbm != 0) "${conn.signalDbm} dBm · $lbl" else "—", c)
                InfoRow("Frekuensi", conn.bandLabel)
            }
            if (conn.online) {
                InfoRow("Estimasi sistem", "↓ ${conn.downKbps / 1000} · ↑ ${conn.upKbps / 1000} Mbps")
                InfoRow("Kuota berbayar", if (conn.metered) "Ya" else "Tidak", if (conn.metered) Warning else Text1)
            }
        }
    }

    val deviceBlock: @Composable () -> Unit = {
        Panel(glow = crystal.accentAlt) {
            SectionHead(Ic.Phone, "Perangkat", "Spesifikasi dan kondisi sistem · ${dev.name}", tint = crystal.accentAlt)

            val ramUsed = (dev.ramTotal - dev.ramFree).coerceAtLeast(0)
            val storUsed = (dev.storTotal - dev.storFree).coerceAtLeast(0)
            val ramFrac = if (dev.ramTotal > 0) ramUsed.toFloat() / dev.ramTotal else 0f
            val storFrac = if (dev.storTotal > 0) storUsed.toFloat() / dev.storTotal else 0f
            val battFrac = if (dev.battPct >= 0) dev.battPct / 100f else 0f

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ring("RAM", "${(ramFrac * 100).roundToInt()}%", "${humanSize(ramUsed.toLong())} / ${humanSize(dev.ramTotal.toLong())}", ramFrac, crystal.accent, Modifier.weight(1f))
                Ring("Penyimpanan", "${(storFrac * 100).roundToInt()}%", "${humanSize(storUsed.toLong())} / ${humanSize(dev.storTotal.toLong())}", storFrac, Warning, Modifier.weight(1f))
                Ring(
                    if (dev.charging) "Mengisi" else "Baterai",
                    if (dev.battPct >= 0) "${dev.battPct}%" else "—",
                    if (dev.battPct >= 0) "%.1f °C".format(dev.battTemp) else "",
                    battFrac,
                    if (dev.battPct in 0..20 && !dev.charging) Danger else Success,
                    Modifier.weight(1f),
                )
            }

            Divider()
            InfoRow("Chipset", dev.hardware)
            InfoRow("Arsitektur", dev.abi)
            InfoRow("Core CPU", dev.cores.toString())
            InfoRow("Layar", dev.screen)
            if (dev.refresh > 0) InfoRow("Refresh rate", "${dev.refresh} Hz")
            InfoRow("Aktif sejak boot", dev.uptime)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (isWide) 20.dp else 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScreenHeader(
            kicker = "NETWORK CONSOLE",
            title = "Network",
            subtitle = "Konektivitas dan performa perangkat",
            trailing = { Pill(if (conn.online) "ONLINE" else "OFFLINE", typeColor, pulse = conn.online) },
        )
        if (isWide) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Reveal(0) { HeroCard(dev, conn, rx.lastOrNull() ?: 0f, tx.lastOrNull() ?: 0f) }
                    Reveal(2) { speedTestBlock() }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Reveal(1) { NetworkKpiStrip(sp.pingMs, sp.downMbps, sp.upMbps, running) }
                    Reveal(3) { trafficBlock() }
                    Reveal(4) { detailBlock() }
                    Reveal(5) { deviceBlock() }
                }
            }
        } else {
            Reveal(0) { HeroCard(dev, conn, rx.lastOrNull() ?: 0f, tx.lastOrNull() ?: 0f) }
            Reveal(1) { NetworkKpiStrip(sp.pingMs, sp.downMbps, sp.upMbps, running) }
            Reveal(2) { speedTestBlock() }
            Reveal(3) { trafficBlock() }
            Reveal(4) { detailBlock() }
            Reveal(5) { deviceBlock() }
        }
    }
}
