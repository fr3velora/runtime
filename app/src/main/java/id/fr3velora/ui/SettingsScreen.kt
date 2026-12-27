package id.fr3velora

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun SettingsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val account by CloudSync.state.collectAsStateWithLifecycle()
    val locked by AppLock.locked.collectAsStateWithLifecycle()
    val bgBusy by vm.bgBusy.collectAsStateWithLifecycle()

    // State lokal form server & tunnel
    var portInput by remember(s.port) { mutableStateOf(s.port.toString()) }
    var domainInput by remember(s.domain) { mutableStateOf(s.domain) }
    var tokenInput by remember(s.token) { mutableStateOf(s.token) }
    var brandInput by remember(s.brandTitle) { mutableStateOf(s.brandTitle) }
    var taglineInput by remember(s.brandTagline) { mutableStateOf(s.brandTagline) }
    var liveInput by remember(s.liveLabel) { mutableStateOf(s.liveLabel) }

    // State lokal izin sistem
    var battOk by remember { mutableStateOf(isIgnoringBattery(ctx)) }
    var notifAllowed by remember { mutableStateOf(PopupNotification.isAllowed(ctx)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        battOk = isIgnoringBattery(ctx)
        notifAllowed = PopupNotification.isAllowed(ctx)
    }

    val portDirty = portInput != s.port.toString()
    val domainDirty = domainInput != s.domain
    val tokenDirty = tokenInput != s.token
    val brandDirty = brandInput != s.brandTitle
    val taglineDirty = taglineInput != s.brandTagline
    val liveDirty = liveInput != s.liveLabel
    val anyDirty = portDirty || domainDirty || tokenDirty || brandDirty || taglineDirty || liveDirty

    val isWide = rememberIsLandscapeLayout()

    val mascotCard: @Composable () -> Unit = {
        val active by HostState.serviceActive.collectAsStateWithLifecycle()
        BiomePanel(biome = PixelBiome.AUTUMN, title = "Maskot & Animasi Skeleton") {
            SectionHead(
                icon = Ic.Zap,
                title = "Maskot & animasi skeleton",
                subtitle = "Uji gerakan tulang 2D, pedang, sihir, dan alat dev",
                tint = PixelBiome.AUTUMN.spec.accent,
            )
            PixelAnimeStudioPreview(powered = active)
        }
    }

    val serverPanel: @Composable () -> Unit = {
        Panel(glow = if (anyDirty) Accent else null) {
            SectionHead(
                icon = Ic.Server,
                title = "Server lokal & tunnel",
                subtitle = "Port host, domain publik, dan token Cloudflare",
            )

            Field(
                value = portInput,
                onChange = { portInput = it.filter(Char::isDigit).take(5) },
                label = "Port lokal",
                icon = Ic.Server,
                placeholder = "8080",
                compact = true,
            )

            Field(
                value = domainInput,
                onChange = { domainInput = it.trim() },
                label = "Domain publik",
                icon = Ic.Globe,
                placeholder = "contoh.trycloudflare.com",
                compact = true,
            )

            Field(
                value = tokenInput,
                onChange = { tokenInput = it.trim() },
                label = "Token tunnel",
                icon = Ic.Lock,
                placeholder = "Token Cloudflare",
                visual = PasswordVisualTransformation(),
                compact = true,
            )

            // Tombol buka pengaturan sistem Android (pengganti referensi 'Link' yang error)
            GhostButton(
                text = "Buka pengaturan jaringan perangkat",
                icon = Ic.External,
                onClick = {
                    runCatching {
                        ctx.startActivity(
                            Intent(AndroidSettings.ACTION_WIRELESS_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                compact = true,
            )

            Divider()

            SectionHead(
                icon = Ic.Settings,
                title = "Identitas tampilan",
                subtitle = "Judul, tagline, dan label live di beranda",
                compact = true,
            )

            Field(
                value = brandInput,
                onChange = { brandInput = it },
                label = "Judul brand",
                icon = Ic.Settings,
                placeholder = "FR3VELORA",
                compact = true,
            )

            Field(
                value = taglineInput,
                onChange = { taglineInput = it },
                label = "Tagline",
                icon = Ic.Settings,
                placeholder = "Host · Tunnel · Terminal",
                compact = true,
            )

            Field(
                value = liveInput,
                onChange = { liveInput = it.uppercase() },
                label = "Label live",
                icon = Ic.Activity,
                placeholder = "LIVE",
                compact = true,
            )

            if (anyDirty) {
                Banner(
                    icon = Ic.Alert,
                    text = "Ada perubahan yang belum disimpan.",
                    color = Warning,
                )
            }

            if (anyDirty) {
                PrimaryActionButton(
                    text = "Simpan perubahan",
                    icon = Ic.Save,
                    container = Accent,
                    content = Ink,
                    onClick = {
                        val newPort = portInput.toIntOrNull()?.coerceIn(1, 65535) ?: s.port
                        vm.save(
                            port = newPort,
                            token = tokenInput.trim(),
                            domain = domainInput.trim(),
                            startupCommand = s.startupCommand,
                            startupDirectory = s.startupDirectory,
                        )
                        vm.setBranding(
                            brandTitle = brandInput,
                            brandTagline = taglineInput,
                            welcomeText = s.welcomeText,
                            roleLabel = s.roleLabel,
                            creditLine = s.creditLine,
                            liveLabel = liveInput,
                        )
                        PopupFeedbackBus.show("Setelan disimpan")
                    },
                )
            } else {
                GhostButton(
                    text = "Tersimpan",
                    icon = Ic.Check,
                    enabled = false,
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                    tint = Success,
                    compact = true,
                )
            }
        }
    }

    val extraPanels: @Composable () -> Unit = {
        // ===== 1.5 BUILD & PREVIEW VIA GITHUB =====
        Reveal(1) {
            CiSettingsPanel()
        }

        // ===== 2. LATAR APLIKASI =====
        BackgroundPanel(s = s, vm = vm)

        // ===== 3. AKUN & SINKRONISASI =====
        Panel {
            SectionHead(
                icon = Ic.Cloud,
                title = "Akun & sinkronisasi",
                subtitle = "Preferensi umum yang dibagikan antar perangkat",
            )

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (account.loggedIn) account.email?.ifBlank { "Akun aktif" } ?: "Akun aktif" else "Belum login",
                    color = Text1,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Pill(
                    text = if (account.loggedIn) "TERHUBUNG" else "LOKAL",
                    color = if (account.loggedIn) Success else Text3,
                    pulse = account.syncing,
                    icon = Ic.Cloud,
                )
            }

            account.error?.let { err ->
                Banner(icon = Ic.Alert, text = err, color = Danger)
            }

            if (account.syncChoiceRequired) {
                Banner(
                    icon = Ic.Alert,
                    text = "Pilih sumber preferensi: data akun atau data perangkat ini.",
                    color = Warning,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GhostButton(
                        text = "Pakai akun",
                        icon = Ic.Cloud,
                        onClick = { CloudSync.resolveSyncChoice(ctx, true) },
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                    GhostButton(
                        text = "Pakai perangkat",
                        icon = Ic.Phone,
                        onClick = { CloudSync.resolveSyncChoice(ctx, false) },
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                }
            }
        }

        // ===== 4. IZIN SISTEM & BATERAI =====
        Panel(glow = if (!battOk) Warning else null) {
            SectionHead(
                icon = Ic.Battery,
                title = "Izin sistem & baterai",
                subtitle = "Pastikan host tetap berjalan di background",
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Optimasi baterai", color = Text2, fontSize = 12.sp)
                Pill(
                    text = if (battOk) "DIKECUALIKAN" else "AKTIF",
                    color = if (battOk) Success else Warning,
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Notifikasi popup", color = Text2, fontSize = 12.sp)
                Pill(
                    text = if (notifAllowed) "DIIZINKAN" else "BELUM",
                    color = if (notifAllowed) Success else Warning,
                )
            }

            if (!battOk) {
                GhostButton(
                    text = "Izinkan jalan di background",
                    icon = Ic.Power,
                    onClick = { requestIgnoreBattery(ctx) },
                    modifier = Modifier.fillMaxWidth(),
                    tint = Warning,
                )
            }
        }

        // ===== 5. KEAMANAN & DATA LOKAL =====
        Panel {
            SectionHead(
                icon = Ic.Lock,
                title = "Keamanan & data lokal",
                subtitle = "Tidak ikut disinkronkan ke akun",
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Status layar kunci", color = Text2, fontSize = 12.sp)
                Text(
                    if (locked) "Terkunci" else "Terbuka",
                    color = if (locked) Accent else Text2,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Divider()

            GhostButton(
                text = "Bersihkan log diagnostik",
                icon = Ic.Trash,
                onClick = {
                    LogBus.clear()
                    PopupFeedbackBus.show("Log dibersihkan")
                },
                modifier = Modifier.fillMaxWidth(),
                tint = Danger,
                compact = true,
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (isWide) 20.dp else 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Reveal(0) {
            ScreenHeader(
                kicker = "SETELAN",
                title = "Pengaturan",
                subtitle = "Server lokal, tunnel, akun, latar, dan izin sistem",
                trailing = {
                    Pill(
                        text = if (account.loggedIn) "CLOUD" else "LOKAL",
                        color = if (account.loggedIn) Success else PixelBiome.AUTUMN.spec.accent,
                        pulse = account.loggedIn,
                    )
                },
            )
        }
        if (isWide) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Reveal(0) { mascotCard() }
                    serverPanel()
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    extraPanels()
                }
            }
        } else {
            Reveal(0) { mascotCard() }
            serverPanel()
            extraPanels()
        }
        CreditBar("Fr3velora • Pengaturan")
    }
}