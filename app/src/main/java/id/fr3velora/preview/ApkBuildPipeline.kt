package id.fr3velora

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Status build yang ditampilkan di layar lock.
 */
data class BuildLockState(
    val active: Boolean = false,
    val title: String = "Build APK",
    val step: String = "",
    val fraction: Float? = null,
    val log: List<String> = emptyList(),
    val success: Boolean? = null,
    val resultPath: String? = null,
    /** Path APK instalabel (jika berhasil). */
    val apkPath: String? = null,
    val error: String? = null,
)

/**
 * Pipeline Build = APK instalabel (bukan hanya dex).
 *
 * Langkah:
 * 1. Inspeksi folder proyek (versi JDK/Kotlin/Compose/dll.)
 * 2. Sesuaikan properti host
 * 3. Bootstrap JDK + Gradle + Android SDK (commandlinetools) di rootfs — sekali unduh
 * 4. `gradle assembleDebug` (atau assembleRelease bila keystore user ada)
 * 5. Salin .apk ke filesDir/builds/ + siap di-install via FileProvider
 *
 * Preview tetap memakai pipeline dex terpisah.
 */
object ApkBuildPipeline {

    private const val GRADLE_VERSION = "8.11.1"
    private const val CMDLINE_TOOLS_VERSION = "11076708" // Android commandlinetools linux
    private const val BUILD_TOOLS = "35.0.0"
    private const val PLATFORM = "android-35"

    fun buildsDir(ctx: Context): File = File(ctx.filesDir, "builds").apply { mkdirs() }

    fun sdkDir(ctx: Context): File = File(Distro.rootfsDir(ctx), "opt/android-sdk")
    fun gradleDir(ctx: Context): File = File(Distro.rootfsDir(ctx), "opt/gradle-$GRADLE_VERSION")

