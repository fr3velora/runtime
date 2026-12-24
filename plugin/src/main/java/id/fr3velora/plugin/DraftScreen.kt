package id.fr3velora.plugin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.fr3velora.*

/*
 * Kanvas preview. Edit bebas di sini.
 * Penting: komponen yang dipanggil dari host (Panel, Dashboard, dll.) memakai versi
 * yang TERPASANG. Kalau mau mengubah isinya, salin kodenya ke file ini dengan nama baru.
 */
@Composable
internal fun DraftScreen(host: PluginHost) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Panel(glow = Accent) {
            SectionHead(Ic.Zap, "Halo dari plugin.dex", "Ubah teks ini, push, lalu muat ulang")
            Text("Port host: ${host.vm.settings.value.port}", color = Text2, fontSize = 13.sp)
            GhostButton(
                text = "Coba tombol",
                icon = Ic.Check,
                onClick = { PopupFeedbackBus.show("Plugin jalan") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
