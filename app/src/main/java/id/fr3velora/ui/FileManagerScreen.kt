package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SiteScreen(vm: MainViewModel) {
    val info by vm.siteInfo.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val msg by vm.message.collectAsStateWithLifecycle()
    val dir by vm.dir.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val clip by vm.clip.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val sortKey by vm.sortKey.collectAsStateWithLifecycle()
    val sortAsc by vm.sortAsc.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val compactRows by vm.compactRows.collectAsStateWithLifecycle()
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var optionsOpen by remember { mutableStateOf(false) }
    var uploadOpen by rememberSaveable { mutableStateOf(false) }
    var wasBusy by remember { mutableStateOf(false) }
    var backupPaths by remember { mutableStateOf<List<String>>(emptyList()) }

    var showBusy by remember { mutableStateOf(false) }
    val phase = rememberLoop(1100)

    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.importFolder(uri)
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val paths = backupPaths
        backupPaths = emptyList()
        if (uri != null && paths.isNotEmpty()) vm.backup(paths, uri)
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importFiles(uris)
    }

    LaunchedEffect(busy) {
        if (wasBusy && !busy && uploadOpen && msg?.startsWith("Gagal") != true && msg != "Dibatalkan") uploadOpen = false
        wasBusy = busy
    }
    LaunchedEffect(busy) {
        if (busy) {
            delay(250)
            showBusy = true
        } else {
            showBusy = false
        }
    }

    LaunchedEffect(msg) {
        val m = msg
        if (m != null && !m.startsWith("Gagal")) {
            delay(4000)
            vm.clearMessage()
        }
    }

    BackHandler(enabled = uploadOpen || selection.isNotEmpty() || query != null || (preview == null && dir.isNotEmpty())) {
        when {
            uploadOpen -> uploadOpen = false
            selection.isNotEmpty() -> vm.clearSelection()
            query != null -> vm.setQuery(null)
            else -> vm.upDir()
        }
    }

    val selecting = selection.isNotEmpty()
    val searching = query != null
    val pending = clip
    val single = if (selection.size == 1) entries.firstOrNull { it.path in selection } else null
    val overlayVisible = (busy && showBusy) || (!busy && msg != null)
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copyPathsToClipboard: (List<String>) -> Unit = { paths ->
        val valid = paths.filter { it.isNotBlank() }
        if (valid.isNotEmpty()) {
            clipboard.setText(AnnotatedString(valid.joinToString("\n")))
            PopupFeedbackBus.show("${valid.size} jalur disalin")
        }
    }

    val previewHolder = remember { arrayOfNulls<FilePreview>(1) }
    if (preview != null) previewHolder[0] = preview
    val clipHolder = remember { arrayOfNulls<Clip>(1) }
    if (pending != null) clipHolder[0] = pending
    val msgHolder = remember { arrayOfNulls<String>(1) }
    if (msg != null) msgHolder[0] = msg

    val seen = remember(dir) { HashSet<String>() }
    val mode = when {
        uploadOpen -> 1
        preview != null -> 2
        else -> 0
    }

    AnimatedContent(
        targetState = mode,
        transitionSpec = {
            val ease = FastOutSlowInEasing
            if (targetState > initialState) {
                (slideInHorizontally(tween(320, easing = ease)) { it / 4 } + fadeIn(tween(320))) togetherWith
                    (slideOutHorizontally(tween(320, easing = ease)) { -it / 8 } + fadeOut(tween(200)))
            } else {
                (slideInHorizontally(tween(320, easing = ease)) { -it / 8 } + fadeIn(tween(320))) togetherWith
                    (slideOutHorizontally(tween(320, easing = ease)) { it / 4 } + fadeOut(tween(200)))
            }
        },
        label = "page",
    ) { m ->
    when (m) {
        1 -> UploadPage(
            dir = dir,
            busy = busy,
            msg = msg,
            progress = progress,
            onBack = { uploadOpen = false },
            onCancel = { vm.cancelOp() },
            onPickFiles = { AppLock.suspendOnce(); files.launch(arrayOf("*/*")) },
            onPickFolder = { AppLock.suspendOnce(); folder.launch(null) },
        )
        2 -> previewHolder[0]?.let { p ->
            CodeEditor(p, onClose = { vm.closeFile() }, onSave = { text, crlf, done -> vm.saveFile(text, crlf, done) })
        }
        else -> Column(Modifier.fillMaxSize()) {

        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedContent(
                targetState = selecting,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                label = "header",
            ) { sel ->
                if (sel) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SmallAction(Ic.Close, "Batal pilih") { vm.clearSelection() }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("MODE PILIH", fontFamily = Mono, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Accent)
                            Text("${selection.size} item dipilih", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Text1)
                        }
                        TextButton(onClick = { vm.selectAll() }) { Text("Pilih semua", color = Accent, fontSize = 12.sp) }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("WORKSPACE / FILE", fontFamily = Mono, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Accent, letterSpacing = 1.sp)
                                Text("File Manager", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Text1, maxLines = 1)
                                Text(
                                    when {
                                        loading -> "Memuat daftar…"
                                        searching -> "${entries.size} hasil pencarian"
                                        else -> "${entries.size} item di folder ini"
                                    },
                                    fontFamily = Mono,
                                    fontSize = 10.sp,
                                    color = Text3,
                                    maxLines = 1,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SmallAction(Ic.Search, "Cari") { vm.setQuery(if (searching) null else "") }
                                SortMenu(sortKey, sortAsc) { vm.setSort(it) }
                                Box {
                                    SmallAction(Ic.More, "Opsi file manager") { optionsOpen = true }
                                    DropdownMenu(expanded = optionsOpen, onDismissRequest = { optionsOpen = false }, modifier = Modifier.background(Bg2)) {
                                        MenuAction("Muat ulang daftar", Ic.Refresh) { optionsOpen = false; vm.refreshDir() }
                                        MenuAction(if (compactRows) "Tampilan standar" else "Tampilan ringkas", Ic.Grid) {
                                            optionsOpen = false
                                            vm.toggleCompactRows()
                                        }
                                        if (!info.systemRoot) {
                                            MenuAction("Reset proyek", Ic.Reset, danger = true) {
                                                optionsOpen = false
                                                if (!busy) dlg = Dlg.Reset
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FileManagerActionButton("Upload", R.drawable.fm_upload, Modifier.weight(1.08f), primary = true, enabled = !busy) { uploadOpen = true }
                            FileManagerActionButton("File", R.drawable.fm_file_add, Modifier.weight(1f), enabled = !busy) { dlg = Dlg.NewFile }
                            FileManagerActionButton("Folder", R.drawable.fm_folder_add, Modifier.weight(1f), enabled = !busy) { dlg = Dlg.NewFolder }
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedVisibility(
                    visible = query != null,
                    enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(120)),
                ) {
                    Column {
                        SearchBar(query.orEmpty(), onChange = { vm.setQuery(it) }, onClose = { vm.setQuery(null) })
                        Spacer(Modifier.height(2.dp))
                    }
                }
                Breadcrumb(dir) { vm.openDir(it) }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = if (overlayVisible) 96.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (dir.isNotEmpty() && !searching) {
                    item(key = "..") {
                        EntryRow({ PlainIcon(Ic.ArrowUp, Text2) }, "..", "Folder induk") { vm.upDir() }
                    }
                }
                if (loading) {
                    items(7, key = { "skeleton$it" }) { SkeletonRow(phase) }
                } else {
                    if (entries.isEmpty()) {
                        item(key = "empty") {
                            val isSearch = searching && query.orEmpty().isNotBlank()
                            EmptyFolder(
                                text = if (isSearch) "Tidak ada hasil" else "Folder kosong",
                                onCreateFolder = if (!isSearch) ({ dlg = Dlg.NewFolder }) else null,
                                onImport = if (!isSearch) ({ uploadOpen = true }) else null,
                            )
                        }
                    }
                    itemsIndexed(entries, key = { _, e -> e.path }) { index, e ->
                        val firstTime = remember { seen.add(e.path) }
                        val archive = !e.isDir && isArchiveName(e.name)
                        val actions = buildList {
                            if (!e.isDir && !archive) add(RowAction("Edit", Ic.Code) { vm.openFile(e.path) })
                            if (archive) add(RowAction("Ekstrak…", Ic.Package) { dlg = Dlg.Extract(e) })
                            add(RowAction("Salin jalur", Ic.Clipboard) { copyPathsToClipboard(listOf(e.path)) })
                            add(RowAction("Salin", Ic.Copy) { vm.copyToClip(listOf(e.path)) })
                            add(RowAction("Potong", Ic.Scissors) { vm.cutToClip(listOf(e.path)) })
                            add(RowAction("Duplikat", Ic.Copy) { vm.duplicate(e.path) })
                            add(RowAction("Jadikan ZIP", Ic.Archive) { vm.compress(listOf(e.path)) })
                            add(RowAction("Ganti nama", Ic.PenLine) { dlg = Dlg.Rename(e) })
                            add(RowAction("Hapus", Ic.Trash, danger = true) { dlg = Dlg.Delete(listOf(e.path), "\"${e.name}\"") })
                        }
                        StaggerIn(index, firstTime, Modifier.animateItem()) {
                        FileRow(
                            e = e,
                            selected = e.path in selection,
                            selecting = selecting,
                            compact = compactRows,
                            dimmed = pending != null && pending.cut && e.path in pending.paths,
                            actions = actions,
                            onTap = {
                                when {
                                    selecting -> vm.toggleSelect(e.path)
                                    e.isDir -> vm.openDir(e.path)
                                    archive -> dlg = Dlg.Extract(e)
                                    else -> vm.openFile(e.path)
                                }
                            },
                            onLong = { vm.toggleSelect(e.path) },
                            onToggle = { vm.toggleSelect(e.path) },
                            onExtract = { dlg = Dlg.Extract(e) },
                        )
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 8.dp)) {
                OverlayAnimatedVisibility(
                    visible = busy && showBusy,
                    enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160)),
                ) { ProgressCard(progress, onCancel = { vm.cancelOp() }) }
                OverlayAnimatedVisibility(
                    visible = !busy && msg != null,
                    enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160)),
                ) {
                    msgHolder[0]?.let {
                        val (icon, color) = msgStyle(it)
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Bg1)) { Banner(icon, it, color) }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = selecting,
            enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
        ) {
            SelectionBar(
                busy = busy,
                canRename = single != null,
                onCopy = { vm.copyToClip(selection.toList()) },
                onCopyPaths = { copyPathsToClipboard(selection.sorted()) },
                onCut = { vm.cutToClip(selection.toList()) },
                onZip = { vm.compress(selection.toList()) },
                onDelete = { dlg = Dlg.Delete(selection.toList(), "${selection.size} item terpilih") },
                onRename = { single?.let { dlg = Dlg.Rename(it) } },
                onMove = { dlg = Dlg.Move(selection.toList()) },
                onBackup = {
                    val paths = selection.sorted()
                    backupPaths = paths
                    val stem = paths.singleOrNull()
                        ?.substringAfterLast('/')
                        ?.substringBeforeLast('.')
                        ?.takeIf { it.isNotBlank() }
                        ?: "fr3velora-backup"
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                    AppLock.suspendOnce()
                    backupPicker.launch("$stem-backup-$stamp.zip")
                },
            )
        }
        AnimatedVisibility(
            visible = pending != null && !selecting,
            enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
        ) {
            clipHolder[0]?.let { PasteBar(it, busy, onPaste = { vm.paste() }, onCancel = { vm.clearClip() }) }
        }
        }
    }
    }

    when (val d = dlg) {
        null -> Unit
        is Dlg.NewFile -> NameDialog("File baru", "Nama file", "", "Buat", onDismiss = { dlg = null }) { dlg = null; vm.createFile(it) }
        is Dlg.NewFolder -> NameDialog("Folder baru", "Nama folder", "", "Buat", onDismiss = { dlg = null }) { dlg = null; vm.createFolder(it) }
        is Dlg.Rename -> NameDialog(
            "Ganti nama", "Nama baru", d.e.name, "Simpan",
            selectStem = !d.e.isDir, onDismiss = { dlg = null },
        ) { dlg = null; vm.rename(d.e.path, it) }
        is Dlg.Move -> NameDialog(
            "Pindahkan ke…", "Folder tujuan", dir, "Pindahkan",
            supporting = "Kosongkan untuk ~ (/root). Contoh: src/views",
            allowEmpty = true, onDismiss = { dlg = null },
        ) { dlg = null; vm.move(d.paths, it) }
        is Dlg.Delete -> ConfirmDialog(
            "Hapus ${d.label}?", "Tindakan ini tidak dapat dibatalkan.", "Hapus",
            onDismiss = { dlg = null },
        ) { dlg = null; vm.delete(d.paths) }
        is Dlg.Reset -> ConfirmDialog(
            "Reset proyek?", "Semua file akan dihapus dan diganti halaman contoh.", "Reset",
            onDismiss = { dlg = null },
        ) { dlg = null; vm.resetSample() }
        is Dlg.Extract -> AlertDialog(
            onDismissRequest = { dlg = null },
            containerColor = Bg2,
            titleContentColor = Text1,
            textContentColor = Text2,
            title = { PopupBannerHeader("Ekstrak ke…", "Pilih tujuan arsip", "FR3VELORA • ARSIP") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(d.e.name, fontFamily = Mono, fontSize = 12.sp, color = Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    MenuCard(Ic.Folder, "Folder ini", "Ekstrak di lokasi sekarang", true) { dlg = null; vm.extract(d.e.path, false) }
                    MenuCard(Ic.FolderPlus, "Folder baru", "Ekstrak ke folder bernama arsip", true) { dlg = null; vm.extract(d.e.path, true) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { dlg = null }) { Text("Batal", color = Text1) } },
        )
    }
}