    suspend fun run(
        ctx: Context,
        treeUri: Uri?,
        onState: (BuildLockState) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val log = mutableListOf<String>()
        fun emit(
            step: String,
            fraction: Float? = null,
            success: Boolean? = null,
            result: String? = null,
            apk: String? = null,
            error: String? = null,
        ) {
            onState(
                BuildLockState(
                    active = success == null && error == null,
                    title = "Build APK",
                    step = step,
                    fraction = fraction,
                    log = log.toList(),
                    success = success,
                    resultPath = result,
                    apkPath = apk,
                    error = error,
                ),
            )
        }
        fun line(s: String) {
            log += s
            while (log.size > 150) log.removeAt(0)
        }

        try {
            emit("Mengunci UI…", 0.02f)
            line("== FR3VELORA Build APK (on-device) ==")
            line("Ini pipeline APK instalabel — berbeda dari Preview (dex).")

            if (!Distro.isReady(ctx)) {
                error("Linux rootfs belum siap. Pasang distro dari Dashboard dulu.")
            }

            // 1) Salin proyek
            if (treeUri != null) {
                emit("Menyalin folder proyek…", 0.06f)
                PluginCompiler.copyProjectFromTree(ctx, treeUri) {
                    line(it)
                    emit(it, 0.08f)
                }
            }
            val project = PluginCompiler.projectDir(ctx)
            if (!project.isDirectory || project.list().isNullOrEmpty()) {
                error("Proyek kosong. Pilih folder proyek (yang berisi Gradle / app/) dulu.")
            }

            // 2) Inspeksi
            emit("Memeriksa versi & struktur…", 0.12f)
            val report = ProjectInspector.inspectLocal(project)
            line("Kotlin files: ${report.kotlinFileCount}")
            line("Gradle: ${report.hasGradle} · Manifest: ${report.hasAndroidManifest}")
            report.detectedKotlinVersion?.let { line("Kotlin: $it (host ${ProjectInspector.HOST_KOTLIN})") }
            report.detectedComposeBom?.let { line("Compose BOM: $it") }
            report.detectedJvmTarget?.let { line("JVM: $it") }
            report.warnings.forEach { line("⚠ $it") }
            if (!report.ok) error(report.issues.joinToString("\n"))
            if (!report.hasGradle) {
                error(
                    "Folder ini bukan proyek Android Gradle (tidak ada *.gradle.kts). " +
                        "Untuk Preview-only pakai tombol Preview. Build APK butuh proyek lengkap (settings.gradle, app/).",
                )
            }

            // Marker penyesuaian
            File(project, ".fvx-build.properties").writeText(
                """
                host.kotlin=${ProjectInspector.HOST_KOTLIN}
                host.composeBom=${ProjectInspector.HOST_COMPOSE_BOM}
                host.jvm=${ProjectInspector.HOST_JVM}
                host.minSdk=${ProjectInspector.HOST_MIN_SDK}
                host.compileSdk=${ProjectInspector.HOST_COMPILE_SDK}
                build.mode=apk
                """.trimIndent() + "\n",
            )

            // 3) Pastikan JDK (dev pack)
            emit("Menyiapkan JDK 17…", 0.18f)
            DevPackBootstrap.ensureInstalledWithCtx(ctx) {
                line(it)
                emit(it, 0.2f)
            }

            // 4) Gradle
            emit("Menyiapkan Gradle $GRADLE_VERSION…", 0.28f)
            ensureGradle(ctx) { line(it); emit(it, 0.3f) }

            // 5) Android SDK (commandlinetools + platform + build-tools)
            emit("Menyiapkan Android SDK (unduh besar, sekali)…", 0.35f)
            ensureAndroidSdk(ctx) { line(it); emit(it, 0.45f) }

            // 6) Jalankan Gradle assembleDebug
            emit("Menjalankan Gradle assembleDebug…", 0.55f)
            line("Ini bisa lama (dependency + compile). Jangan tutup app.")
            val apkBuilt = runGradleAssemble(ctx, project) { msg ->
                line(msg)
                if (msg.startsWith("> ") || msg.contains("BUILD") || msg.contains("Task")) {
                    emit(msg.take(80), 0.7f)
                }
            }

            // 7) Simpan ke builds/
            emit("Menyimpan APK…", 0.9f)
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val outDir = File(buildsDir(ctx), "apk-$stamp").apply { mkdirs() }
            val outApk = File(outDir, apkBuilt.name)
            apkBuilt.copyTo(outApk, overwrite = true)
            File(outDir, "build-report.txt").writeText(
                buildString {
                    appendLine("FR3VELORA APK Build")
                    appendLine("time=$stamp")
                    appendLine("apk=${outApk.absolutePath}")
                    appendLine("bytes=${outApk.length()}")
                    appendLine()
                    log.forEach { appendLine(it) }
                },
            )
            File(buildsDir(ctx), "latest-apk.txt").writeText(outApk.absolutePath)
            line("APK: ${outApk.absolutePath} (${outApk.length()} bytes)")

            emit(
                "Build APK selesai — siap diinstal",
                1f,
                success = true,
                result = outApk.absolutePath,
                apk = outApk.absolutePath,
            )
            outApk
        } catch (e: Throwable) {
            line("ERROR: ${e.message}")
            emit(
                step = "Build gagal",
                success = false,
                error = e.message ?: e.javaClass.simpleName,
            )
            throw e
        }
    }

