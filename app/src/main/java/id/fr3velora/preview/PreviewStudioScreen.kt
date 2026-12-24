@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package id.fr3velora

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_EDIT_BYTES = 200 * 1024

private class StudioEntry(val doc: DocumentFile, val name: String, val isDir: Boolean)
private class StudioDoc(val uri: Uri, val name: String)

private sealed class StudioDialog {
    data object None : StudioDialog()
    data class Delete(val entry: StudioEntry) : StudioDialog()
    data class Rename(val entry: StudioEntry) : StudioDialog()
    data class CreateFile(val parent: DocumentFile?) : StudioDialog()
    data class CreateFolder(val parent: DocumentFile?) : StudioDialog()
    data class Actions(val entry: StudioEntry) : StudioDialog()
}

@Composable
internal fun PreviewStudioScreen(vm: MainViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    val prefs = remember { app.getSharedPreferences("studio", Context.MODE_PRIVATE) }
    val host = remember(vm) { PluginHost(vm) }

    var tree by remember { mutableStateOf(prefs.getString("tree", null)) }
    var dirs by remember { mutableStateOf(listOf<DocumentFile>()) }
    var files by remember { mutableStateOf(listOf<StudioEntry>()) }
    var open by remember { mutableStateOf<StudioDoc?>(null) }
    var text by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf(false) }
    var plugin by remember { mutableStateOf<PluginEntry?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var logLines by remember { mutableStateOf(listOf<String>()) }
    var dialog by remember { mutableStateOf<StudioDialog>(StudioDialog.None) }
    var showLog by remember { mutableStateOf(false) }
    var buildLock by remember { mutableStateOf(BuildLockState()) }

    fun task(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            error = null
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = "${e.javaClass.simpleName}: ${e.message.orEmpty()}"
                DiagnosticsLog.error("Fr3veloraStudio", "Operasi Studio gagal", e)
            } finally {
                busy = false
            }
        }
    }

    fun write(doc: StudioDoc, content: String) {
        val out = app.contentResolver.openOutputStream(doc.uri, "wt")
            ?: error("File tidak bisa ditulis.")
        out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
    }

    fun currentDir(): DocumentFile? {
        val root = tree ?: return null
        return dirs.lastOrNull() ?: DocumentFile.fromTreeUri(app, Uri.parse(root))
    }

    fun refreshFiles() {
        dirs = dirs.toList()
    }

    fun invalidateDex() {
        plugin = null
        preview = false
        PluginCompiler.invalidateDex(app)
        prefs.edit().remove("dex").apply()
    }

    suspend fun saveNow() {
        val doc = open ?: return
        val content = text
        if (content == saved) return
        withContext(Dispatchers.IO) { write(doc, content) }
        saved = content
        withContext(Dispatchers.IO) { invalidateDex() }
    }

    suspend fun showPluginFromUri(uri: Uri) {
        plugin = withContext(Dispatchers.IO) { PluginLoader.load(app, uri) }
        prefs.edit().putString("dex", uri.toString()).apply()
        generation++
        preview = true
        status = "Plugin dimuat"
    }

    suspend fun showPluginFromCurrent() {
        plugin = withContext(Dispatchers.IO) { PluginLoader.loadCurrent(app) }
        generation++
        preview = true
        status = "Preview dari current.dex"
    }

    val dexPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) task { showPluginFromUri(uri) }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) task {
            app.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            prefs.edit().putString("tree", uri.toString()).remove("dex").apply()
            dirs = emptyList()
            open = null
            plugin = null
            preview = false
            tree = uri.toString()
            status = "Folder proyek dipilih"
        }
    }

    fun pickDex() {
        AppLock.suspendOnce()
        dexPicker.launch(arrayOf("*/*"))
    }

    fun runPreviewPipeline() = task {
        saveNow()
        plugin = null
        preview = false
        logLines = emptyList()
        showLog = true

        val treeUri = tree?.let { Uri.parse(it) }
        if (treeUri != null) {
            status = "Menyalin proyek…"
            PluginCompiler.copyProjectFromTree(app, treeUri) { status = it }
        }

        val compiled = runCatching {
            PluginCompiler.compile(
                app,
                onProgress = { status = it },
                onLog = { line -> logLines = (logLines + line).takeLast(80) },
            )
        }

        if (compiled.isSuccess) {
            showPluginFromCurrent()
            return@task
        }

        val msg = compiled.exceptionOrNull()?.message.orEmpty()
        logLines = logLines + "COMPILE_ERROR: $msg"
        status = "Compile gagal — fallback"

        val existing = PluginCompiler.currentDex(app)
        if (existing.isFile) {
            showPluginFromCurrent()
            error = "Compile gagal, memakai current.dex lama.\n${msg.take(200)}"
            return@task
        }
        val savedDex = prefs.getString("dex", null)?.let { Uri.parse(it) }
        if (savedDex != null) {
            runCatching { showPluginFromUri(savedDex) }
                .onFailure {
                    error = "Compile gagal & fallback gagal.\n${msg.take(300)}"
                    pickDex()
                }
            return@task
        }
        error = "Compile gagal. Pilih plugin.dex atau perbaiki sumber.\n${msg.take(300)}"
        pickDex()
    }

    fun runBuildPipeline() {
        if (busy || buildLock.active) return
        busy = true
        scope.launch {
            error = null
            buildLock = BuildLockState(active = true, title = "Build APK", step = "Memulai…")
            try {
                val treeUri = tree?.let { Uri.parse(it) }
                val apk = ApkBuildPipeline.run(app, treeUri) { st ->
                    buildLock = st.copy(active = true)
                }
                status = "APK siap: ${apk.name}"
                showLog = true
                logLines = buildLock.log.takeLast(40)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = e.message ?: e.javaClass.simpleName
                DiagnosticsLog.error("Fr3veloraBuild", "Build APK gagal", e)
                if (buildLock.error == null) {
                    buildLock = buildLock.copy(active = true, success = false, error = error)
                }
            } finally {
                busy = false
            }
        }
    }

    fun dismissBuildLock() {
        buildLock = BuildLockState()
    }

    fun openFile(entry: StudioEntry) = task {
        val content = withContext(Dispatchers.IO) {
            require(entry.doc.length() <= MAX_EDIT_BYTES) {
                "File terlalu besar untuk diedit (maks 200 KB)."
            }
            val input = app.contentResolver.openInputStream(entry.doc.uri)
                ?: error("File tidak bisa dibuka.")
            val bytes = input.use { it.readBytes() }
            require(bytes.none { it == 0.toByte() }) { "Ini file biner, tidak bisa diedit." }
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        }
        text = content
        saved = content
        open = StudioDoc(entry.doc.uri, entry.name)
        preview = false
    }

    fun deleteEntry(entry: StudioEntry) = task {
        withContext(Dispatchers.IO) {
            check(entry.doc.delete()) { "Gagal menghapus ${entry.name}" }
        }
        invalidateDex()
        refreshFiles()
        status = "Dihapus · ${entry.name}"
        dialog = StudioDialog.None
    }

    fun renameEntry(entry: StudioEntry, newName: String) = task {
        val name = newName.trim()
        require(name.isNotEmpty()) { "Nama kosong" }
        require(!name.contains('/')) { "Nama tidak valid" }
        withContext(Dispatchers.IO) {
            check(entry.doc.renameTo(name)) { "Gagal rename ${entry.name}" }
        }
        invalidateDex()
        refreshFiles()
        status = "Rename → $name"
        dialog = StudioDialog.None
    }

    fun createFile(name: String) = task {
        val parent = currentDir() ?: error("Tidak ada folder aktif")
        val n = name.trim()
        require(n.isNotEmpty()) { "Nama kosong" }
        withContext(Dispatchers.IO) {
            val created = parent.createFile("text/plain", n)
                ?: error("Gagal membuat file $n")
            app.contentResolver.openOutputStream(created.uri, "wt")?.use {
                it.write("// $n\n".toByteArray())
            }
        }
        invalidateDex()
        refreshFiles()
        status = "Dibuat · $n"
        dialog = StudioDialog.None
    }

    fun createFolder(name: String) = task {
        val parent = currentDir() ?: error("Tidak ada folder aktif")
        val n = name.trim()
        require(n.isNotEmpty()) { "Nama kosong" }
        withContext(Dispatchers.IO) {
            parent.createDirectory(n) ?: error("Gagal membuat folder $n")
        }
        refreshFiles()
        status = "Folder · $n"
        dialog = StudioDialog.None
    }

    fun back() {
        when {
            preview -> preview = false
            open != null -> task {
                saveNow()
                open = null
            }
            dirs.isNotEmpty() -> dirs = dirs.dropLast(1)
            else -> onClose()
        }
    }
    BackHandler { back() }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        val doc = open
        if (doc != null && text != saved) {
            runCatching { write(doc, text) }
                .mapCatching {
                    saved = text
                    invalidateDex()
                }
                .onFailure { error = "Gagal menyimpan: ${it.message.orEmpty()}" }
        }
    }

    LaunchedEffect(tree, dirs) {
        files = emptyList()
        val root = tree ?: return@LaunchedEffect
        try {
            files = withContext(Dispatchers.IO) {
                val dir = dirs.lastOrNull() ?: DocumentFile.fromTreeUri(app, Uri.parse(root))
                dir?.listFiles().orEmpty()
                    .map { StudioEntry(it, it.name.orEmpty(), it.isDirectory) }
                    .sortedWith(compareBy<StudioEntry> { !it.isDir }.thenBy { it.name.lowercase() })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = "Folder tidak bisa dibaca. Pilih ulang foldernya."
        }
    }

    when (val d = dialog) {
        is StudioDialog.Delete -> ConfirmDialog(
            title = "Hapus",
            text = "Hapus \"${d.entry.name}\"? Tidak bisa dibatalkan.",
            confirm = "Hapus",
            onDismiss = { dialog = StudioDialog.None },
            onConfirm = { deleteEntry(d.entry) },
        )
        is StudioDialog.Rename -> NameDialog(
            title = "Rename",
            label = "Nama baru",
            initial = d.entry.name,
            confirm = "Simpan",
            selectStem = !d.entry.isDir,
            onDismiss = { dialog = StudioDialog.None },
            onConfirm = { renameEntry(d.entry, it) },
        )
        is StudioDialog.CreateFile -> NameDialog(
            title = "File baru",
            label = "Nama file",
            initial = "NewFile.kt",
            confirm = "Buat",
            selectStem = true,
            onDismiss = { dialog = StudioDialog.None },
            onConfirm = { createFile(it) },
        )
        is StudioDialog.CreateFolder -> NameDialog(
            title = "Folder baru",
            label = "Nama folder",
            initial = "new_folder",
            confirm = "Buat",
            onDismiss = { dialog = StudioDialog.None },
            onConfirm = { createFolder(it) },
        )
        is StudioDialog.Actions -> {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { dialog = StudioDialog.None },
                containerColor = Bg2,
                shape = RoundedCornerShape(18.dp),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Bg3),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppIcon(
                                if (d.entry.isDir) Ic.Folder else Ic.File,
                                null,
                                tint = Accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column {
                            Text(d.entry.name, color = Text1, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (d.entry.isDir) "Folder" else "File", color = Text3, fontSize = 11.sp)
                        }
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton(
                            text = "Rename",
                            icon = Ic.Edit,
                            onClick = { dialog = StudioDialog.Rename(d.entry) },
                            modifier = Modifier.fillMaxWidth(),
                            compact = true,
                        )
                        GhostButton(
                            text = "Hapus",
                            icon = Ic.Trash,
                            onClick = { dialog = StudioDialog.Delete(d.entry) },
                            modifier = Modifier.fillMaxWidth(),
                            compact = true,
                            tint = Danger,
                        )
                    }
                },
                confirmButton = {
                    Text(
                        "Batal",
                        color = Text3,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable { dialog = StudioDialog.None }
                            .padding(8.dp),
                    )
                },
            )
        }
        StudioDialog.None -> Unit
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding().background(Bg0)) {
            StudioTopBar(
                title = when {
                    preview -> "Preview"
                    open != null -> open!!.name + if (text != saved) " ·" else ""
                    dirs.isNotEmpty() -> dirs.last().name.orEmpty().ifEmpty { "…" }
                    else -> "Studio"
                },
                dirty = open != null && text != saved,
                onBack = { back() },
                actions = {
                    when {
                        preview -> {
                            StudioIconBtn(Ic.Folder, "Pilih dex") { pickDex() }
                            StudioIconBtn(Ic.Refresh, "Compile ulang", accent = true) { runPreviewPipeline() }
                        }
                        open != null -> {
                            StudioIconBtn(Ic.Save, "Simpan") { task { saveNow() } }
                            StudioIconBtn(Ic.Play, "Preview", accent = true) { runPreviewPipeline() }
                            StudioIconBtn(Ic.Package, "Build APK") { runBuildPipeline() }
                        }
                        else -> {
                            if (tree != null) {
                                StudioIconBtn(Ic.FilePlus, "File baru") {
                                    dialog = StudioDialog.CreateFile(currentDir())
                                }
                                StudioIconBtn(Ic.FolderPlus, "Folder baru") {
                                    dialog = StudioDialog.CreateFolder(currentDir())
                                }
                            }
                            StudioIconBtn(Ic.Folder, "Buka folder") {
                                AppLock.suspendOnce()
                                folderPicker.launch(null)
                            }
                            StudioIconBtn(Ic.Play, "Preview", accent = true) { runPreviewPipeline() }
                            StudioIconBtn(Ic.Package, "Build APK") { runBuildPipeline() }
                        }
                    }
                },
            )

            if (busy || !status.isNullOrBlank() || error != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Bg1)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (busy) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .clip(RoundedCornerShape(1.dp)),
                            color = Accent,
                            trackColor = Line,
                        )
                    }
                    status?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Text2, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    error?.let {
                        Text(
                            it,
                            color = Danger,
                            fontSize = 12.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { error = null },
                        )
                    }
                }
            }

            if (showLog && logLines.isNotEmpty() && !preview) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 120.dp)
                        .background(TerminalBg)
                        .border(1.dp, Line)
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    logLines.takeLast(24).forEach { line ->
                        Text(line, color = Text3, fontSize = 10.sp, fontFamily = Mono, lineHeight = 14.sp)
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                val loaded = plugin
                when {
                    preview && loaded != null -> key(generation) { loaded.Content(host) }
                    open != null -> {
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            enabled = !busy,
                            textStyle = TextStyle(
                                color = Text1,
                                fontFamily = Mono,
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp,
                            ),
                            cursorBrush = SolidColor(Accent),
                            modifier = Modifier
                                .fillMaxSize()
                                .background(TerminalBg)
                                .padding(14.dp),
                        )
                    }
                    tree == null -> StudioEmptyState(
                        onOpenFolder = {
                            AppLock.suspendOnce()
                            folderPicker.launch(null)
                        },
                    )
                    else -> LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(files, key = { it.doc.uri.toString() }) { item ->
                            StudioFileRow(
                                entry = item,
                                onClick = {
                                    if (item.isDir) dirs = dirs + item.doc
                                    else openFile(item)
                                },
                                onLongClick = { dialog = StudioDialog.Actions(item) },
                            )
                        }
                        if (files.isEmpty()) {
                            item {
                                Text(
                                    "Folder kosong",
                                    color = Text3,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (buildLock.active || buildLock.success != null || buildLock.error != null) {
            BuildLockOverlay(state = buildLock, onDismiss = { dismissBuildLock() })
        }
    }
}

@Composable
private fun StudioTopBar(
    title: String,
    dirty: Boolean,
    onBack: () -> Unit,
    actions: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Bg1)
            .border(width = 0.dp, color = Line)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StudioIconBtn(Ic.ArrowLeft, "Kembali", onClick = onBack)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = Text1,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (dirty) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Accent))
                }
            }
            Text("FR3VELORA · Studio", color = Text3, fontSize = 10.sp)
        }
        actions()
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
}

