package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import java.io.File
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable
internal fun AppBackground(settings: AppSettings, content: @Composable BoxScope.() -> Unit) {
    val ctx = LocalContext.current
    val mediaFile = remember(settings.bgFile, settings.bgType) {
        if (settings.bgType == BgType.GRID || settings.bgFile.isBlank()) null
        else File(ctx.filesDir, settings.bgFile).takeIf { it.exists() }
    }
    val step = with(LocalDensity.current) { 46.dp.toPx() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Bg0)
            .then(if (mediaFile == null) Modifier.drawBehind { drawDefaultBackdrop(step) } else Modifier),
    ) {
        if (mediaFile != null) BackgroundLayer(settings.bgType, mediaFile, settings.bgDim)
        CompositionLocalProvider(LocalBgActive provides (mediaFile != null)) { content() }
    }
}
