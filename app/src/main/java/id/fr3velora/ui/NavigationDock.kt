package id.fr3velora

import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Dock(
    selected: Int,
    account: CloudAccountUiState,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    DockShell(modifier) {
        DockItem(
            icon = Ic.Dashboard,
            label = "Host",
            selected = selected == 0,
            onClick = { onSelect(0) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            icon = Ic.Globe,
            label = "Site",
            selected = selected == 1,
            onClick = { onSelect(1) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            icon = Ic.Wifi,
            label = "Net",
            selected = selected == 2,
            onClick = { onSelect(2) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            icon = Ic.Terminal,
            label = "Shell",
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
            icon = Ic.Dashboard,
            label = "Beranda",
            selected = selected == 0,
            onClick = { onSelect(0) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            icon = Ic.Code,
            label = "Studio",
            selected = selected == 1,
            onClick = { onSelect(1) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            icon = Ic.Settings,
            label = "Setelan",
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
            icon = Ic.Dashboard,
            label = "Beranda",
            selected = selected == 0,
            onClick = { onSelect(0) },
            modifier = Modifier.weight(1f),
        )
        DockItem(
            icon = Ic.Settings,
            label = "Setelan",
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
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val activeBg = LocalBgActive.current
    val topBg = if (activeBg) Bg1.copy(alpha = 0.90f) else Bg1
    val bottomBg = if (activeBg) Bg2.copy(alpha = 0.95f) else Bg2

    Row(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .pixelFrame(Frame, shadow = 4.dp)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(topBg, bottomBg)))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

@Composable
private fun DockItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) Accent else Text2
    val bg = if (selected) Accent.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent
    val border = if (selected) Accent.copy(alpha = 0.45f) else androidx.compose.ui.graphics.Color.Transparent

    Column(
        modifier
            .clip(RectangleShape)
            .background(bg)
            .then(
                if (selected) Modifier.pixelBorder(border)
                else Modifier,
            )
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AppIcon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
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
    val tint = if (selected) Accent else Text2
    val bg = if (selected) Accent.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent
    val border = if (selected) Accent.copy(alpha = 0.45f) else LineStrong

    val bitmapState = produceState<ImageBitmap?>(initialValue = null, key1 = account.email) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val f = java.io.File(ctx.filesDir, "avatar_${account.email.hashCode()}.img")
                if (f.exists()) {
                    android.graphics.BitmapFactory.decodeFile(f.path)?.asImageBitmap()
                } else {
                    null
                }
            }.getOrNull()
        }
    }
    val bmp: ImageBitmap? = bitmapState.value

    Column(
        modifier
            .clip(RectangleShape)
            .background(bg)
            .then(
                if (selected) Modifier.pixelBorder(Accent.copy(alpha = 0.45f))
                else Modifier,
            )
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .size(20.dp)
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
                    modifier = Modifier.size(20.dp).clip(RectangleShape),
                )
            } else {
                AppIcon(
                    imageVector = Ic.User,
                    contentDescription = "Profil",
                    tint = tint,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Text(
            "PROFIL",
            style = Type.micro,
            color = tint,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
