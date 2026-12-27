package id.fr3velora

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.io.File

@Composable
internal fun AppBackground(
    settings: AppSettings,
    biome: PixelBiome = PixelBiome.LAGOON,
    content: @Composable BoxScope.() -> Unit,
) {
    val ctx = LocalContext.current
    val mediaFile = remember(settings.bgFile, settings.bgType) {
        if (settings.bgType == BgType.GRID || settings.bgFile.isBlank()) null
        else File(ctx.filesDir, settings.bgFile).takeIf { it.exists() }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Bg0),
    ) {
        if (mediaFile != null) {
            BackgroundLayer(settings.bgType, mediaFile, settings.bgDim)
        } else {
            BiomeAmbientBackdrop(biome = biome, modifier = Modifier.fillMaxSize())
        }
        CompositionLocalProvider(
            LocalBgActive provides (mediaFile != null),
            LocalCurrentBiome provides biome,
        ) {
            content()
        }
    }
}
