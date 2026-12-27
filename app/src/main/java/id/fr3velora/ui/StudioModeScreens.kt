package id.fr3velora

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class BuiltApkEntry(
    val file: File,
    val buildDir: File,
    val sizeBytes: Long,
    val modifiedAt: Long,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudioHomeScreen(
    onOpenEditor: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    val prefs = remember { app.getSharedPreferences("studio", Context.MODE_PRIVATE) }

    var treeUri by remember { mutableStateOf(prefs.getString("tree", null)) }
    var jdkReady by remember { mutableStateOf(File(DevPackBootstrap.devtools(ctx), "jdk-17/bin/java").isFile) }
    var report by remember { mutableStateOf<ProjectReport?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var builtApks by remember { mutableStateOf<List<BuiltApkEntry>>(emptyList()) }
    var deviceHealth by remember { mutableStateOf(StudioDeviceChecker.inspect(ctx)) }
    var toolchainBusy by remember { mutableStateOf(false) }
    var toolchainStep by remember { mutableStateOf<String?>(null) }

    suspend fun reloadApks() {
        builtApks = withContext(Dispatchers.IO) { listBuiltApks(ctx) }
    }

    suspend fun scanProject(uriRaw: String?) {
        if (uriRaw.isNullOrBlank()) {
            report = null
            return
        }
        scanning = true
        report = runCatching {
            ProjectInspector.inspectTree(ctx, Uri.parse(uriRaw))
        }.getOrNull()
        scanning = false
    }

    LaunchedEffect(treeUri) {
        reloadApks()
        scanProject(treeUri)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        treeUri = prefs.getString("tree", null)
        jdkReady = File(DevPackBootstrap.devtools(ctx), "jdk-17/bin/java").isFile
        deviceHealth = StudioDeviceChecker.inspect(ctx)
        scope.launch { reloadApks() }
    }

    val folderName = remember(treeUri) {
        treeUri?.let { raw ->
            runCatching {
                DocumentFile.fromTreeUri(ctx, Uri.parse(raw))?.name
            }.getOrNull()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ===== 0. HERO CARD STUDIO =====
        Reveal(0) {
            StudioHeroCard(
                jdkReady = jdkReady,
                hasProject = treeUri != null,
                folderName = folderName,
            )
        }

        // ===== 1. STATISTIK CEPAT =====
        Reveal(1) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StudioStatBox(
                    label = "FILE KOTLIN",
                    value = report?.kotlinFileCount?.toString() ?: if (scanning) "…" else "-",
                    sub = if (report?.hasGradle == true) "Gradle OK" else "Workspace",
                    color = Accent,
                    modifier = Modifier.weight(1f),
                )
                StudioStatBox(
                    label = "HASIL APK",
                    value = builtApks.size.toString(),
                    sub = builtApks.firstOrNull()?.let { formatBytes(it.sizeBytes) } ?: "Kosong",
                    color = if (builtApks.isNotEmpty()) Success else Text3,
                    modifier = Modifier.weight(1f),
                )
                StudioStatBox(
                    label = "JDK 17",
                    value = if (jdkReady) "SIAP" else "BELUM",
                    sub = "Kotlin ${ProjectInspector.HOST_KOTLIN}",
                    color = if (jdkReady) Success else Warning,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // ===== 1b. SPEK & KOMPATIBILITAS HP =====
        Reveal(1) {
            StudioDeviceHealthPanel(
                health = deviceHealth,
                onRefresh = {
                    deviceHealth = StudioDeviceChecker.inspect(ctx)
                    PopupFeedbackBus.show("Spek HP diperbarui")
                },
            )
        }

        // ===== 2. PROYEK AKTIF & INSPEKSI =====
        Reveal(2) {
            Panel(glow = Accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(Modifier.weight(1f)) {
                        SectionHead(
                            icon = Ic.Code,
                            title = "Workspace & inspeksi",
                            subtitle = folderName ?: if (treeUri != null) "Folder terpilih" else "Belum ada proyek terbuka",
                        )
                    }
                    if (treeUri != null) {
                        SmallAction(
                            icon = Ic.Refresh,
                            description = "Scan ulang proyek",
                            onClick = { scope.launch { scanProject(treeUri) } },
                        )
                    }
                }

                if (scanning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = Accent,
                        trackColor = Line,
                    )
                }

                report?.let { r ->
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Pill(
                            text = if (r.hasKotlinSources) "${r.kotlinFileCount} KT" else "NO KT",
                            color = if (r.hasKotlinSources) Success else Warning,
                        )
                        Pill(
                            text = if (r.hasGradle) "GRADLE" else "NO GRADLE",
                            color = if (r.hasGradle) Success else Text3,
                        )
                        Pill(
                            text = if (r.hasAndroidManifest) "MANIFEST" else "NO MANIFEST",
                            color = if (r.hasAndroidManifest) Success else Text3,
                        )
                        r.detectedKotlinVersion?.let { v ->
                            Pill(text = "KT $v", color = Accent)
                        }
                    }

                    if (r.issues.isNotEmpty()) {
                        Banner(
                            icon = Ic.Alert,
                            text = r.issues.first(),
                            color = Danger,
                        )
                    } else if (r.warnings.isNotEmpty()) {
                        Banner(
                            icon = Ic.Alert,
                            text = r.warnings.first(),
                            color = Warning,
                        )
                    }
                }

                if (treeUri == null) {
                    Banner(
                        icon = Ic.Folder,
                        text = "Ketuk tombol di bawah untuk membuka Editor Studio lalu pilih folder proyek Android/Kotlin.",
                        color = Frame,
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PrimaryActionButton(
                        text = if (treeUri != null) "Buka Editor & Build" else "Pilih Proyek",
                        icon = Ic.Code,
                        container = Accent,
                        content = Ink,
                        onClick = onOpenEditor,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(
                        text = "Setelan",
                        icon = Ic.Settings,
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(0.65f),
                        tint = Accent,
                    )
                }
            }
        }

        // ===== 3. HASIL BUILD APK =====
        Reveal(3) {
            Panel(glow = if (builtApks.isNotEmpty()) Success else null) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(Modifier.weight(1f)) {
                        SectionHead(
                            icon = Ic.Package,
                            title = "Hasil build APK",
                            subtitle = "Install atau bagikan APK yang sudah dikompilasi",
                            tint = if (builtApks.isNotEmpty()) Success else Accent,
                        )
                    }
                    Pill(
                        text = "${builtApks.size} FILE",
                        color = if (builtApks.isNotEmpty()) Success else Text3,
                    )
                }

                if (builtApks.isEmpty()) {
                    Banner(
                        icon = Ic.Package,
                        text = "Belum ada file APK. Buka Editor Studio dan ketuk ikon Paket untuk memulai build APK.",
                        color = Frame,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        builtApks.take(6).forEach { entry ->
                            BuiltApkCard(
                                entry = entry,
                                onInstall = {
                                    runCatching {
                                        ctx.startActivity(ApkBuildPipeline.installIntent(ctx, entry.file))
                                    }.onFailure { err ->
                                        PopupFeedbackBus.show("Gagal membuka installer: ${err.message.orEmpty()}", isError = true)
                                    }
                                },
                                onShare = {
                                    runCatching {
                                        val uri = FileProvider.getUriForFile(
                                            ctx,
                                            "${ctx.packageName}.build.provider",
                                            entry.file,
                                        )
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/vnd.android.package-archive"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        ctx.startActivity(
                                            Intent.createChooser(share, "Bagikan ${entry.file.name}")
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }.onFailure { err ->
                                        PopupFeedbackBus.show("Gagal membagikan APK: ${err.message.orEmpty()}", isError = true)
                                    }
                                },
                                onDelete = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            entry.buildDir.deleteRecursively()
                                        }
                                        reloadApks()
                                        PopupFeedbackBus.show("${entry.file.name} dihapus")
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // ===== 4. TOOLCHAIN & DEVPACK =====
        Reveal(4) {
            Panel {
                SectionHead(
                    icon = Ic.Hammer,
                    title = "Toolchain & DevPack",
                    subtitle = "Komponen kompilasi Kotlin, Compose & Android SDK",
                )

                StudioInfoRow("DevPack", DevPackBootstrap.DEVPACK_VERSION)
                Divider()
                StudioInfoRow("Kotlin Host", ProjectInspector.HOST_KOTLIN)
                Divider()
                StudioInfoRow("Compose BOM", ProjectInspector.HOST_COMPOSE_BOM)
                Divider()
                StudioInfoRow("Target SDK", "${ProjectInspector.HOST_MIN_SDK} → ${ProjectInspector.HOST_COMPILE_SDK}")

                if (toolchainBusy) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = Accent,
                        trackColor = Line,
                    )
                    toolchainStep?.let {
                        Text(it, color = Accent, fontSize = 11.sp)
                    }
                }

                if (!jdkReady) {
                    GhostButton(
                        text = if (toolchainBusy) "Menyiapkan toolchain…" else "Siapkan Toolchain Sekarang",
                        icon = Ic.Download,
                        enabled = !toolchainBusy,
                        onClick = {
                            toolchainBusy = true
                            scope.launch {
                                runCatching {
                                    DevPackBootstrap.ensureInstalledWithCtx(ctx) { msg ->
                                        toolchainStep = msg
                                    }
                                }.onSuccess {
                                    jdkReady = File(DevPackBootstrap.devtools(ctx), "jdk-17/bin/java").isFile
                                    PopupFeedbackBus.show("Toolchain Studio siap")
                                }.onFailure { err ->
                                    PopupFeedbackBus.show(err.message ?: "Gagal menyiapkan toolchain", isError = true)
                                }
                                toolchainBusy = false
                                toolchainStep = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        tint = Warning,
                    )
                }
            }
        }

        CreditBar("Fr3velora • APK Studio")
    }
}

@Composable
private fun StudioHeroCard(
    jdkReady: Boolean,
    hasProject: Boolean,
    folderName: String?,
) {
    val powered = jdkReady && hasProject
    val frameColor = if (powered) BracketGold else Accent
    Box(
        Modifier
            .fillMaxWidth()
            .pixelFrame(frameColor, shadow = 4.dp)
            .clip(RectangleShape)
            .background(Brush.linearGradient(listOf(Bg3, Bg1, Bg2))),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconBadge(icon = Ic.Package, tint = frameColor, size = 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Kicker("MODE KHUSUS • BUILDER", frameColor)
                Text(
                    "APK Studio",
                    style = Type.title,
                    color = Text1,
                    fontSize = 18.sp,
                )
                Text(
                    folderName?.let { "Proyek: $it" } ?: "Editor Kotlin, Preview Dex & Build APK",
                    style = Type.caption,
                    color = Text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Pill(
                text = if (powered) "SIAP BUILD" else if (hasProject) "PROYEK" else "STANDBY",
                color = if (powered) Success else Accent,
                pulse = powered,
            )
        }
    }
}

@Composable
private fun StudioStatBox(
    label: String,
    value: String,
    sub: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RectangleShape)
            .background(Bg1)
            .pixelBorder(color.copy(alpha = 0.45f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = Type.micro, color = Text3, maxLines = 1)
        Text(
            value,
            color = color,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            maxLines = 1,
        )
        Text(
            sub,
            color = Text2,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BuiltApkCard(
    entry: BuiltApkEntry,
    onInstall: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateText = remember(entry.modifiedAt) {
        SimpleDateFormat("dd MMM, HH:mm", Locale("id", "ID")).format(Date(entry.modifiedAt))
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RectangleShape)
            .background(Bg0.copy(alpha = 0.72f))
            .pixelBorder(Success.copy(alpha = 0.48f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconBadge(icon = Ic.Package, tint = Success, size = 34.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    entry.file.name,
                    color = Text1,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${formatBytes(entry.sizeBytes)} • $dateText",
                    color = Text2,
                    fontSize = 10.sp,
                    fontFamily = Mono,
                )
            }
            Pill(text = "APK", color = Success)
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GhostButton(
                text = "Install",
                icon = Ic.Download,
                onClick = onInstall,
                modifier = Modifier.weight(1f),
                tint = Success,
                compact = true,
            )
            GhostButton(
                text = "Bagikan",
                icon = Ic.Send,
                onClick = onShare,
                modifier = Modifier.weight(1f),
                tint = Accent,
                compact = true,
            )
            GhostButton(
                text = "Hapus",
                icon = Ic.Trash,
                onClick = onDelete,
                modifier = Modifier.weight(0.75f),
                tint = Danger,
                compact = true,
            )
        }
    }
}

@Composable
internal fun StudioSettingsScreen(
    onOpenEditor: () -> Unit,
) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    val prefs = remember { app.getSharedPreferences("studio", Context.MODE_PRIVATE) }

    var treeUri by remember { mutableStateOf(prefs.getString("tree", null)) }
    var jdkReady by remember { mutableStateOf(File(DevPackBootstrap.devtools(ctx), "jdk-17/bin/java").isFile) }
    var buildStorageBytes by remember { mutableStateOf(0L) }
    var apkCount by remember { mutableStateOf(0) }
    var toolchainBusy by remember { mutableStateOf(false) }
    var toolchainStep by remember { mutableStateOf<String?>(null) }

    suspend fun refreshStorage() {
        val apks = withContext(Dispatchers.IO) { listBuiltApks(ctx) }
        val total = withContext(Dispatchers.IO) { dirSize(ApkBuildPipeline.buildsDir(ctx)) }
        apkCount = apks.size
        buildStorageBytes = total
    }

    LaunchedEffect(Unit) {
        refreshStorage()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        treeUri = prefs.getString("tree", null)
        jdkReady = File(DevPackBootstrap.devtools(ctx), "jdk-17/bin/java").isFile
        scope.launch { refreshStorage() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Reveal(0) {
            ScreenHeader(
                kicker = "SETELAN STUDIO",
                title = "Pengaturan Studio",
                subtitle = "Workspace proyek, toolchain kompilasi, dan penyimpanan APK",
                trailing = {
                    Pill(
                        text = "STUDIO",
                        color = Accent,
                    )
                },
            )
        }

        Panel {
            SectionHead(
                icon = Ic.Folder,
                title = "Workspace proyek",
                subtitle = "Atur folder SAF yang tersimpan di Studio",
            )

            StudioInfoRow("Status folder", if (treeUri != null) "Tersimpan" else "Belum dipilih")
            if (treeUri != null) {
                Text(
                    treeUri.orEmpty(),
                    style = Type.caption,
                    fontFamily = Mono,
                    color = Text3,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GhostButton(
                    text = "Buka Studio",
                    icon = Ic.Code,
                    onClick = onOpenEditor,
                    modifier = Modifier.weight(1f),
                    tint = Accent,
                    compact = true,
                )
                GhostButton(
                    text = "Reset folder",
                    icon = Ic.Trash,
                    enabled = treeUri != null,
                    onClick = {
                        prefs.edit().remove("tree").apply()
                        treeUri = null
                        PopupFeedbackBus.show("Folder proyek direset")
                    },
                    modifier = Modifier.weight(1f),
                    tint = Danger,
                    compact = true,
                )
            }
        }

        Panel {
            SectionHead(
                icon = Ic.Hammer,
                title = "Info & persiapan toolchain",
                subtitle = "Versi target kompilasi APK Studio",
            )

            StudioInfoRow("DevPack", DevPackBootstrap.DEVPACK_VERSION)
            Divider()
            StudioInfoRow("Kotlin", ProjectInspector.HOST_KOTLIN)
            Divider()
            StudioInfoRow("JVM Target", ProjectInspector.HOST_JVM)
            Divider()
            StudioInfoRow("SDK Min / Compile", "${ProjectInspector.HOST_MIN_SDK} / ${ProjectInspector.HOST_COMPILE_SDK}")
            Divider()
            StudioInfoRow("JDK 17", if (jdkReady) "Terpasang" else "Belum diunduh")

            if (toolchainBusy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = Accent,
                    trackColor = Line,
                )
                toolchainStep?.let {
                    Text(it, color = Accent, fontSize = 11.sp)
                }
            }

            GhostButton(
                text = if (toolchainBusy) "Menyiapkan…" else if (jdkReady) "Verifikasi ulang toolchain" else "Unduh & siapkan toolchain",
                icon = Ic.Download,
                enabled = !toolchainBusy,
                onClick = {
                    toolchainBusy = true
                    scope.launch {
                        runCatching {
                            DevPackBootstrap.ensureInstalledWithCtx(ctx) { msg ->
                                toolchainStep = msg
                            }
                        }.onSuccess {
                            jdkReady = File(DevPackBootstrap.devtools(ctx), "jdk-17/bin/java").isFile
                            PopupFeedbackBus.show("Toolchain Studio siap")
                        }.onFailure { err ->
                            PopupFeedbackBus.show(err.message ?: "Gagal menyiapkan toolchain", isError = true)
                        }
                        toolchainBusy = false
                        toolchainStep = null
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                tint = if (jdkReady) Accent else Warning,
                compact = true,
            )
        }

        Panel {
            SectionHead(
                icon = Ic.Trash,
                title = "Penyimpanan & pemeliharaan",
                subtitle = "Kelola file hasil build APK dan log diagnostik",
            )

            StudioInfoRow("File APK tersimpan", "$apkCount file (${formatBytes(buildStorageBytes)})")

            GhostButton(
                text = "Bersihkan semua hasil APK",
                icon = Ic.Trash,
                enabled = buildStorageBytes > 0L,
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            ApkBuildPipeline.buildsDir(ctx).listFiles()?.forEach { it.deleteRecursively() }
                        }
                        refreshStorage()
                        PopupFeedbackBus.show("Semua hasil APK dibersihkan")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                tint = Danger,
                compact = true,
            )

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

        CreditBar("Fr3velora • Setelan Studio")
    }
}

@Composable
private fun StudioInfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Text2, fontSize = 12.sp)
        Text(value, color = Text1, fontSize = 12.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StudioDeviceHealthPanel(
    health: StudioDeviceHealth,
    onRefresh: () -> Unit,
) {
    val statusColor = when (health.level) {
        DeviceCompatLevel.READY -> Success
        DeviceCompatLevel.CAUTION -> Warning
        DeviceCompatLevel.INCOMPATIBLE -> Danger
    }

    Panel(glow = if (health.level == DeviceCompatLevel.READY) null else statusColor) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.weight(1f)) {
                SectionHead(
                    icon = Ic.Phone,
                    title = "Spek & kesiapan HP",
                    subtitle = "${health.deviceName} • Android ${health.androidVersion} (API ${health.sdkInt})",
                    tint = statusColor,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Pill(
                    text = health.level.label,
                    color = statusColor,
                    pulse = health.level == DeviceCompatLevel.INCOMPATIBLE,
                )
                SmallAction(
                    icon = Ic.Refresh,
                    description = "Cek ulang spek HP",
                    onClick = onRefresh,
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioStatBox(
                label = "RAM BEBAS",
                value = if (health.totalRamBytes > 0L) formatBytes(health.availRamBytes) else "N/A",
                sub = if (health.totalRamBytes > 0L) "Total ${formatBytes(health.totalRamBytes)}" else "-",
                color = if (health.totalRamBytes in 1L until 2_500L * 1024L * 1024L) Danger else Accent,
                modifier = Modifier.weight(1f),
            )
            StudioStatBox(
                label = "PENYIMPANAN",
                value = if (health.freeStorageBytes > 0L) formatBytes(health.freeStorageBytes) else "N/A",
                sub = "Ruang kosong",
                color = if (health.freeStorageBytes in 1L until 800L * 1024L * 1024L) Danger else Success,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioStatBox(
                label = "SUHU & THERMAL",
                value = health.batteryTempC?.let { "%.1f°C".format(it) } ?: health.thermal,
                sub = "Status: ${health.thermal}",
                color = when {
                    health.thermal in listOf("Tinggi", "Kritis", "Darurat", "Panas") -> Danger
                    health.thermal == "Hangat" -> Warning
                    else -> Success
                },
                modifier = Modifier.weight(1f),
            )
            StudioStatBox(
                label = "CPU / ABI",
                value = health.primaryAbi,
                sub = "${health.cpuCores} Core • ${health.batteryPercent?.let { "$it%" } ?: "Bat N/A"}",
                color = if (health.isArm64) Accent else Danger,
                modifier = Modifier.weight(1f),
            )
        }

        if (health.alerts.isEmpty()) {
            Banner(
                icon = Ic.Check,
                text = "Spek HP, suhu, RAM, dan penyimpanan aman untuk Preview & Build APK.",
                color = Success,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                health.alerts.forEach { alert ->
                    val alertColor = if (alert.severity == SpecAlertSeverity.CRITICAL) Danger else Warning
                    Banner(
                        icon = Ic.Alert,
                        text = "${alert.title}: ${alert.detail}",
                        color = alertColor,
                    )
                }
            }
        }
    }
}

private fun listBuiltApks(ctx: Context): List<BuiltApkEntry> {
    val root = ApkBuildPipeline.buildsDir(ctx)
    val dirs = root.listFiles()?.filter { it.isDirectory } ?: return emptyList()
    val entries = mutableListOf<BuiltApkEntry>()
    for (dir in dirs) {
        val apk = dir.listFiles()?.firstOrNull { it.isFile && it.name.endsWith(".apk", ignoreCase = true) }
            ?: continue
        entries += BuiltApkEntry(
            file = apk,
            buildDir = dir,
            sizeBytes = apk.length(),
            modifiedAt = apk.lastModified(),
        )
    }
    return entries.sortedByDescending { it.modifiedAt }
}

private fun dirSize(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    return dir.listFiles()?.sumOf { dirSize(it) } ?: 0L
}
