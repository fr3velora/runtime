package id.fr3velora

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileScreen(
    vm: MainViewModel,
    onOpenSettings: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val account by CloudSync.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val locked by AppLock.locked.collectAsStateWithLifecycle()

    // PERBAIKAN ERROR BARIS 459:
    // `image` adalah delegated property (`by produceState`), sehingga Kotlin tidak bisa smart-cast langsung.
    // Solusi: salin ke variabel lokal non-delegated sebelum dicek null.
    val image by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = account.email,
    ) {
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
    val avatarBitmap: ImageBitmap? = image

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        ScreenHeader(
            kicker = "PROFIL & AKUN",
            title = "Profil",
            subtitle = "Kelola akun cloud, sinkronisasi, dan keamanan lokal",
            trailing = {
                SmallAction(
                    icon = Icons.Default.Settings,
                    description = "Buka setelan",
                    onClick = onOpenSettings,
                )
            },
        )

        // Kartu identitas / avatar
        Panel(glow = if (account.loggedIn) Accent else null) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Bg2)
                        .border(1.5.dp, if (account.loggedIn) Accent else LineStrong, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap,
                            contentDescription = "Foto profil",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        AppIcon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Foto profil",
                            tint = if (account.loggedIn) Accent else Text2,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (account.loggedIn) {
                            account.email?.ifBlank { "Akun Fr3velora" } ?: "Akun Fr3velora"
                        } else {
                            "Belum login"
                        },
                        color = Text1,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (account.loggedIn) {
                            "Sinkronisasi cloud aktif"
                        } else {
                            "Masuk untuk menyinkronkan preferensi umum"
                        },
                        color = Text2,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(
                            text = if (account.loggedIn) "TERHUBUNG" else "LOKAL",
                            color = if (account.loggedIn) Success else Text3,
                            pulse = account.syncing,
                            icon = Ic.Cloud,
                        )
                        if (locked) {
                            Pill(
                                text = "TERKUNCI",
                                color = Warning,
                                icon = Icons.Default.Lock,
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

            account.error?.let { err ->
                Divider()
                Banner(
                    icon = Icons.Default.Warning,
                    text = err,
                    color = Danger,
                )
            }
        }

        // Ringkasan sinkronisasi — memakai FlowRow (API eksperimental, sudah di-opt-in)
        Panel {
            SectionHead(
                icon = Ic.Cloud,
                title = "Sinkronisasi cloud",
                subtitle = "Preferensi umum yang dibagikan antar perangkat",
            )

            // PERBAIKAN ERROR BARIS 305:
            // Penggunaan FlowRow membutuhkan @OptIn(ExperimentalLayoutApi::class) di atas composable.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SyncTag("Port server", "localhost:${settings.port}", Success)
                SyncTag("Domain", settings.domain.ifBlank { "Belum diatur" }, if (settings.domain.isNotBlank()) Success else Text3)
                SyncTag("Mulai otomatis", if (settings.autoStart) "Aktif" else "Mati", if (settings.autoStart) Accent else Text3)
                SyncTag("Token tunnel", if (settings.token.isNotBlank()) "Tersimpan" else "Kosong", if (settings.token.isNotBlank()) Success else Warning)
                SyncTag("PIN / Biometrik", if (locked) "Aktif" else "Tidak", if (locked) Accent else Text3)
            }

            Divider()

            Text(
                "Token, PIN/biometrik, perintah startup, folder, dan file media latar tetap tersimpan lokal di perangkat ini dan tidak ikut disalin ke akun.",
                color = Text3,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }

        // Aksi akun
        Panel {
            SectionHead(
                icon = Icons.Default.AccountCircle,
                title = "Aksi akun",
                subtitle = "Kelola sesi login dan pilihan sinkronisasi",
            )

            if (account.syncChoiceRequired) {
                Banner(
                    icon = Icons.Default.Info,
                    text = "Terdapat perbedaan data akun dan perangkat. Pilih sumber preferensi di dialog yang muncul.",
                    color = Warning,
                )
                Spacer(Modifier.height(4.dp))
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GhostButton(
                    text = if (account.loggedIn) "Kelola akun" else "Masuk akun",
                    icon = Icons.Default.Email,
                    onClick = {
                        if (account.syncChoiceRequired) {
                            CloudSync.resolveSyncChoice(ctx, true)
                        } else {
                            PopupFeedbackBus.show("Gunakan menu login di Setelan")
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                GhostButton(
                    text = "Setelan",
                    icon = Icons.Default.Settings,
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                )
            }

            if (account.loggedIn) {
                GhostButton(
                    text = "Pertahankan data perangkat",
                    icon = Icons.Default.CheckCircle,
                    onClick = { CloudSync.resolveSyncChoice(ctx, false) },
                    modifier = Modifier.fillMaxWidth(),
                    tint = Text1,
                )
            }
        }

        // Info perangkat & keamanan lokal
        Panel {
            SectionHead(
                icon = Icons.Default.Lock,
                title = "Keamanan & perangkat",
                subtitle = "Data lokal yang tidak ikut disinkronkan",
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("Status layar kunci", if (locked) "Terkunci" else "Terbuka")
                InfoRow("Penyimpanan lokal", ctx.filesDir.absolutePath)
                InfoRow("Versi aplikasi", "Fr3velora ${settings.brandTitle.ifBlank { "Host" }}")
            }
        }

        CreditBar("Fr3velora • Profil & Sinkronisasi")
    }
}

@Composable
private fun SyncTag(label: String, value: String, color: Color) {
    Column(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            label.uppercase(),
            color = Text3,
            fontFamily = Mono,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
        Text(
            value,
            color = color,
            fontFamily = Mono,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Text2, fontSize = 11.sp)
        Text(
            value,
            color = Text1,
            fontSize = 11.sp,
            fontFamily = Mono,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}