package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption

data class OpProgress(
    val title: String,
    val current: String = "",
    val done: Long = 0,
    val total: Long = 0,

    val bytes: Boolean = false,
) {
    val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
}

internal class Tracker(
    private val title: String,
    private val total: Long = 0,
    private val countBytes: Boolean = false,
    private val cancelCheck: () -> Unit = {},
    private val sink: (OpProgress) -> Unit = {},
) {
    private var done = 0L
    private var current = ""
    private var last = 0L

    private fun emit(force: Boolean) {
        val now = System.nanoTime()
        if (force || now - last > 80_000_000L) {
            last = now
            sink(OpProgress(title, current, done, total, countBytes))
        }
    }

    fun start() = emit(true)

    fun ping(name: String? = null) {
        cancelCheck()
        if (name != null) current = name
        emit(false)
    }

    fun bytes(n: Long) {
        cancelCheck()
        if (countBytes) done += n
        emit(false)
    }

    fun item(name: String) {
        cancelCheck()
        current = name
        if (!countBytes) done++
        emit(false)
    }

    fun indeterminate() = Tracker(title, 0, false, cancelCheck, sink)
}

internal object FileOps {
    private const val BUF = 64 * 1024

    fun isLink(f: File) = Files.isSymbolicLink(f.toPath())

    fun exists(f: File) = Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)

    fun splitName(name: String, isDir: Boolean): Pair<String, String> {
        if (isDir) return name to ""
        if (name.lowercase().endsWith(".tar.gz") && name.length > 7) return name.dropLast(7) to name.takeLast(7)
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
    }

    fun freeName(d: File, stem: String, ext: String): String {
        var cand = stem + ext
        var i = 2
        while (exists(File(d, cand))) cand = "$stem ($i)$ext".also { i++ }
        return cand
    }

    fun sizeOf(f: File, t: Tracker? = null): Long {
        t?.ping(f.name)
        if (isLink(f)) return 0
        if (f.isFile) return f.length()
        var s = 0L
        f.listFiles()?.forEach { s += sizeOf(it, t) }
        return s
    }

    fun copyStream(input: InputStream, output: OutputStream, t: Tracker) {
        val buf = ByteArray(BUF)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            output.write(buf, 0, n)
            t.bytes(n.toLong())
        }
    }

    fun copyTree(src: File, dst: File, t: Tracker) {
        t.ping(src.name)
        val sp = src.toPath()
        if (Files.isSymbolicLink(sp)) {
            Files.createSymbolicLink(dst.toPath(), Files.readSymbolicLink(sp))
            t.item(src.name)
            return
        }
        if (src.isDirectory) {
            check(dst.mkdirs() || dst.isDirectory) { "Folder \"${dst.name}\" tidak bisa dibuat" }
            src.listFiles()?.forEach { copyTree(it, File(dst, it.name), t) }
            dst.setLastModified(src.lastModified())
            return
        }
        try {
            src.inputStream().use { i -> dst.outputStream().use { o -> copyStream(i, o, t) } }
        } catch (e: Throwable) {
            dst.delete()
            throw e
        }
        if (src.canExecute()) dst.setExecutable(true, false)
        dst.setLastModified(src.lastModified())
        t.item(src.name)
    }

    fun deleteTree(f: File, t: Tracker? = null) {
        t?.ping(f.name)
        val p = f.toPath()
        if (!Files.isSymbolicLink(p) && f.isDirectory) f.listFiles()?.forEach { deleteTree(it, t) }
        Files.deleteIfExists(p)
        t?.item(f.name)
    }

    fun move(src: File, dst: File, t: Tracker) {
        t.ping(src.name)
        try {
            Files.move(src.toPath(), dst.toPath())
        } catch (_: IOException) {
            try {
                copyTree(src, dst, t.indeterminate())
            } catch (e: Throwable) {
                deleteTree(dst)
                throw e
            }
            deleteTree(src)
        }
        t.item(src.name)
    }
}