    /** Intent install APK (butuh REQUEST_INSTALL_PACKAGES di Android 8+). */
    fun installIntent(ctx: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.build.provider", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    // ── Gradle ──────────────────────────────────────────────────────

    private fun ensureGradle(ctx: Context, onProgress: (String) -> Unit) {
        val dir = gradleDir(ctx)
        val bin = File(dir, "bin/gradle")
        if (bin.isFile) {
            onProgress("Gradle sudah terpasang")
            return
        }
        onProgress("Mengunduh Gradle $GRADLE_VERSION…")
        val tmp = File(ctx.cacheDir, "gradle-$GRADLE_VERSION-bin.zip")
        val url = "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
        download(url, tmp)
        onProgress("Mengekstrak Gradle…")
        dir.parentFile?.mkdirs()
        dir.deleteRecursively()
        unzipTo(tmp, File(Distro.rootfsDir(ctx), "opt"))
        // zip berisi gradle-8.11.1/
        val extracted = File(Distro.rootfsDir(ctx), "opt/gradle-$GRADLE_VERSION")
        if (!extracted.isDirectory) {
            // kadang struktur beda
            File(Distro.rootfsDir(ctx), "opt").listFiles()
                ?.firstOrNull { it.name.startsWith("gradle-") && File(it, "bin/gradle").isFile }
                ?.let { it.renameTo(dir) }
        }
        File(dir, "bin").listFiles()?.forEach { it.setExecutable(true) }
        require(File(dir, "bin/gradle").isFile) { "Gradle gagal diekstrak" }
        tmp.delete()
        onProgress("Gradle siap")
    }

    // ── Android SDK ─────────────────────────────────────────────────

    private fun ensureAndroidSdk(ctx: Context, onProgress: (String) -> Unit) {
        val sdk = sdkDir(ctx)
        val platform = File(sdk, "platforms/$PLATFORM")
        val bt = File(sdk, "build-tools/$BUILD_TOOLS")
        if (platform.isDirectory && bt.isDirectory) {
            onProgress("Android SDK sudah terpasang")
            return
        }
        sdk.mkdirs()

        // commandlinetools
        val cmdtools = File(sdk, "cmdline-tools/latest")
        if (!File(cmdtools, "bin/sdkmanager").isFile) {
            onProgress("Mengunduh Android commandlinetools…")
            val zip = File(ctx.cacheDir, "cmdline-tools.zip")
            // Google official
            val urls = listOf(
                "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip",
            )
            var ok = false
            var last: Exception? = null
            for (u in urls) {
                try {
                    download(u, zip)
                    ok = true
                    break
                } catch (e: Exception) {
                    last = e
                    onProgress("Gagal unduh cmdtools: ${e.message?.take(60)}")
                }
            }
            if (!ok) throw IOException("Gagal unduh commandlinetools", last)
            onProgress("Mengekstrak commandlinetools…")
            val staging = File(sdk, "cmdline-tools/staging").apply { deleteRecursively(); mkdirs() }
            unzipTo(zip, staging)
            // struktur: cmdline-tools/bin/... → latest/
            val inner = staging.listFiles()?.firstOrNull { File(it, "bin/sdkmanager").isFile || it.name == "cmdline-tools" }
            cmdtools.parentFile?.mkdirs()
            cmdtools.deleteRecursively()
            when {
                inner != null && File(inner, "bin/sdkmanager").isFile -> inner.renameTo(cmdtools)
                inner != null -> {
                    val nested = inner.listFiles()?.firstOrNull { File(it, "bin/sdkmanager").isFile }
                    nested?.renameTo(cmdtools) ?: error("Struktur commandlinetools tidak dikenali")
                }
                else -> error("commandlinetools tidak ditemukan dalam zip")
            }
            File(cmdtools, "bin").listFiles()?.forEach { it.setExecutable(true) }
            zip.delete()
        }

        onProgress("sdkmanager: platform + build-tools (bisa >500MB)…")
        runSdkManager(
            ctx,
            listOf(
                "platforms;$PLATFORM",
                "build-tools;$BUILD_TOOLS",
                "platform-tools",
            ),
            onProgress,
        )
        require(platform.isDirectory) { "Platform $PLATFORM gagal terpasang" }
        require(bt.isDirectory) { "build-tools $BUILD_TOOLS gagal terpasang" }
        onProgress("Android SDK siap")
    }

    private fun runSdkManager(ctx: Context, packages: List<String>, onProgress: (String) -> Unit) {
        val sdk = sdkDir(ctx)
        val sm = File(sdk, "cmdline-tools/latest/bin/sdkmanager")
        require(sm.isFile) { "sdkmanager tidak ada" }
        sm.setExecutable(true)
        val jdk = File(DevPackBootstrap.devtools(ctx), "jdk-17")
        // Terima lisensi otomatis
        val pb = ProcessBuilder(
            listOf(sm.absolutePath, "--sdk_root=${sdk.absolutePath}") + packages,
        ).redirectErrorStream(true)
        pb.environment()["JAVA_HOME"] = jdk.absolutePath
        pb.environment()["PATH"] = "${File(jdk, "bin").absolutePath}:${pb.environment()["PATH"] ?: ""}"
        // yes ke lisensi
        val proc = pb.start()
        proc.outputStream.use { out ->
            repeat(50) { out.write("y\n".toByteArray()) }
            out.flush()
        }
        proc.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                if (line.isNotBlank()) onProgress(line.take(100))
            }
        }
        val code = proc.waitFor()
        if (code != 0) {
            // beberapa lingkungan gagal sdkmanager; lanjut jika folder sudah ada
            val platform = File(sdk, "platforms/$PLATFORM")
            if (!platform.isDirectory) {
                throw IOException("sdkmanager exit $code — pastikan jaringan stabil & ruang storage cukup")
            }
        }
    }

    // ── Gradle assemble ─────────────────────────────────────────────

    private fun runGradleAssemble(
        ctx: Context,
        project: File,
        onLog: (String) -> Unit,
    ): File {
        val jdk = File(DevPackBootstrap.devtools(ctx), "jdk-17")
        val gradle = File(gradleDir(ctx), "bin/gradle")
        val sdk = sdkDir(ctx)
        require(File(jdk, "bin/java").isFile) { "JDK tidak siap" }
        require(gradle.isFile) { "Gradle tidak siap" }

        // local.properties
        File(project, "local.properties").writeText("sdk.dir=${sdk.absolutePath}\n")

        // Prefer gradlew jika ada
        val wrapper = File(project, "gradlew")
        val useWrapper = wrapper.isFile
        if (useWrapper) wrapper.setExecutable(true)

        val cmd = if (useWrapper) {
            listOf(wrapper.absolutePath, "assembleDebug", "--no-daemon", "--stacktrace")
        } else {
            listOf(gradle.absolutePath, "assembleDebug", "--no-daemon", "--stacktrace")
        }

        onLog("> ${cmd.joinToString(" ")}")
        val pb = ProcessBuilder(cmd)
            .directory(project)
            .redirectErrorStream(true)
        pb.environment()["JAVA_HOME"] = jdk.absolutePath
        pb.environment()["ANDROID_HOME"] = sdk.absolutePath
        pb.environment()["ANDROID_SDK_ROOT"] = sdk.absolutePath
        pb.environment()["PATH"] =
            "${File(jdk, "bin").absolutePath}:${File(gradleDir(ctx), "bin").absolutePath}:" +
                "${pb.environment()["PATH"] ?: ""}"

        val proc = pb.start()
        proc.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { onLog(it) }
        }
        val code = proc.waitFor()
        if (code != 0) {
            throw IOException(
                "Gradle gagal (exit $code). Cek log di overlay. " +
                    "Pastikan proyek bisa di-build di PC dengan konfigurasi yang sama.",
            )
        }

        // Cari APK
        val candidates = project.walkTopDown()
            .maxDepth(12)
            .filter { it.isFile && it.name.endsWith(".apk") && it.path.contains("outputs") }
            .sortedByDescending { it.lastModified() }
            .toList()
        val apk = candidates.firstOrNull { it.name.contains("debug", ignoreCase = true) }
            ?: candidates.firstOrNull()
            ?: throw IOException("BUILD sukses tapi file .apk tidak ditemukan di outputs/")
        onLog("Ditemukan APK: ${apk.absolutePath} (${apk.length()} bytes)")
        return apk
    }

    // ── download / unzip ────────────────────────────────────────────

    private fun download(url: String, dest: File) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.absolutePath + ".part")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 300_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "FR3VELORA-Build/1")
        }
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode} $url")
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                    }
                }
            }
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun unzipTo(zip: File, dest: File) {
        dest.mkdirs()
        ZipInputStream(zip.inputStream().buffered()).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                val out = File(dest, e.name)
                if (e.isDirectory) out.mkdirs()
                else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zis.copyTo(it) }
                    if (e.name.contains("/bin/") || e.name.endsWith(".sh") || e.name.endsWith("gradle")) {
                        out.setExecutable(true)
                    }
                }
                zis.closeEntry()
            }
        }
    }
}
