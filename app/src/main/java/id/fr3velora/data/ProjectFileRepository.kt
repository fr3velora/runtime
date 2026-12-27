package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardOpenOption
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class SiteManager(context: Context) {
    private val ctx = context.applicationContext
    private val legacy = File(ctx.filesDir, "site")

    val dir: File get() = if (systemRoot) File(Distro.rootfsDir(ctx), "root") else legacy

    val systemRoot: Boolean get() = Distro.isReady(ctx)

    private val projectDir: File get() = dir

    private fun hasIndex() = File(dir, "index.html").isFile

    fun migrateLegacy() {
        if (!systemRoot) return
        val kids = legacy.listFiles()?.takeIf { it.isNotEmpty() } ?: return
        val home = dir.apply { mkdirs() }
        var moved = 0
        for (k in kids) {
            val dst = File(home, k.name)
            if (exists(dst)) continue
            if (runCatching { Files.move(k.toPath(), dst.toPath()) }.isSuccess) moved++
        }
        if (moved > 0) LogBus.log(Src.SYSTEM, "$moved item dipindah ke /root")
        val left = legacy.list()?.size ?: 0
        if (left > 0) LogBus.log(Src.SYSTEM, "$left item lama tidak dipindah (nama bentrok atau gagal); masih ada di penyimpanan aplikasi")
    }

    fun scan(): SiteInfo {
        val dir = projectDir
        if (!dir.isDirectory) return SiteInfo(systemRoot = systemRoot)
        var n = 0
        var bytes = 0L
        dir.walkTopDown().onEnter { !Files.isSymbolicLink(it.toPath()) }.forEach {
            if (it.isFile) {
                n++
                bytes += it.length()
            }
        }
        val names = dir.list()?.toSet().orEmpty()
        val top = dir.listFiles()?.filter { it.isFile }.orEmpty()
        val stacks = buildList {
            if ("package.json" in names) add(Stack.NODE)
            if ("composer.json" in names || top.any { it.extension == "php" }) add(Stack.PHP)
            if ("requirements.txt" in names || "pyproject.toml" in names || top.any { it.extension == "py" }) add(Stack.PYTHON)
            if (isEmpty() && "index.html" in names) add(Stack.STATIC)
        }
        return SiteInfo(systemRoot, n, bytes, stacks, hintFor(dir, stacks, names))
    }

    private fun hintFor(dir: File, stacks: List<Stack>, names: Set<String>): List<String> {
        val first = stacks.firstOrNull() ?: return emptyList()
        return when (first) {
            Stack.NODE -> {
                val run = try {
                    val j = JSONObject(File(dir, "package.json").readText())
                    when {
                        j.optJSONObject("scripts")?.has("start") == true -> "npm install && npm start"
                        j.optString("main").isNotBlank() -> "npm install && node ${j.optString("main")}"
                        else -> "npm install && node index.js"
                    }
                } catch (_: Exception) {
                    "npm install && npm start"
                }
                listOf("pkg install nodejs npm", run)
            }
            Stack.PHP -> listOf("pkg install php84", "php84 -S 0.0.0.0:{port}")
            Stack.PYTHON -> {
                val entry = listOf("app.py", "main.py", "server.py", "manage.py").firstOrNull { it in names }
                val pip = if ("requirements.txt" in names) "pip install -r requirements.txt && " else ""
                listOf("pkg install python3 py3-pip", pip + "python3 " + (entry ?: "-m http.server {port}"))
            }
            Stack.STATIC -> listOf("pkg install python3", "python3 -m http.server {port}")
        }
    }

    fun list(rel: String): List<SiteEntry> {
        val root = dir.canonicalFile
        val d = resolve(rel, root) ?: return emptyList()
        if (!d.isDirectory) return emptyList()
        return (d.listFiles() ?: emptyArray())
            .map {
                SiteEntry(
                    name = it.name,
                    path = it.relativeTo(root).path,
                    isDir = it.isDirectory,
                    size = if (it.isFile) it.length() else 0,
                    children = if (it.isDirectory) it.list()?.size ?: 0 else 0,
                    modified = it.lastModified(),
                )
            }
            .sortedWith(compareByDescending<SiteEntry> { it.isDir }.thenBy { it.name.lowercase() })
    }

    fun isDir(rel: String): Boolean = resolve(rel)?.isDirectory == true

    fun read(rel: String): FilePreview? {
        val f = resolve(rel)?.takeIf { it.isFile } ?: return null
        val limit = 512 * 1024
        val buf = ByteArray(limit)
        val got = f.inputStream().use { ins ->
            var total = 0
            while (total < limit) {
                val r = ins.read(buf, total, limit - total)
                if (r < 0) break
                total += r
            }
            total
        }
        val truncated = f.length() > got
        val nul = (0 until minOf(got, 8000)).any { buf[it] == 0.toByte() }
        var text = if (nul) null else decode(buf, got, strict = !truncated)
        var crlf = false
        if (text != null && text.contains("\r\n")) {
            crlf = true
            text = text.replace("\r\n", "\n")
        }
        return FilePreview(rel, f.name, f.length(), text, truncated, crlf)
    }

    private fun decode(b: ByteArray, n: Int, strict: Boolean): String? = try {
        val action = if (strict) CodingErrorAction.REPORT else CodingErrorAction.REPLACE
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(action)
            .onUnmappableCharacter(action)
            .decode(ByteBuffer.wrap(b, 0, n))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    suspend fun write(rel: String, text: String, crlf: Boolean): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val f = resolve(rel)?.takeIf { it.isFile } ?: error("File tidak ditemukan")
            val bytes = (if (crlf) text.replace("\n", "\r\n") else text).toByteArray(Charsets.UTF_8)
            val tmp = File(f.parentFile, ".${f.name}.fvl-tmp")
            try {
                tmp.writeBytes(bytes)
                if (f.canExecute()) tmp.setExecutable(true, false)
                Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally {
                tmp.delete()
            }
            bytes.size.toLong()
        }
    }

    private fun resolve(rel: String, rootDir: File = dir): File? {
        val root = rootDir.canonicalFile
        val f = File(root, rel).canonicalFile
        val base = root.path
        return if (f.path == base || f.path.startsWith(base + File.separator)) f else null
    }

    fun ensureSample() {
        if (systemRoot) return
        if (!hasIndex() && (dir.listFiles()?.isEmpty() != false)) writeSample()
    }

    fun writeSample() {
        if (systemRoot) return
        deleteTree(dir)
        dir.mkdirs()
        File(dir, "index.html").writeText(SAMPLE_HTML)
    }

    private fun join(a: String, b: String) = if (a.isEmpty()) b else "$a/$b"

    private fun validName(n: String): String {
        val t = n.trim()
        require(t.isNotEmpty()) { "Nama tidak boleh kosong" }
        require(t != "." && t != "..") { "Nama tidak valid" }
        require(!t.contains('/') && !t.contains('\u0000')) { "Nama tidak boleh mengandung /" }
        require(t.length <= 200) { "Nama terlalu panjang" }
        return t
    }

    private fun resolveDir(rel: String): File = resolve(rel)?.takeIf { it.isDirectory } ?: error("Folder tidak valid")

    private fun entry(rel: String): File {
        require(rel.isNotEmpty()) { "Folder akar tidak bisa diubah" }
        val root = dir.canonicalFile
        val parent = resolve(rel.substringBeforeLast('/', ""), root) ?: error("Path di luar folder situs")
        val e = File(parent, validName(rel.substringAfterLast('/')))
        require(Files.exists(e.toPath(), LinkOption.NOFOLLOW_LINKS)) { "File tidak ditemukan" }
        return e
    }

    private fun exists(f: File) = FileOps.exists(f)

    private fun freeName(d: File, stem: String, ext: String) = FileOps.freeName(d, stem, ext)

    private fun deleteTree(f: File) = FileOps.deleteTree(f)

    suspend fun createFile(relDir: String, name: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val n = validName(name)
            val f = File(resolveDir(relDir), n)
            require(!exists(f)) { "\"$n\" sudah ada" }
            f.createNewFile()
            join(relDir, n)
        }
    }

    suspend fun createFolder(relDir: String, name: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val n = validName(name)
            val f = File(resolveDir(relDir), n)
            require(!exists(f)) { "\"$n\" sudah ada" }
            check(f.mkdir()) { "Folder tidak bisa dibuat" }
            join(relDir, n)
        }
    }

    suspend fun rename(rel: String, newName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val src = entry(rel)
            val n = validName(newName)
            val dst = File(src.parentFile, n)
            require(!exists(dst)) { "\"$n\" sudah ada" }
            Files.move(src.toPath(), dst.toPath())
            join(rel.substringBeforeLast('/', ""), n)
        }
    }

    suspend fun paste(
        rels: List<String>,
        destRel: String,
        cut: Boolean,
        progress: (OpProgress) -> Unit = {},
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val dest = resolve(destRel.trim().trim('/'))?.takeIf { it.isDirectory }
                ?: error("Folder tujuan tidak ditemukan")
            val destPath = dest.canonicalPath
            val title = if (cut) "Memindahkan…" else "Menyalin…"
            val scan = Tracker(title, cancelCheck = { ensureActive() }, sink = progress)
            scan.ping("Menyiapkan…")

            val sources = rels.mapNotNull { r ->
                val f = runCatching { entry(r) }.getOrNull() ?: return@mapNotNull null
                if (cut) entry(r)
                f
            }
            require(sources.isNotEmpty()) { "Item sudah tidak ada" }
            for (s in sources) {
                if (s.isDirectory && !FileOps.isLink(s)) {
                    val sp = s.canonicalPath
                    require(destPath != sp && !destPath.startsWith(sp + File.separator)) {
                        "Folder tidak bisa ditempel ke dalam dirinya sendiri"
                    }
                }
            }

            val t = if (cut) {
                Tracker(title, sources.size.toLong(), false, { ensureActive() }, progress)
            } else {
                Tracker(title, sources.sumOf { FileOps.sizeOf(it, scan) }, true, { ensureActive() }, progress)
            }
            t.start()
            var n = 0
            for (s in sources) {
                if (cut && s.parentFile?.canonicalPath == destPath) continue
                val (stem, ext) = FileOps.splitName(s.name, s.isDirectory && !FileOps.isLink(s))
                val dst = File(dest, freeName(dest, stem, ext))
                try {
                    if (cut) FileOps.move(s, dst, t) else FileOps.copyTree(s, dst, t)
                } catch (e: Throwable) {
                    if (!cut) deleteTree(dst)
                    throw e
                }
                n++
            }
            LogBus.log(Src.SYSTEM, (if (cut) "Dipindahkan: " else "Disalin: ") + "$n item")
            n
        }
    }

    suspend fun duplicate(rel: String, progress: (OpProgress) -> Unit = {}): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val src = entry(rel)
            val parent = src.parentFile
                ?: error("Path sumber tidak memiliki folder induk: ${src.absolutePath}")
            val (stem, ext) = FileOps.splitName(src.name, src.isDirectory && !FileOps.isLink(src))
            val name = freeName(parent, "$stem salinan", ext)
            val dst = File(parent, name)
            val check = { ensureActive() }
            val t = Tracker("Menggandakan…", FileOps.sizeOf(src, Tracker("", cancelCheck = check)), true, check, progress)
            t.start()
            try {
                FileOps.copyTree(src, dst, t)
            } catch (e: Throwable) {
                deleteTree(dst)
                throw e
            }
            join(rel.substringBeforeLast('/', ""), name)
        }
    }

    suspend fun delete(rels: List<String>, progress: (OpProgress) -> Unit = {}): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val targets = rels.map { entry(it) }
            val t = Tracker("Menghapus…", cancelCheck = { ensureActive() }, sink = progress)
            t.start()
            var n = 0
            for (f in targets) {
                FileOps.deleteTree(f, t)
                n++
            }
            LogBus.log(Src.SYSTEM, "Dihapus: $n item")
            n
        }
    }

    suspend fun extract(rel: String, intoNewFolder: Boolean, progress: (OpProgress) -> Unit = {}): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val arc = resolve(rel)?.takeIf { it.isFile } ?: error("Arsip tidak ditemukan")
            val parent = arc.parentFile ?: error("Folder tidak valid")
            val target = if (intoNewFolder) File(parent, freeName(parent, archiveStem(arc.name), "")).also { it.mkdirs() } else parent
            val lower = arc.name.lowercase()
            val isZip = lower.endsWith(".zip")
            val isTar = lower.endsWith(".tar") || lower.endsWith(".tar.gz") || lower.endsWith(".tgz") ||
                lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") || lower.endsWith(".tar.xz") || lower.endsWith(".txz")

            val entries = if (isZip) runCatching { ZipFile(arc).use { it.size().toLong() } }.getOrDefault(0L) else 0L
            val t = Tracker("Mengekstrak…", entries, false, { ensureActive() }, progress)
            t.start()
            val n = try {
                when {
                    isZip -> unzipTo(arc, target, t)
                    isTar -> untarTo(arc, target, lower, t)
                    lower.endsWith(".gz") -> ungzipTo(arc, target, t)
                    else -> error("Format arsip tidak didukung")
                }
            } catch (e: Throwable) {
                if (intoNewFolder) deleteTree(target)
                throw e
            }
            if (n == 0) {
                if (intoNewFolder) deleteTree(target)
                error("Arsip kosong")
            }
            LogBus.log(Src.SYSTEM, "Ekstrak ${arc.name}: $n file")
            n
        }
    }

    private fun inside(out: File, base: String) = out.path == base || out.path.startsWith(base + File.separator)

    private fun unzipTo(arc: File, target: File, t: Tracker): Int {
        val base = target.canonicalPath
        var n = 0
        var bytes = 0L
        ZipInputStream(arc.inputStream().buffered(1 shl 16)).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                val name = e.name
                val out = File(target, name).canonicalFile
                t.item(name)
                when {
                    name.isBlank() || name.startsWith("__MACOSX") -> Unit
                    !inside(out, base) -> LogBus.log(Src.SYSTEM, "ZIP: entri tidak aman dilewati ($name)", true)
                    e.isDirectory -> ensureOutputDirectory(out)
                    else -> {
                        ensureNewOutputFile(out)
                        Files.newOutputStream(out.toPath(), StandardOpenOption.CREATE_NEW).use { FileOps.copyStream(zin, it, t) }
                        n++
                        bytes += out.length()
                        enforceExtractionBudget(n, bytes)
                    }
                }
                e = zin.nextEntry
            }
        }
        return n
    }

    private fun untarTo(arc: File, target: File, archiveName: String, t: Tracker): Int {
        val base = target.canonicalPath
        var n = 0
        var bytes = 0L
        val raw = arc.inputStream().buffered(1 shl 16)
        val payload = when {
            archiveName.endsWith(".tar.gz") || archiveName.endsWith(".tgz") -> GZIPInputStream(raw)
            archiveName.endsWith(".tar.bz2") || archiveName.endsWith(".tbz2") -> BZip2CompressorInputStream(raw, true)
            archiveName.endsWith(".tar.xz") || archiveName.endsWith(".txz") -> XZCompressorInputStream(raw, true)
            else -> raw
        }
        TarArchiveInputStream(payload).use { tin ->
            var e = tin.nextEntry as TarArchiveEntry?
            while (e != null) {
                val out = File(target, e.name).canonicalFile
                t.item(e.name)
                when {
                    !inside(out, base) -> LogBus.log(Src.SYSTEM, "TAR: entri tidak aman dilewati (${e.name})", true)
                    e.isSymbolicLink || e.isLink -> Unit
                    e.isDirectory -> ensureOutputDirectory(out)
                    e.isFile -> {
                        ensureNewOutputFile(out)
                        Files.newOutputStream(out.toPath(), StandardOpenOption.CREATE_NEW).use { FileOps.copyStream(tin, it, t) }
                        if (e.mode and 0b001001001 != 0) out.setExecutable(true, false)
                        n++
                        bytes += out.length()
                        enforceExtractionBudget(n, bytes)
                    }
                }
                e = tin.nextEntry as TarArchiveEntry?
            }
        }
        return n
    }

    private fun ungzipTo(arc: File, target: File, t: Tracker): Int {
        val out = File(target, archiveStem(arc.name)).canonicalFile
        require(inside(out, target.canonicalPath)) { "Nama file arsip tidak aman" }
        ensureNewOutputFile(out)
        GZIPInputStream(arc.inputStream().buffered(1 shl 16)).use { input ->
            Files.newOutputStream(out.toPath(), StandardOpenOption.CREATE_NEW).use { FileOps.copyStream(input, it, t) }
        }
        enforceExtractionBudget(1, out.length())
        return 1
    }

    private fun ensureOutputDirectory(out: File) {
        if (out.exists()) require(out.isDirectory) { "Tidak bisa mengekstrak: ${out.name} sudah ada dan bukan folder" }
        else require(out.mkdirs() || out.isDirectory) { "Gagal membuat folder ${out.name}" }
    }

    private fun ensureNewOutputFile(out: File) {
        out.parentFile?.let(::ensureOutputDirectory)
        require(!out.exists()) { "Tidak bisa mengekstrak: file ${out.name} sudah ada" }
    }

    suspend fun compress(rels: List<String>, relDir: String, progress: (OpProgress) -> Unit = {}): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val d = resolveDir(relDir)
            val sources = rels.map { entry(it) }
            require(sources.isNotEmpty()) { "Tidak ada yang dipilih" }
            val stem = if (sources.size == 1) sources[0].name else "arsip-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val outName = freeName(d, stem, ".zip")
            val out = File(d, outName)
            val check = { ensureActive() }
            val size = sources.sumOf { FileOps.sizeOf(it, Tracker("", cancelCheck = check)) }
            val t = Tracker("Membuat ZIP…", size, true, check, progress)
            t.start()
            try {
                ZipOutputStream(out.outputStream().buffered(1 shl 16)).use { z ->
            for (s in sources) addToZip(z, s, s.name, out, t)
                }
            } catch (e: Throwable) {
                out.delete()
                throw e
            }
            LogBus.log(Src.SYSTEM, "ZIP dibuat: $outName")
            outName
        }
    }

    suspend fun backupToUri(
        rels: List<String>,
        destination: Uri,
        progress: (OpProgress) -> Unit = {},
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val sources = rels.distinct().map { entry(it) }
            require(sources.isNotEmpty()) { "Tidak ada file atau folder yang dipilih" }
            val check = { ensureActive() }
            val size = sources.sumOf { FileOps.sizeOf(it, Tracker("", cancelCheck = check)) }
            val tracker = Tracker("Membuat backup ZIP…", size, true, check, progress)
            tracker.start()
            val output = ctx.contentResolver.openOutputStream(destination, "wt")
                ?: error("Lokasi tujuan tidak bisa ditulis")
            try {
                ZipOutputStream(output.buffered(1 shl 16)).use { zip ->
                    for (source in sources) addToZip(zip, source, source.name, null, tracker)
                }
            } catch (e: Throwable) {
                runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, destination) }
                throw e
            }
            LogBus.log(Src.SYSTEM, "Backup ZIP selesai: ${sources.size} item")
            sources.size
        }
    }

    private fun enforceExtractionBudget(files: Int, bytesSoFar: Long) {


        require(files <= MAX_EXTRACTED_FILES) {
            "Arsip berisi terlalu banyak file (maksimal $MAX_EXTRACTED_FILES)"
        }
        require(bytesSoFar <= MAX_EXTRACTED_BYTES) {
            "Ukuran hasil ekstraksi terlalu besar (maksimal 512 MiB)"
        }
    }

    private fun addToZip(z: ZipOutputStream, f: File, name: String, skip: File?, t: Tracker) {
        if (Files.isSymbolicLink(f.toPath()) || skip?.path == f.path) return
        if (f.isDirectory) {
            val kids = f.listFiles().orEmpty().sortedBy { it.name }
            if (kids.isEmpty()) {
                z.putNextEntry(ZipEntry("$name/").also { it.time = f.lastModified() })
                z.closeEntry()
            }
            for (k in kids) addToZip(z, k, "$name/${k.name}", skip, t)
            return
        }
        z.putNextEntry(ZipEntry(name).also { it.time = f.lastModified() })
        f.inputStream().use { FileOps.copyStream(it, z, t) }
        z.closeEntry()
        t.item(f.name)
    }

    suspend fun importFiles(uris: List<Uri>, relDir: String, progress: (OpProgress) -> Unit = {}): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val target = resolveDir(relDir)
            val jobs = uris.mapNotNull { u ->
                displayName(u)?.substringAfterLast('/')?.takeIf { it.isNotBlank() && it != ".." }?.let { Triple(u, it, sizeOf(u)) }
            }

            val byBytes = jobs.isNotEmpty() && jobs.all { it.third > 0 }
            val t = Tracker(
                "Mengupload…",
                if (byBytes) jobs.sumOf { it.third } else jobs.size.toLong(),
                byBytes,
                { ensureActive() },
                progress,
            )
            t.start()
            var n = 0
            for ((u, originalName, _) in jobs) {
                val (stem, ext) = FileOps.splitName(originalName, false)
                val name = FileOps.freeName(target, stem, ext)
                t.ping(name)
                val tmp = File(target, ".$name.fvl-up")
                try {
                    val input = ctx.contentResolver.openInputStream(u) ?: continue
                    input.use { i -> tmp.outputStream().use { o -> FileOps.copyStream(i, o, t) } }
                    Files.move(tmp.toPath(), File(target, name).toPath(), StandardCopyOption.ATOMIC_MOVE)
                } finally {
                    tmp.delete()
                }
                t.item(name)
                n++
            }
            if (n == 0) error("Tidak ada file yang bisa dibaca")
            LogBus.log(Src.SYSTEM, "Upload selesai: $n file")
            n
        }
    }

    suspend fun importFolder(tree: Uri, relDir: String, progress: (OpProgress) -> Unit = {}): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val target = resolveDir(relDir)
            val root = DocumentFile.fromTreeUri(ctx, tree) ?: error("Folder tidak bisa dibaca")
            val dst = File(target, validName(root.name ?: "folder")).also { it.mkdirs() }
            val t = Tracker("Mengupload folder…", cancelCheck = { ensureActive() }, sink = progress)
            t.start()
            val n = copyTree(root, dst, t)
            if (n == 0) error("Folder kosong")
            LogBus.log(Src.SYSTEM, "Upload folder selesai: $n file")
            n
        }
    }

    private fun displayName(u: Uri): String? =
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: DocumentFile.fromSingleUri(ctx, u)?.name

    private fun sizeOf(u: Uri): Long =
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
        } ?: -1L

    private fun copyTree(src: DocumentFile, dst: File, t: Tracker): Int {
        var n = 0
        for (c in src.listFiles()) {
            val name = c.name ?: continue
            if (name == ".." || name.contains('/')) continue
            t.ping(name)
            val targetName = if (c.isDirectory) {
                FileOps.freeName(dst, name, "")
            } else {
                val (stem, ext) = FileOps.splitName(name, false)
                FileOps.freeName(dst, stem, ext)
            }
            val target = File(dst, targetName)
            if (c.isDirectory) {
                target.mkdirs()
                n += copyTree(c, target, t)
            } else {
                val tmp = File(target.parentFile, ".${target.name}.fvl-up")
                tmp.delete()
                val copied = ctx.contentResolver.openInputStream(c.uri)?.use { i ->
                    tmp.outputStream().use { o -> FileOps.copyStream(i, o, t) }
                    true
                } ?: false
                if (copied) {
                    Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
                } else {
                    tmp.delete()
                    continue
                }
                t.item(targetName)
                n++
            }
        }
        return n
    }

    private companion object {
        const val MAX_EXTRACTED_FILES = 10_000
        const val MAX_EXTRACTED_BYTES = 512L * 1024 * 1024

        val SAMPLE_HTML = """
            <!doctype html>
            <html lang="id">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <title>WebHost aktif</title>
              <style>
                :root{--accent:#ff5c3a}
                *{box-sizing:border-box}
                body{margin:0;min-height:100vh;display:grid;place-items:center;padding:24px;background:#0a0d13;color:#e7ebf3;font-family:system-ui,sans-serif;text-align:center}
                main{max-width:420px}
                .ico{display:grid;place-items:center;width:64px;height:64px;margin:0 auto 18px;border:1px solid rgba(255,92,58,.35);border-radius:18px;background:rgba(255,92,58,.12);color:var(--accent)}
                h1{font-size:1.6rem;margin:.2em 0}
                p{color:#98a2b6;line-height:1.6}
                code{background:#161c28;border:1px solid #212a3b;padding:.2em .5em;border-radius:6px;color:#ff7a5e}
              </style>
            </head>
            <body>
              <main>
                <div class="ico"><svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20"/><path d="M2 12h20"/></svg></div>
                <h1>Halaman contoh</h1>
                <p>Upload proyekmu ke Root lewat tab <code>File</code>.</p>
              </main>
            </body>
            </html>
        """.trimIndent()
    }
}
