package id.fr3velora

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Dock(
    selected: Int,
    account: CloudAccountUiState,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val bg = if (LocalBgActive.current) Bg1.copy(alpha = 0.86f) else Bg1

    Row(
        modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, LineStrong, shape)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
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
private fun DockItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) Accent else Text2
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        AppIcon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            label,
            color = tint,
            fontSize = 9.sp,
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
    val borderColor = if (selected) Accent else LineStrong

    // Ambil bitmap avatar dari cache/akun. Gunakan produceState agar aman dari blocked call.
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
    val bitmap by bitmapState

    // FIX: Smart cast tidak bisa langsung pada delegated property (`bitmap`),
    // jadi salin ke variabel lokal dulu.
    val bmp: ImageBitmap? = bitmap

    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Bg2)
                .border(1.5.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "Profil",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(24.dp).clip(CircleShape),
                )
            } else {
                AppIcon(
                    imageVector = Ic.User,
                    contentDescription = "Profil",
                    tint = tint,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Text(
            "Profil",
            color = tint,
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}