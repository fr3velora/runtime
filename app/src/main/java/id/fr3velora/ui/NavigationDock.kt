package id.fr3velora

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Tinggi & ukuran ikon tetap (tidak berubah saat selected) supaya semua tombol dock
// selalu sejajar rata, tidak ada yang kelihatan naik/melar ke atas saat dipilih.
// 48dp supaya tetap muat di dalam dock bar yang paling pendek (56dp - padding vertikal)
// saat layar lebar (landscape).
private val DockItemHeight = 48.dp
private val DockIconSize = 21.dp

@Composable
internal fun Dock(
    selected: Int,
    account: CloudAccountUiState,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    DockShell(modifier) {
        DockItem(
            pixelIcon = DockIconKind.HOST,
            label = "Host",
            targetBiome = PixelBiome.LAGOON,
            selected = selected == 0,
            onClick = { onSelect(0) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            pixelIcon = DockIconKind.SITE,
            label = "Site",
            targetBiome = PixelBiome.WOODLAND,
            selected = selected == 1,
            onClick = { onSelect(1) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            pixelIcon = DockIconKind.NET,
            label = "Net",
            targetBiome = PixelBiome.CRYSTAL,
            selected = selected == 2,
            onClick = { onSelect(2) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            pixelIcon = DockIconKind.SHELL,
            label = "Shell",
            targetBiome = PixelBiome.HEARTH,
            selected = selected == 3,
            onClick = { onSelect(3) },
            modifier = Modifier.weight(1f),
        )
        DockAvatarItem(
            account = account,
            selected = selected == 4,
            onClick = { onSelect(4) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun StudioDock(
    selected: Int,
    account: CloudAccountUiState,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    DockShell(modifier) {
        DockItem(
            pixelIcon = DockIconKind.HOST,
            label = "Beranda",
            targetBiome = PixelBiome.FORGE,
            selected = selected == 0,
            onClick = { onSelect(0) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            pixelIcon = DockIconKind.STUDIO,
            label = "Studio",
            targetBiome = PixelBiome.FORGE,
            selected = selected == 1,
            onClick = { onSelect(1) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            pixelIcon = DockIconKind.SETTINGS,
            label = "Setelan",
            targetBiome = PixelBiome.AUTUMN,
            selected = selected == 2,
            onClick = { onSelect(2) },
            modifier = Modifier.weight(1f),
        )
        DockAvatarItem(
            account = account,
            selected = selected == 3,
            onClick = { onSelect(3) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun ListenerDock(
    selected: Int,
    account: CloudAccountUiState,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    DockShell(modifier) {
        DockItem(
            pixelIcon = DockIconKind.LISTENER,
            label = "Beranda",
            targetBiome = PixelBiome.MARKET,
            selected = selected == 0,
            onClick = { onSelect(0) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            pixelIcon = DockIconKind.SETTINGS,
            label = "Setelan",
            targetBiome = PixelBiome.AUTUMN,
            selected = selected == 1,
            onClick = { onSelect(1) },
            modifier = Modifier.weight(1f),
        )
        DockAvatarItem(
            account = account,
            selected = selected == 2,
            onClick = { onSelect(2) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DockShell(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val activeBg = LocalBgActive.current
    val biome = LocalCurrentBiome.current
    val spec = biome.spec
    val isWide = rememberIsLandscapeLayout()

    val frameCol by animateColorAsState(spec.border, tween(420), label = "dockFrame")
    val accentCol by animateColorAsState(spec.accent, tween(420), label = "dockAccent")
    val topCol by animateColorAsState(
        if (activeBg) spec.surfaceTop.copy(alpha = 0.92f) else spec.surfaceTop,
        tween(420),
        label = "dockTop",
    )
    val botCol by animateColorAsState(
        if (activeBg) spec.surfaceBottom.copy(alpha = 0.96f) else spec.surfaceBottom,
        tween(420),
        label = "dockBot",
    )

    Box(
        modifier = modifier
            .then(if (isWide) Modifier.widthIn(max = 560.dp) else Modifier)
            .fillMaxWidth()
            .padding(end = 3.dp, bottom = 3.dp)
            .drawBehind {
                val d = 3.dp.toPx()
                drawRect(Shadow.copy(alpha = 0.90f), topLeft = Offset(d, d), size = size)
            }
            .border(1.5.dp, frameCol.copy(alpha = 0.95f), RectangleShape)
            .background(Brush.verticalGradient(listOf(topCol, botCol))),
    ) {
        // Subtle top biome accent rail
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(accentCol.copy(alpha = 0.78f))
                .align(Alignment.TopCenter),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(if (isWide) 56.dp else 64.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            content = content,
        )
        // Tiny wooden corner studs
        WoodlandCornerFrame(cornerSize = 10.dp)
    }
}

@Composable
private fun DockItem(
    pixelIcon: DockIconKind,
    label: String,
    targetBiome: PixelBiome,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val itemAccent = targetBiome.spec.accent
    val tint by animateColorAsState(if (selected) itemAccent else Text2, tween(260), label = "tabTint")
    val bg by animateColorAsState(
        if (selected) itemAccent.copy(alpha = 0.16f) else Color.Transparent,
        tween(260),
        label = "tabBg",
    )
    val border by animateColorAsState(
        if (selected) itemAccent.copy(alpha = 0.65f) else Color.Transparent,
        tween(260),
        label = "tabBorder",
    )
    val scale by animateFloatAsState(
        if (selected) 1.04f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "tabScale",
    )

    // Tinggi kotak dikunci sama persis untuk semua tombol (aktif ataupun tidak),
    // dan tidak ada lagi translationY ke atas — jadi tombol aktif tetap sejajar
    // rata dengan 4 tombol lainnya, tidak naik/melar ke atas.
    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(DockItemHeight)
            .clip(RectangleShape)
            .background(bg)
            .then(if (selected) Modifier.pixelBorder(border) else Modifier)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DockPixelIcon(
            kind = pixelIcon,
            modifier = Modifier.size(DockIconSize),
            alpha = if (selected) 1f else 0.78f,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label.uppercase(),
            style = Type.micro,
            color = tint,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun DockAvatarItem(
    account: CloudAccountUiState,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val itemAccent = PixelBiome.SAKURA.spec.accent
    val tint by animateColorAsState(if (selected) itemAccent else Text2, tween(260), label = "avTint")
    val bg by animateColorAsState(
        if (selected) itemAccent.copy(alpha = 0.16f) else Color.Transparent,
        tween(260),
        label = "avBg",
    )
    val border by animateColorAsState(
        if (selected) itemAccent.copy(alpha = 0.65f) else LineStrong,
        tween(260),
        label = "avBorder",
    )
    val scale by animateFloatAsState(
        if (selected) 1.04f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "avScale",
    )

    val bitmapState = produceState<ImageBitmap?>(initialValue = null, key1 = account.email) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(ctx.filesDir, "avatar_${account.email.hashCode()}.img")
                if (f.exists()) {
                    BitmapFactory.decodeFile(f.path)?.asImageBitmap()
                } else {
                    null
                }
            }.getOrNull()
        }
    }
    val bmp: ImageBitmap? = bitmapState.value

    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(DockItemHeight)
            .clip(RectangleShape)
            .background(bg)
            .then(if (selected) Modifier.pixelBorder(itemAccent.copy(alpha = 0.65f)) else Modifier)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(DockIconSize)
                .clip(RectangleShape)
                .background(Bg2)
                .pixelBorder(border),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "Profil",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(DockIconSize).clip(RectangleShape),
                )
            } else {
                DockPixelIcon(
                    kind = DockIconKind.PROFILE,
                    modifier = Modifier.size(18.dp),
                    alpha = if (selected) 1f else 0.8f,
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            "PROFIL",
            style = Type.micro,
            color = tint,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
