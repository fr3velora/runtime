package id.fr3velora

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

private const val SEGMENTS = 20

/** Layar di depan halaman saat mengunduh, dengan hitungan 0 sampai 100%. */
@Composable
internal fun DownloadOverlay() {
    val item by DownloadProgress.state.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf<DownloadItem?>(null) }
    var hidden by remember { mutableStateOf(false) }

    LaunchedEffect(item) {
        val current = item
        if (current != null) {
            shown = current
        } else {
            // Jeda singkat: angka sempat sampai 100 dan layar tidak berkedip antar file.
            delay(800)
            shown = null
            hidden = false
        }
    }

    val data = shown ?: return
    if (hidden) return
    val finished = item == null
    val target = when {
        finished && data.percent >= 0 -> data.percent
        else -> data.percent.coerceAtLeast(0)
    }
    val percent by animateIntAsState(target, tween(350), label = "download")

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xE60C0B14))
            // Telan sentuhan supaya halaman di belakang tidak ikut tertekan.
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .pixelFrame(Frame)
                .background(Bg1)
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("MENGUNDUH", color = Accent, fontFamily = TechFont, fontSize = 14.sp, letterSpacing = 3.sp)
            Text(
                if (data.percent < 0) "%.1f MB".format(data.bytes / 1048576.0) else "$percent%",
                color = Text1,
                fontFamily = TechFont,
                fontSize = 44.sp,
            )
            Row(Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(SEGMENTS) { i ->
                    val on = data.percent >= 0 && percent * SEGMENTS >= (i + 1) * 100
                    val color = when {
                        !on -> Bg2
                        i < 10 -> Success
                        i < 16 -> Accent
                        else -> Danger
                    }
                    Box(Modifier.weight(1f).height(14.dp).background(color))
                }
            }
            Text(data.name, color = Text2, fontSize = 12.sp, maxLines = 2)
            Text(
                data.status,
                color = if (data.status.startsWith("Koneksi terganggu")) Accent else Text3,
                fontSize = 11.sp,
                maxLines = 3,
            )
            Text(
                "SEMBUNYIKAN",
                color = Text3,
                fontFamily = TechFont,
                fontSize = 12.sp,
                modifier = Modifier.clickable { hidden = true }.padding(8.dp),
            )
        }
    }
}
