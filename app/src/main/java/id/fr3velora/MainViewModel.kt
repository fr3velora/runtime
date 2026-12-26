package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

enum class SortKey(val label: String) { NAME("Nama"), SIZE("Ukuran"), DATE("Tanggal") }

data class Clip(val paths: List<String>, val cut: Boolean)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SettingsRepo(app)
    private val site = SiteManager(app)
    private val prefs = app.getSharedPreferences("files", android.content.Context.MODE_PRIVATE)

    val settings: StateFlow<AppSettings> =
        repo.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _siteInfo = MutableStateFlow(SiteInfo())
    val siteInfo: StateFlow<SiteInfo> = _siteInfo.asStateFlow()

    private val _dir = MutableStateFlow("")
    val dir: StateFlow<String> = _dir.asStateFlow()

    private val _rawEntries = MutableStateFlow<List<SiteEntry>>(emptyList())

    private val _sortKey = MutableStateFlow(SortKey.values().firstOrNull { it.name == prefs.getString("sortKey", null) } ?: SortKey.NAME)
    val sortKey: StateFlow<SortKey> = _sortKey.asStateFlow()

    private val _sortAsc = MutableStateFlow(prefs.getBoolean("sortAsc", true))
    val sortAsc: StateFlow<Boolean> = _sortAsc.asStateFlow()

    private val _compactRows = MutableStateFlow(prefs.getBoolean("compactRows", true))
    val compactRows: StateFlow<Boolean> = _compactRows.asStateFlow()

    private val _query = MutableStateFlow<String?>(null)
    val query: StateFlow<String?> = _query.asStateFlow()

    val entries: StateFlow<List<SiteEntry>> =
        combine(_rawEntries, _sortKey, _sortAsc, _query) { raw, key, asc, q ->
            val cmp: Comparator<SiteEntry> = when (key) {
                SortKey.NAME -> compareBy<SiteEntry> { it.name.lowercase() }
                SortKey.SIZE -> compareBy<SiteEntry> { if (it.isDir) it.children.toLong() else it.size }.thenBy { it.name.lowercase() }
                SortKey.DATE -> compareBy<SiteEntry> { it.modified }.thenBy { it.name.lowercase() }
            }
            val needle = q?.trim().orEmpty()
            raw.filter { needle.isEmpty() || it.name.contains(needle, ignoreCase = true) }
                .sortedWith(compareByDescending<SiteEntry> { it.isDir }.then(if (asc) cmp else cmp.reversed()))
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val reloadMutex = Mutex()

    private val _progress = MutableStateFlow<OpProgress?>(null)
    val progress: StateFlow<OpProgress?> = _progress.asStateFlow()

    private val _clip = MutableStateFlow<Clip?>(null)
    val clip: StateFlow<Clip?> = _clip.asStateFlow()

    private var listSeq = 0
    private var doneSeq = 0
    private var opJob: Job? = null
    private val opLock = AtomicBoolean(false)

    private val _preview = MutableStateFlow<FilePreview?>(null)
    val preview: StateFlow<FilePreview?> = _preview.asStateFlow()
    private var previewRequest = 0

    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    val selection: StateFlow<Set<String>> = _selection.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _portNotice = MutableStateFlow<String?>(null)
    val portNotice: StateFlow<String?> = _portNotice.asStateFlow()

    init {

        viewModelScope.launch {
            Distro.state.filter { it is DistroState.Ready }.distinctUntilChanged().collect {
                reload()
                onRootMoved()
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                site.ensureSample()
                _dir.value = ""
                prefs.edit().putString("dir", "").apply()
                reload()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _loading.value = false
                _message.value = "Gagal menyiapkan berkas: ${e.message ?: e.javaClass.simpleName}"
                LogBus.log(Src.SYSTEM, "Persiapan berkas gagal: ${e.message ?: e.javaClass.simpleName}", true)
            }
        }
    }


    private suspend fun onRootMoved() {
        _clip.value = null
        _selection.value = emptySet()
        val open = _preview.value ?: return
        val moved = withContext(Dispatchers.IO) { runCatching { site.read(open.path) }.getOrNull() }

        if (_preview.value?.path == open.path && (moved == null || moved.text != open.text || moved.size != open.size)) {
            closeFile()
            _message.value = "Lokasi berkas berubah setelah Linux terpasang. Buka lagi ${open.name}"
        }
    }

    private suspend fun reload() = reloadMutex.withLock {
        try {
            withContext(Dispatchers.IO) {
                site.migrateLegacy()
                _siteInfo.value = site.scan()
                if (!site.isDir(_dir.value)) _dir.value = ""
                _rawEntries.value = site.list(_dir.value)
                _loading.value = false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _loading.value = false
            _message.value = "Gagal memuat berkas: ${e.message ?: e.javaClass.simpleName}"
            LogBus.log(Src.SYSTEM, "Memuat daftar berkas gagal: ${e.message ?: e.javaClass.simpleName}", true)
        }
    }

    fun openDir(rel: String) {
        _selection.value = emptySet()
        _query.value = null
        _dir.value = rel
        prefs.edit().putString("dir", rel).apply()
        val id = ++listSeq
        viewModelScope.launch(Dispatchers.IO) {
            val list = runCatching { site.list(rel) }.onFailure { DiagnosticsLog.error("FileManager", "Gagal membaca daftar folder $rel", it) }.getOrDefault(emptyList())

            withContext(Dispatchers.Main) {
                if (id == listSeq) {
                    _rawEntries.value = list
                    doneSeq = id
                    _loading.value = false
                }
            }
        }

        viewModelScope.launch {
            delay(150)
            if (id == listSeq && doneSeq != id) _loading.value = true
        }
    }

    fun upDir() {
        val cur = _dir.value
        openDir(if ('/' in cur) cur.substringBeforeLast('/') else "")
    }

    fun refreshDir() {
        val rel = _dir.value
        val id = ++listSeq
        viewModelScope.launch(Dispatchers.IO) {
            _siteInfo.value = site.scan()
            val list = runCatching { site.list(rel) }.onFailure { DiagnosticsLog.error("FileManager", "Gagal membaca daftar folder $rel", it) }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                if (id == listSeq) {
                    _rawEntries.value = list
                    _selection.value = _selection.value.intersect(list.map { it.path }.toSet())
                    doneSeq = id
                    _loading.value = false
                }
            }
        }
        viewModelScope.launch {
            delay(150)
            if (id == listSeq && doneSeq != id) _loading.value = true
        }
    }

    fun openFile(rel: String) {
        val request = ++previewRequest
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { site.read(rel) }
            if (request == previewRequest) _preview.value = result
        }
    }

    fun closeFile() {
        previewRequest++
        _preview.value = null
    }

    fun toggleSelect(path: String) {
        val cur = _selection.value
        _selection.value = if (path in cur) cur - path else cur + path
    }

    fun selectAll() {
        _selection.value = entries.value.map { it.path }.toSet()
    }

    fun clearSelection() {
        _selection.value = emptySet()
    }

    fun clearMessage() {
        _message.value = null
    }

    fun setSort(key: SortKey) {
        val asc = if (key == _sortKey.value) !_sortAsc.value else key == SortKey.NAME
        _sortKey.value = key
        _sortAsc.value = asc
        prefs.edit().putString("sortKey", key.name).putBoolean("sortAsc", asc).apply()
    }

    fun setQuery(q: String?) {
        _query.value = q
    }

    fun toggleCompactRows() {
        val compact = !_compactRows.value
        _compactRows.value = compact
        prefs.edit().putBoolean("compactRows", compact).apply()
    }

    fun copyToClip(paths: List<String>) = putClip(Clip(paths, cut = false), "disalin")

    fun cutToClip(paths: List<String>) = putClip(Clip(paths, cut = true), "dipotong")

    private fun putClip(c: Clip, verb: String) {
        _clip.value = c
        _selection.value = emptySet()
        _message.value = "${c.paths.size} item $verb. Buka folder tujuan lalu ketuk Tempel"
    }

    fun clearClip() {
        _clip.value = null
    }

    fun paste() {
        val c = _clip.value ?: return
        runOp(
            ok = { n: Int -> if (c.cut) "$n item dipindahkan" else "$n item disalin" },
            after = { _: Int -> if (c.cut) _clip.value = null },
        ) { sink -> site.paste(c.paths, _dir.value, c.cut, sink) }
    }

    fun cancelOp() {
        opJob?.cancel()
    }

    fun importFiles(uris: List<Uri>) =
        runOp(ok = { n: Int -> "$n file diupload" }) { sink -> site.importFiles(uris, _dir.value, sink) }

    fun importFolder(uri: Uri) =
        runOp(ok = { n: Int -> "Folder diupload ($n file)" }) { sink -> site.importFolder(uri, _dir.value, sink) }

    fun createFile(name: String) =
        runOp(ok = { _: String -> "File dibuat" }, after = { openFile(it) }) { site.createFile(_dir.value, name) }

    fun createFolder(name: String) =
        runOp(ok = { _: String -> "Folder dibuat" }) { site.createFolder(_dir.value, name) }

    fun rename(path: String, newName: String) =
        runOp(ok = { _: String -> "Nama diubah" }) { site.rename(path, newName) }

    fun move(paths: List<String>, dest: String) =
        runOp(ok = { n: Int -> "$n item dipindahkan" }) { sink -> site.paste(paths, dest, cut = true, progress = sink) }

    fun duplicate(path: String) =
        runOp(ok = { _: String -> "Berhasil digandakan" }) { sink -> site.duplicate(path, sink) }

    fun delete(paths: List<String>) =
        runOp(ok = { n: Int -> "$n item dihapus" }) { sink -> site.delete(paths, sink) }

    fun extract(path: String, intoNewFolder: Boolean) =
        runOp(ok = { n: Int -> "$n file diekstrak" }) { sink -> site.extract(path, intoNewFolder, sink) }

    fun compress(paths: List<String>) =
        runOp(ok = { name: String -> "Dibuat: $name" }) { sink -> site.compress(paths, _dir.value, sink) }

    fun backup(paths: List<String>, destination: Uri) =
        runOp(ok = { count: Int -> "Backup ZIP selesai: $count item tersimpan di lokasi pilihan" }) { sink ->
            site.backupToUri(paths, destination, sink)
        }

    private fun <T> runOp(ok: (T) -> String, after: (T) -> Unit = {}, block: suspend (sink: (OpProgress) -> Unit) -> Result<T>) {
        if (!opLock.compareAndSet(false, true)) return

        opJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            _busy.value = true
            _message.value = null
            _progress.value = null
            try {
                val result = block { _progress.value = it }
                ensureActive()
                result
                    .onSuccess {
                        _message.value = ok(it)
                        after(it)
                    }
                    .onFailure { e ->
                        val m = e.message ?: e.javaClass.simpleName
                        _message.value = "Gagal: $m"
                        LogBus.log(Src.SYSTEM, "File: $m", true)
                    }
            } catch (e: CancellationException) {
                _message.value = "Dibatalkan"
                throw e
            } finally {
                withContext(NonCancellable) {
                    _selection.value = emptySet()
                    reload()
                    _progress.value = null
                    _busy.value = false
                    opLock.set(false)
                }
            }
        }
    }

    fun saveFile(text: String, crlf: Boolean, done: (String?) -> Unit) {
        val p = _preview.value ?: return
        viewModelScope.launch {
            site.write(p.path, text, crlf)
                .onSuccess { size ->
                    _preview.value = p.copy(text = text, size = size, crlf = crlf)
                    withContext(Dispatchers.IO) { _rawEntries.value = site.list(_dir.value) }
                    done(null)
                }
                .onFailure { e ->
                    LogBus.log(Src.SYSTEM, "Simpan gagal: ${e.message}", true)
                    done(e.message ?: e.javaClass.simpleName)
                }
        }
    }

    fun resetSample() {
        viewModelScope.launch(Dispatchers.IO) {
            site.writeSample()
            _dir.value = ""
            _preview.value = null
            reload()
            _message.value = "Proyek direset"
        }
    }

    fun setReadErrors(on: Boolean) {
        viewModelScope.launch { repo.save(settings.value.copy(readErrors = on)) }
        if (on) ErrorBus.confirmReadOn()
    }

    fun setAutoStart(on: Boolean) {
        viewModelScope.launch { repo.save(settings.value.copy(autoStart = on)) }
    }

    fun setBranding(
        brandTitle: String,
        brandTagline: String,
        welcomeText: String,
        roleLabel: String,
        creditLine: String,
        liveLabel: String,
    ) {
        viewModelScope.launch {
            repo.save(
                settings.value.copy(
                    brandTitle = brandTitle.trim().ifBlank { "FR3VELORA" }.take(24),
                    brandTagline = brandTagline.trim().take(48),
                    welcomeText = welcomeText.trim().ifBlank { "Selamat datang," }.take(32),
                    roleLabel = roleLabel.trim().take(16),
                    creditLine = creditLine.trim().take(64),
                    liveLabel = liveLabel.trim().ifBlank { "LIVE" }.take(12),
                ),
            )
        }
    }

    private val _bgBusy = MutableStateFlow(false)

    val bgBusy: StateFlow<Boolean> = _bgBusy.asStateFlow()

    fun setBackground(uri: Uri, video: Boolean) {
        viewModelScope.launch {
            _bgBusy.value = true
            val ctx = getApplication<Application>()
            val name = withContext(Dispatchers.IO) { importBackground(ctx, uri, video) }
            if (name == null) {
                ErrorBus.report(Src.SYSTEM, "Gagal memakai ${if (video) "video" else "foto"} itu sebagai latar", force = true)
            } else {
                val old = settings.value.bgFile
                repo.save(settings.value.copy(bgType = if (video) BgType.VIDEO else BgType.IMAGE, bgFile = name))
                withContext(Dispatchers.IO) { deleteBackground(ctx, old) }
            }
            _bgBusy.value = false
        }
    }

    fun setBundledBackground(resourceId: Int, fileName: String) {
        if (_bgBusy.value) return
        viewModelScope.launch {
            _bgBusy.value = true
            val ctx = getApplication<Application>()
            val out = java.io.File(ctx.filesDir, fileName)
            try {
                val copied = withContext(Dispatchers.IO) {
                    runCatching {
                        if (!out.isFile || out.length() == 0L) {
                            ctx.resources.openRawResource(resourceId).use { input ->
                                out.outputStream().use { output -> input.copyTo(output) }
                            }
                        }
                        out.isFile && out.length() > 0L
                    }.getOrDefault(false)
                }
                if (!copied) {
                    out.delete()
                    ErrorBus.report(Src.SYSTEM, "Gagal memuat wallpaper bawaan", force = true)
                } else {
                    val old = settings.value.bgFile
                    repo.save(settings.value.copy(bgType = BgType.IMAGE, bgFile = fileName))
                    if (old != fileName) withContext(Dispatchers.IO) { deleteBackground(ctx, old) }
                }
            } finally {
                _bgBusy.value = false
            }
        }
    }

    fun clearBackground() {
        viewModelScope.launch {
            val old = settings.value.bgFile
            repo.save(settings.value.copy(bgType = BgType.GRID, bgFile = ""))
            withContext(Dispatchers.IO) { deleteBackground(getApplication<Application>(), old) }
        }
    }

    fun setPin(pin: String) {
        viewModelScope.launch {
            val h = withContext(Dispatchers.Default) { makePinHash(pin) }
            repo.save(settings.value.copy(pinHash = h))
            AppLock.enabledFlow.value = true
        }
    }

    fun disablePin() {
        viewModelScope.launch {
            repo.save(settings.value.copy(pinHash = "", faceRecovery = false))
            AppLock.enabledFlow.value = false
            AppLock.locked.value = false
        }
    }

    fun setFaceRecovery(on: Boolean) {
        viewModelScope.launch { repo.save(settings.value.copy(faceRecovery = on)) }
    }

    fun setPinBio(on: Boolean) {
        viewModelScope.launch { repo.save(settings.value.copy(pinBio = on)) }
    }

    fun setBgDim(v: Float) {
        viewModelScope.launch { repo.save(settings.value.copy(bgDim = v.coerceIn(0f, 0.85f))) }
    }

    fun uploadCloudSettings() {
        CloudSync.upload(settings.value)
    }

    fun downloadCloudSettings() {
        CloudSync.download(::applyCloudSettings)
    }

    private fun applyCloudSettings(remote: CloudSettings) {
        viewModelScope.launch {
            val cur = settings.value
            if (remote.port !in 1024..65535) {
                CloudSync.reportError("Port cloud di luar rentang yang diizinkan.")
                return@launch
            }
            if (remote.port != cur.port) {
                when (val result = PortOwnerManager.releaseIfOwned(remote.port, TerminalManager.sessions.value)) {
                    PortReleaseResult.Free -> Unit
                    is PortReleaseResult.Released -> Unit
                    PortReleaseResult.InUseByOther -> {
                        _portNotice.value = "Port cloud ${remote.port} sedang dipakai proses lain. Pengaturan cloud tidak diterapkan."
                        CloudSync.reportError("Port ${remote.port} sedang dipakai proses lain; pengaturan cloud tidak diterapkan.")
                        return@launch
                    }
                    is PortReleaseResult.Failed -> {
                        CloudSync.reportError("Port cloud belum dapat dibebaskan: ${result.detail}")
                        return@launch
                    }
                }
            }
            val portChanged = remote.port != cur.port
            repo.save(cur.copy(port = remote.port, domain = normalizeDomain(remote.domain), readErrors = remote.readErrors, bgDim = remote.bgDim.coerceIn(0f, 0.85f), bgType = remote.bgType, autoStart = remote.autoStart))
            if (HostState.serviceActive.value && portChanged) {
                HostService.start(getApplication<Application>())
            }
            _portNotice.value = "Preferensi cloud diterapkan. Token, PIN, perintah terminal, dan berkas lokal tetap tidak berubah."
        }
    }

    fun save(port: Int, token: String, domain: String, startupCommand: String, startupDirectory: String) {
        viewModelScope.launch {
            val cur = settings.value
            _portNotice.value = null
            var stoppedProcesses = 0
            if (port != cur.port) {
                when (val result = PortOwnerManager.releaseIfOwned(port, TerminalManager.sessions.value)) {
                    PortReleaseResult.Free -> Unit
                    is PortReleaseResult.Released -> stoppedProcesses = result.processCount
                    PortReleaseResult.InUseByOther -> {
                        _portNotice.value = "Port $port sedang dipakai proses yang tidak bisa dipastikan milik sesi Terminal Fr3velora. Proses tidak dihentikan dan setelan belum disimpan."
                        LogBus.log(Src.SYSTEM, "Port $port ditolak: pemilik proses tidak dapat dipastikan", true)
                        return@launch
                    }
                    is PortReleaseResult.Failed -> {
                        _portNotice.value = "Port $port belum berhasil dibebaskan: ${result.detail}. Setelan belum disimpan."
                        LogBus.log(Src.SYSTEM, "Penggantian port $port gagal: ${result.detail}", true)
                        return@launch
                    }
                }
            }
            val newToken = normalizeToken(token)
            val tokenBecameReady = cur.token.isBlank() && newToken.isNotBlank()
            val tokenChanged = normalizeToken(cur.token) != newToken
            val portChanged = port != cur.port
            repo.save(
                cur.copy(
                    port = port,
                    token = newToken,
                    domain = normalizeDomain(domain),
                    startupCommand = startupCommand.trim(),
                    startupDirectory = startupDirectory.trim(),
                ),
            )
            LogBus.log(Src.SYSTEM, "Pengaturan disimpan")

            _portNotice.value = if (stoppedProcesses > 0) {
                "Proses lama di port $port dihentikan dan port dibebaskan. Jalankan aplikasi baru pada port ini di Terminal."
            } else {
                "Setelan port $port berhasil disimpan."
            }

            val app = getApplication<Application>()
            when {

                HostState.serviceActive.value && (tokenChanged || portChanged) -> HostService.start(app)

                tokenBecameReady -> HostService.start(app)
            }
        }
    }

    fun clearPortNotice() {
        _portNotice.value = null
    }
}

internal fun normalizeToken(raw: String): String = raw.trim().split(Regex("\\s+")).last()

internal fun normalizeDomain(raw: String): String =
    raw.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
