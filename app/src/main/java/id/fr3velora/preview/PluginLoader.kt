package id.fr3velora

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import dalvik.system.InMemoryDexClassLoader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.zip.ZipInputStream

/** Preview hanya aktif di build debug (host): memuat dex = menjalankan kode sembarang. */
internal fun Context.isPreviewHost(): Boolean =
    applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

internal object PluginLoader {
    private const val ENTRY_CLASS = "id.fr3velora.plugin.PreviewEntry"
    private const val MAX_BYTES = 20 * 1024 * 1024

    /** Muat dari filesDir/plugin/current.dex (hasil compile on-device). */
    fun loadCurrent(context: Context): PluginEntry {
        val dex = PluginCompiler.currentDex(context)
        require(dex.isFile) { "Belum ada current.dex. Tekan Preview untuk compile." }
        return loadBytes(context, dex.readBytes())
    }

    /** Muat dari File lokal. */
    fun loadFile(context: Context, file: File): PluginEntry {
        require(file.isFile) { "File dex tidak ada: ${file.absolutePath}" }
        return loadBytes(context, file.readBytes())
    }

    /** Menerima plugin.dex langsung, atau .zip artifact CI yang berisi plugin.dex. Panggil di thread IO. */
    fun load(context: Context, uri: Uri): PluginEntry {
        check(context.isPreviewHost()) { "Preview hanya tersedia di build host (debug)." }
        val raw = context.contentResolver.openInputStream(uri)?.use { readLimited(it) }
            ?: error("File tidak bisa dibuka.")
        val dex = if (isZip(raw)) dexFromZip(raw) else raw
        return loadBytes(context, dex)
    }

    private fun loadBytes(context: Context, raw: ByteArray): PluginEntry {
        check(context.isPreviewHost()) { "Preview hanya tersedia di build host (debug)." }
        val dex = if (isZip(raw)) dexFromZip(raw) else raw
        require(dex.size > 8 && String(dex, 0, 3) == "dex") { "Bukan file dex yang valid." }

        val loader = InMemoryDexClassLoader(ByteBuffer.wrap(dex), context.classLoader)
        val entry = loader.loadClass(ENTRY_CLASS).getDeclaredConstructor().newInstance() as PluginEntry
        require(entry.apiVersion == PLUGIN_API_VERSION) {
            "Versi plugin ${entry.apiVersion} tidak cocok dengan host $PLUGIN_API_VERSION. Install ulang APK host."
        }
        return entry
    }

    private fun isZip(b: ByteArray) = b.size > 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte()

    private fun dexFromZip(zip: ByteArray): ByteArray {
        ZipInputStream(ByteArrayInputStream(zip)).use { input ->
            while (true) {
                val item = input.nextEntry ?: break
                val name = item.name.substringAfterLast('/')
                if (name == "plugin.dex" || name == "current.dex" || name == "classes.dex") {
                    return readLimited(input)
                }
            }
        }
        error("Di dalam zip tidak ada plugin.dex / current.dex.")
    }

    private fun readLimited(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            require(out.size() + n <= MAX_BYTES) { "File terlalu besar (maks 20 MB)." }
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
