package id.fr3velora

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.fr3velora.service.PaymentNotificationListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun ProfileScreen(
    vm: MainViewModel,
    currentMode: AppMode = AppMode.HOST,
    onSelectHost: () -> Unit = {},
    onSelectStudio: () -> Unit = {},
    onSelectListener: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by CloudSync.state.collectAsStateWithLifecycle()
    var listenerOn by remember { mutableStateOf(PaymentNotificationListener.enabled(ctx)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        listenerOn = PaymentNotificationListener.enabled(ctx)
    }

    val image by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = account.email,
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(ctx.filesDir, "avatar_${account.email.hashCode()}.img")
                if (f.exists()) BitmapFactory.decodeFile(f.path)?.asImageBitmap() else null
            }.getOrNull()
        }
    }
    val avatarBitmap: ImageBitmap? = image

    val isWide = rememberIsLandscapeLayout()
    val sakura = PixelBiome.SAKURA.spec

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (isWide) 20.dp else 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(
            kicker = "PROFIL & AKUN",
            title = "Profil",
            subtitle = "Akun Google yang terhubung ke web Fr3velora",
            trailing = {
                Pill(
                    text = when (currentMode) {
                        AppMode.HOST -> "HOST"
                        AppMode.STUDIO -> "STUDIO"
                        AppMode.LISTENER -> "LISTENER"
                    },
                    color = when (currentMode) {
                        AppMode.HOST -> sakura.accent
                        AppMode.STUDIO -> PixelBiome.FORGE.spec.accent
                        AppMode.LISTENER -> if (listenerOn) Success else Warning
                    },
                    pulse = currentMode == AppMode.LISTENER && listenerOn,
                )
            },
        )

        // Moonlit Sakura Grove atmospheric pixel banner
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (isWide) 84.dp else 96.dp)
                .clip(RectangleShape)
                .pixelBorder(sakura.border),
        ) {
            Image(
                painter = painterResource(R.drawable.profile_banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            WoodlandCornerFrame(cornerSize = 14.dp)
        }

        // ===== 4 TOMBOL PINDAH HALAMAN & SETELAN =====
        Panel(compact = true, glow = sakura.border) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ProfileTopButton(
                    icon = Ic.Dashboard,
                    label = "Host",
                    active = currentMode == AppMode.HOST,
                    activeColor = Accent,
                    onClick = onSelectHost,
                    modifier = Modifier.weight(1f),
                )
                ProfileTopButton(
                    icon = Ic.Package,
                    label = "Studio",
                    active = currentMode == AppMode.STUDIO,
                    activeColor = Accent,
                    onClick = onSelectStudio,
                    modifier = Modifier.weight(1f),
                )
                ProfileTopButton(
                    icon = Ic.Zap,
                    label = "Listener",
                    active = currentMode == AppMode.LISTENER,
                    activeColor = if (listenerOn) Success else Warning,
                    dotColor = if (listenerOn) Success else null,
                    onClick = onSelectListener,
                    modifier = Modifier.weight(1f),
                )
                ProfileTopButton(
                    icon = Ic.Settings,
                    label = "Setelan",
                    active = false,
                    activeColor = Accent,
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Panel(glow = if (account.loggedIn) Accent else null) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(60.dp)
                        .clip(RectangleShape)
                        .background(Bg2)
                        .pixelBorder(if (account.loggedIn) Accent else LineStrong),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap,
                            contentDescription = "Foto profil",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RectangleShape),
                        )
                    } else {
                        AppIcon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Foto profil",
                            tint = if (account.loggedIn) Accent else Text2,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (account.loggedIn) {
                            account.userName?.ifBlank { null }
                                ?: account.email?.ifBlank { null }
                                ?: "Akun Fr3velora"
                        } else {
                            "Belum masuk"
                        },
                        style = Type.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (account.loggedIn) {
                            account.email?.takeIf { it.isNotBlank() } ?: "Terhubung ke fr3velora.xyz"
                        } else {
                            "Masuk dengan Google untuk sinkronisasi akun web"
                        },
                        style = Type.caption,
                        color = Text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(
                            text = when {
                                account.loggedIn && account.offline -> "OFFLINE"
                                account.loggedIn -> "TERHUBUNG"
                                else -> "LOKAL"
                            },
                            color = when {
                                account.loggedIn && account.offline -> Warning
                                account.loggedIn -> Success
                                else -> Text3
                            },
                            pulse = account.syncing,
                            icon = Ic.Cloud,
                        )
                        if (account.loggedIn && account.vipActive == true) {
                            Pill(
                                text = account.vipPlan?.uppercase()?.ifBlank { "VIP" } ?: "VIP",
                                color = Accent,
                            )
                        }
                    }
                }
            }

            if (account.syncing) {
                Divider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppIcon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        "Menyinkronkan data akun…",
                        color = Text2,
                        fontSize = 11.sp,
                    )
                }
            }

            account.message?.let { msg ->
                Divider()
                Text(
                    text = msg,
                    color = Text2,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }

            account.error?.let { err ->
                Divider()
                Banner(
                    icon = Icons.Default.Warning,
                    text = err,
                    color = Danger,
                )
            }

            Divider()

            if (!account.loggedIn) {
                Button(
                    onClick = { CloudSync.beginLogin(ctx) },
                    enabled = !account.busy,
                    shape = RectangleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF1F1F1F),
                        disabledContainerColor = Bg2,
                        disabledContentColor = Text3,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .pixelBorder(LineStrong),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_google_g),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (account.busy) "Membuka login Google…" else "Masuk dengan Google",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GhostButton(
                        text = if (account.syncing) "Menyinkronkan…" else "Sinkronkan",
                        icon = Icons.Default.Refresh,
                        onClick = { scope.launch { CloudSync.syncNow(ctx) } },
                        enabled = !account.syncing && !account.busy,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(
                        text = "Keluar",
                        icon = Icons.AutoMirrored.Filled.ExitToApp,
                        onClick = { CloudSync.logout() },
                        enabled = !account.busy,
                        tint = Danger,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (account.loggedIn && account.syncChoiceRequired) {
            Panel {
                Banner(
                    icon = Icons.Default.Info,
                    text = "Terdapat perbedaan preferensi antara akun web dan perangkat ini. Pilih sumber data yang ingin dipakai.",
                    color = Warning,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GhostButton(
                        text = "Pakai cloud",
                        icon = Ic.Cloud,
                        onClick = { CloudSync.resolveSyncChoice(ctx, true) },
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(
                        text = "Pakai lokal",
                        icon = Icons.Default.CheckCircle,
                        onClick = { CloudSync.resolveSyncChoice(ctx, false) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

    }
}

@Composable
private fun ProfileTopButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    dotColor: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (active) activeColor else Text2
    val bg = if (active) activeColor.copy(alpha = 0.14f) else Bg0.copy(alpha = 0.72f)
    val border = if (active) activeColor.copy(alpha = 0.80f) else Line

    Column(
        modifier
            .clip(RectangleShape)
            .background(bg, RectangleShape)
            .pixelBorder(border)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RectangleShape)
                    .background(if (active) activeColor.copy(alpha = 0.16f) else Bg2)
                    .pixelBorder(if (active) activeColor.copy(alpha = 0.45f) else LineStrong),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (dotColor != null) {
                Box(
                    Modifier
                        .size(7.dp)
                        .background(dotColor, RectangleShape),
                )
            }
        }
        Text(
            text = label.uppercase(),
            style = Type.micro,
            color = if (active) activeColor else Text1,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}