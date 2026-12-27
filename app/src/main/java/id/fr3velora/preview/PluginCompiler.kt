package id.fr3velora

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Orkestrasi: salin proyek SAF → filesDir/project/, bootstrap, jalankan compile_plugin.sh
 * lewat proot, hasil di filesDir/plugin/current.dex.
 */
object PluginCompiler {

    fun projectDir(ctx: Context): File = File(ctx.filesDir, "project").apply { mkdirs() }
    fun pluginDir(ctx: Context): File = File(ctx.filesDir, "plugin").apply { mkdirs() }
    fun currentDex(ctx: Context): File = File(pluginDir(ctx), "current.dex")

    /**
     * Salin seluruh isi tree SAF ke filesDir/project/ (overwrite).
     * Hanya file teks/kecil yang disalin; folder dipertahankan.
     */
    suspend fun copyProjectFromTree(
        ctx: Context,
        treeUri: Uri,
        maxFileBytes: Long = 2L * 1024 * 1024,
        onProgress: (String) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(ctx, treeUri)
            ?: error("Folder proyek tidak bisa dibuka.")
        val dest = projectDir(ctx)
        dest.deleteRecursively()
        dest.mkdirs()
        onProgress("Menyalin proyek ke storage internal …")
        var count = 0
        fun walk(doc: DocumentFile, target: File) {
            if (doc.isDirectory) {
                target.mkdirs()
                for (child in doc.listFiles()) {
                    val name = child.name ?: continue
                    if (name.startsWith(".")) continue
                    // Lewati folder build/gradle besar
                    if (name in listOf("build", ".gradle", ".idea", "node_modules", ".git")) continue
                    walk(child, File(target, name))
                }
            } else {
                if (doc.length() > maxFileBytes) {
                    onProgress("Dilewati (terlalu besar): ${doc.name}")
                    return
                }
                target.parentFile?.mkdirs()
                ctx.contentResolver.openInputStream(doc.uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: return
                count++
            }
        }
        walk(root, dest)
        onProgress("Tersalin $count file → ${dest.absolutePath}")
        if (count == 0) error("Folder proyek kosong atau tidak berisi sumber yang bisa disalin.")
    }

    /**
     * Jalankan compile_plugin.sh di dalam proot.
     * Bind-mount: filesDir/project → /project, filesDir/plugin → /plugin
     */
    suspend fun compile(
        ctx: Context,
        onProgress: (String) -> Unit = {},
        onLog: (String) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        if (!Distro.isReady(ctx)) error("Linux rootfs belum siap.")
        DevPackBootstrap.ensureInstalledWithCtx(ctx, onProgress)

        val project = projectDir(ctx)
        val plugin = pluginDir(ctx)
        require(project.isDirectory && project.list()?.isNotEmpty() == true) {
            "Proyek belum disalin. Pilih folder proyek dulu."
        }

        val root = Distro.rootfsDir(ctx)
        val proot = Distro.prootFile(ctx) ?: error("proot tidak ditemukan")
        val scriptHost = DevPackBootstrap.compileScript(ctx)
        require(scriptHost.isFile) { "compile_plugin.sh belum terpasang" }

        // Pastikan script executable di rootfs view
        scriptHost.setExecutable(true)

        val tmp = File(ctx.cacheDir, "proot-compile").apply { mkdirs() }
        val loader = File(ctx.applicationInfo.nativeLibraryDir, "libproot_loader.so")
        val loader32 = File(ctx.applicationInfo.nativeLibraryDir, "libproot_loader32.so")

        onProgress("Menjalankan compile_plugin.sh …")

        val args = buildList {
            add(proot.absolutePath)
            add("--kill-on-exit")
            add("--link2symlink")
            add("-0")
            add("-r"); add(root.absolutePath)
            add("-w"); add("/opt/devtools")
            add("-b"); add("/dev")
            add("-b"); add("/proc")
            // Bind project & plugin & script area
            add("-b"); add("${project.absolutePath}:/project")
            add("-b"); add("${plugin.absolutePath}:/plugin")
            add("-b"); add("${DevPackBootstrap.devtools(ctx).absolutePath}:/opt/devtools")
            add("/bin/sh")
            add("/opt/devtools/compile_plugin.sh")
        }

        val env = mapOf(
            "HOME" to ctx.filesDir.absolutePath,
            "PATH" to "/system/bin:/system/xbin",
            "TMPDIR" to tmp.absolutePath,
            "PROOT_TMP_DIR" to tmp.absolutePath,
            "PROOT_LOADER" to loader.absolutePath,
            "PROOT_LOADER_32" to loader32.absolutePath,
            "LD_LIBRARY_PATH" to ctx.applicationInfo.nativeLibraryDir,
        )

        val pb = ProcessBuilder(args)
            .directory(File(ctx.filesDir, "linux"))
            .redirectErrorStream(true)
        pb.environment().clear()
        pb.environment().putAll(env)

        val proc = pb.start()
        val log = StringBuilder()
        proc.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                log.appendLine(line)
                onLog(line)
                if (line.startsWith("==>")) onProgress(line.removePrefix("==>").trim())
            }
        }
        val code = proc.waitFor()
        if (code != 0) {
            throw IOException(
                "Compile gagal (exit $code):\n" + log.toString().takeLast(1500),
            )
        }

        val dex = currentDex(ctx)
        require(dex.isFile && dex.length() > 32) {
            "current.dex tidak dihasilkan. Log:\n" + log.toString().takeLast(800)
        }
        onProgress("Compile OK — ${dex.length()} bytes")
        dex
    }

    /** Hapus current.dex (setelah edit sumber). */
    fun invalidateDex(ctx: Context) {
        currentDex(ctx).delete()
    }
}