@Composable
private fun StudioIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(11.dp)
    Box(
        Modifier
            .size(38.dp)
            .clip(shape)
            .background(if (accent) Accent.copy(alpha = 0.14f) else Bg2)
            .border(1.dp, if (accent) Accent.copy(alpha = 0.35f) else LineStrong, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(
            icon,
            contentDescription = description,
            tint = if (accent) Accent else Text1,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun StudioFileRow(
    entry: StudioEntry,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val ext = entry.name.substringAfterLast('.', "").lowercase()
    val kind = when {
        entry.isDir -> "Folder"
        ext in listOf("kt", "kts") -> "Kotlin"
        ext in listOf("xml") -> "XML"
        ext in listOf("gradle") -> "Gradle"
        ext in listOf("md", "txt") -> "Teks"
        else -> ext.ifEmpty { "File" }.uppercase()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Bg1)
            .border(1.dp, Line, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (entry.isDir) Accent.copy(alpha = 0.12f) else Bg3),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(
                when {
                    entry.isDir -> Ic.Folder
                    ext in listOf("kt", "kts") -> Ic.Code
                    else -> Ic.File
                },
                null,
                tint = if (entry.isDir) Accent else Text2,
                modifier = Modifier.size(17.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(entry.name, color = Text1, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(kind, color = Text3, fontSize = 11.sp)
        }
        Text("···", color = Text3, fontSize = 14.sp)
    }
}

@Composable
private fun StudioEmptyState(onOpenFolder: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Accent.copy(alpha = 0.12f))
                .border(1.dp, Accent.copy(alpha = 0.3f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(Ic.Spark, null, tint = Accent, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("Studio proyek", color = Text1, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            "Pilih folder proyek mentah untuk edit, Preview (dex), atau Build APK instalabel.",
            color = Text2,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(20.dp))
        GhostButton(
            text = "Buka folder proyek",
            icon = Ic.Folder,
            onClick = onOpenFolder,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Bg1)
                .border(1.dp, Line, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioHintRow(Ic.Play, "Preview", "Compile dex on-device · tampil di host")
            StudioHintRow(Ic.Package, "Build", "Gradle assembleDebug · APK siap instal")
            StudioHintRow(Ic.Edit, "Edit", "Tap file · long-press rename/hapus")
        }
    }
}

@Composable
private fun StudioHintRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(icon, null, tint = Accent, modifier = Modifier.size(15.dp))
        Column {
            Text(title, color = Text1, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Text3, fontSize = 11.sp)
        }
    }
}

@Composable
private fun BuildLockOverlay(state: BuildLockState, onDismiss: () -> Unit) {
    BackHandler(enabled = state.success == null && state.error == null) { /* locked */ }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF205070B)),
    ) {
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(20.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Bg1)
                .border(1.dp, LineStrong, RoundedCornerShape(20.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        when {
                            state.success == true -> Accent.copy(alpha = 0.15f)
                            state.error != null -> Danger.copy(alpha = 0.12f)
                            else -> Bg3
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    when {
                        state.success == true -> Ic.Check
                        state.error != null -> Ic.Close
                        else -> Ic.Lock
                    },
                    null,
                    tint = when {
                        state.success == true -> Accent
                        state.error != null -> Danger
                        else -> Accent
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(state.title, color = Text1, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(
                state.step,
                color = Text2,
                fontSize = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            state.fraction?.let { f ->
                LinearProgressIndicator(
                    progress = { f.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = Accent,
                    trackColor = Line,
                )
                Text("${(f * 100).toInt()}%", color = Text3, fontSize = 11.sp, fontFamily = Mono)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TerminalBg)
                    .padding(10.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                state.log.takeLast(36).forEach { line ->
                    Text(line, color = Text3, fontSize = 10.sp, fontFamily = Mono, lineHeight = 14.sp)
                }
            }
            when {
                state.success == true -> {
                    Text("APK siap diinstal", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    (state.apkPath ?: state.resultPath)?.let {
                        Text(it, color = Text3, fontSize = 10.sp, fontFamily = Mono, maxLines = 3)
                    }
                    val localCtx = LocalContext.current
                    state.apkPath?.let { path ->
                        GhostButton(
                            text = "Instal APK",
                            icon = Ic.Package,
                            onClick = {
                                val f = java.io.File(path)
                                if (f.isFile) {
                                    runCatching {
                                        localCtx.startActivity(ApkBuildPipeline.installIntent(localCtx, f))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    GhostButton(
                        text = "Tutup",
                        icon = Ic.Check,
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        compact = true,
                    )
                }
                state.error != null -> {
                    Text(state.error!!, color = Danger, fontSize = 12.sp, maxLines = 8)
                    GhostButton(
                        text = "Tutup",
                        icon = Ic.Close,
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        compact = true,
                    )
                }
                else -> {
                    Text(
                        "Jangan tutup aplikasi sampai selesai.",
                        color = Text3,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}