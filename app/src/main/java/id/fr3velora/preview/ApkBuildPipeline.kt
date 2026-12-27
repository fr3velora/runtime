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
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile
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
    /** True jika build terhenti karena aplikasi restart/killed dan bisa dipulihkan. */
    val interrupted: Boolean = false,
)

/**
 * Menyimpan status build APK agar tetap bisa dipulihkan setelah aplikasi restart.
 */
object BuildStateStore {
    private const val PREFS = "apk_build_state"
    private const val KEY_STATUS = "status"
    private const val KEY_TITLE = "title"
    private const val KEY_STEP = "step"
    private const val KEY_FRACTION = "fraction"
    private const val KEY_LOG = "log"
    private const val KEY_RESULT = "result_path"
    private const val KEY_APK = "apk_path"
    private const val KEY_ERROR = "error"
    private const val KEY_TREE_URI = "tree_uri"
    private const val KEY_DISMISSED = "dismissed"
    private const val KEY_UPDATED_AT = "updated_at"

    private const val STATUS_IDLE = "IDLE"
    private const val STATUS_RUNNING = "RUNNING"
    private const val STATUS_SUCCEEDED = "SUCCEEDED"
    private const val STATUS_FAILED = "FAILED"
    private const val STATUS_INTERRUPTED = "INTERRUPTED"

    fun save(ctx: Context, state: BuildLockState, treeUri: Uri?) {
        val status = when {
            state.success == true -> STATUS_SUCCEEDED
            state.error != null -> STATUS_FAILED
            state.interrupted -> STATUS_INTERRUPTED
            state.active -> STATUS_RUNNING
            else -> STATUS_IDLE
        }
        val prefs = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putString(KEY_STATUS, status)
            .putString(KEY_TITLE, state.title)
            .putString(KEY_STEP, state.step)
            .putFloat(KEY_FRACTION, state.fraction ?: -1f)
            .putString(KEY_LOG, state.log.takeLast(80).joinToString("\n"))
            .putString(KEY_RESULT, state.resultPath)
            .putString(KEY_APK, state.apkPath)
            .putString(KEY_ERROR, state.error)
            .putBoolean(KEY_DISMISSED, false)
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
        if (treeUri != null) {
            editor.putString(KEY_TREE_URI, treeUri.toString())
        }
        if (status != STATUS_RUNNING) editor.commit() else editor.apply()
    }

    fun markInterrupted(ctx: Context, reason: String) {
        val prefs = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_STATUS, STATUS_IDLE) != STATUS_RUNNING) return
        prefs.edit()
            .putString(KEY_STATUS, STATUS_INTERRUPTED)
            .putString(KEY_STEP, reason)
            .putBoolean(KEY_DISMISSED, false)
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            .commit()
    }

    fun dismiss(ctx: Context) {
        val prefs = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_STATUS, STATUS_IDLE)
            .putBoolean(KEY_DISMISSED, true)
            .commit()
    }

    fun savedTreeUri(ctx: Context): Uri? {
        val raw = ctx.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TREE_URI, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun restore(ctx: Context, workActive: Boolean): BuildLockState {
        val app = ctx.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DISMISSED, false)) return BuildLockState()
        val status = prefs.getString(KEY_STATUS, STATUS_IDLE) ?: STATUS_IDLE
        if (status == STATUS_IDLE) return BuildLockState()

        val title = prefs.getString(KEY_TITLE, "Build APK") ?: "Build APK"
        val step = prefs.getString(KEY_STEP, "") ?: ""
        val fracRaw = prefs.getFloat(KEY_FRACTION, -1f)
        val fraction = if (fracRaw >= 0f) fracRaw else null
        val log = prefs.getString(KEY_LOG, "")
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        val resultPath = prefs.getString(KEY_RESULT, null)
        val apkPath = prefs.getString(KEY_APK, null)
        val error = prefs.getString(KEY_ERROR, null)

        return when (status) {
            STATUS_SUCCEEDED -> {
                if (apkPath != null && File(apkPath).isFile) {
                    BuildLockState(
                        active = true,
                        title = title,
                        step = step.ifBlank { "Build APK selesai — siap diinstal" },
                        fraction = 1f,
                        log = log,
                        success = true,
                        resultPath = resultPath,
                        apkPath = apkPath,
                    )
                } else {
                    dismiss(app)
                    BuildLockState()
                }
            }
            STATUS_FAILED -> BuildLockState(
                active = true,
                title = title,
                step = step.ifBlank { "Build gagal" },
                fraction = null,
                log = log,
                success = false,
                error = error ?: "Build gagal",
            )
            STATUS_RUNNING -> {
                if (workActive) {
                    BuildLockState(
                        active = true,
                        title = title,
                        step = step.ifBlank { "Melanjutkan build di latar belakang…" },
                        fraction = fraction,
                        log = log,
                    )
                } else {
                    val msg = if (step.isNotBlank()) {
                        "Build terhenti saat aplikasi restart (langkah terakhir: $step)"
                    } else {
                        "Build terhenti saat aplikasi restart"
                    }
                    BuildLockState(
                        active = true,
                        title = title,
                        step = msg,
                        fraction = fraction,
                        log = log,
                        interrupted = true,
                    )
                }
            }
            STATUS_INTERRUPTED -> BuildLockState(
                active = true,
                title = title,
                step = step.ifBlank { "Build terhenti saat aplikasi restart" },
                fraction = fraction,
                log = log,
                interrupted = true,
            )
            else -> BuildLockState()
        }
    }
}

/**
 * Pipeline Build = APK instalabel (bukan hanya dex).
 *
 * Langkah:
 * 1. Inspeksi folder proyek (versi JDK/Kotlin/Compose/dll.)
 * 2. Sesuaikan properti host
 * 3. Bootstrap JDK + Gradle + Android SDK (commandlinetools) di rootfs — sekali unduh
 * 4. `gradle assembleDebug` di dalam proot, aapt2 diganti versi ARM64 statis
 * 5. Salin .apk ke filesDir/builds/ + siap di-install via FileProvider
 *
 * Preview tetap memakai pipeline dex terpisah.
 */
object ApkBuildPipeline {

    private const val GRADLE_VERSION = "8.11.1"
    private const val CMDLINE_TOOLS_VERSION = "11076708" // Android commandlinetools linux
    private const val BUILD_TOOLS = "35.0.0"
    private const val PLATFORM = "android-35"

    // aapt2 bawaan Google hanya x86_64, tidak jalan di HP ARM64.
    private const val AAPT2_URL =
        "https://github.com/lzhiyong/android-sdk-tools/releases/download/35.0.2/android-sdk-tools-static-aarch64.zip"
    private const val AAPT2_SHA256 = "db1cea2c4454d5f9c5a802646b2d1cf560b4ee7badbe23e51ab8e1881bb50fc2"

    // Path dari sudut pandang di dalam proot.
    private const val GUEST_SDK = "/opt/android-sdk"
    private const val GUEST_JDK = "/opt/devtools/jdk-17"
    private const val GUEST_GRADLE = "/opt/gradle-$GRADLE_VERSION"
    private const val GUEST_AAPT2 = "/opt/aapt2/aapt2"
    private const val GUEST_PROJECT = "/project"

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
            val state = BuildLockState(
                active = success == null && error == null,
                title = "Build APK",
                step = step,
                fraction = fraction,
                log = log.toList(),
                success = success,
                resultPath = result,
                apkPath = apk,
                error = error,
            )
            BuildStateStore.save(ctx, state, treeUri)
            onState(state)
        }
        fun line(s: String) {
            log += s
            while (log.size > 150) log.removeAt(0)
        }

        try {
            emit("Menyiapkan…", 0.02f)
            line("== FR3VELORA Build APK (via GitHub Actions) ==")
            line("Build jalan di runner GitHub, bukan proot di HP.")

            val settings = CiSettingsRepo.current(ctx)
            if (!settings.configured) {
                error(
                    "Setelan GitHub belum diisi (owner/repo/token). Buka Pengaturan > " +
                        "\"Build & Preview via GitHub\" dulu.",
                )
            }
            val cfg = CiSettingsRepo.toConfig(settings)

            // 1) Salin proyek
            if (treeUri != null) {
                emit("Menyalin folder proyek…", 0.08f)
                // Build APK butuh aset besar (video, font, .so), jadi batasnya dinaikkan.
                PluginCompiler.copyProjectFromTree(ctx, treeUri, maxFileBytes = 100L * 1024 * 1024) {
                    line(it)
                    emit(it, 0.1f)
                }
            }
            val project = PluginCompiler.projectDir(ctx)
            if (!project.isDirectory || project.list().isNullOrEmpty()) {
                error("Proyek kosong. Pilih folder proyek (yang berisi Gradle / app/) dulu.")
            }

            // 2) Inspeksi
            emit("Memeriksa versi & struktur…", 0.15f)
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

            // 3) Push proyek ke GitHub
            emit("Push proyek ke GitHub…", 0.25f)
            GitHubCi.pushProject(cfg, project) { msg ->
                line(msg)
                emit(msg.take(80), 0.3f)
            }

            // 4) Trigger & tunggu workflow build APK
            emit("Memicu workflow ${settings.buildWorkflowFile}…", 0.35f)
            val triggeredAt = System.currentTimeMillis()
            GitHubCi.triggerWorkflow(cfg, settings.buildWorkflowFile)

            emit("Menunggu GitHub Actions mendaftarkan run…", 0.4f)
            val run = GitHubCi.awaitLatestRun(cfg, settings.buildWorkflowFile, triggeredAt)
            line("Run terdaftar: id=${run.id}")

            emit("Build berjalan di GitHub Actions…", 0.42f)
            var lastLoggedStep = ""
            val finished = GitHubCi.pollUntilComplete(cfg, run.id) { progress ->
                val stepLabel = when {
                    progress.status == "queued" -> "Menunggu runner GitHub…"
                    !progress.currentStepName.isNullOrBlank() && progress.totalSteps > 0 ->
                        "${progress.currentStepName} (${progress.completedSteps}/${progress.totalSteps})"
                    !progress.currentStepName.isNullOrBlank() -> progress.currentStepName
                    else -> "Status run: ${progress.status}"
                }
                if (stepLabel != lastLoggedStep) {
                    lastLoggedStep = stepLabel
                    line("[GitHub] $stepLabel")
                }
                val frac = if (progress.totalSteps > 0) {
                    0.42f + 0.40f * (progress.completedSteps.toFloat() / progress.totalSteps.toFloat())
                } else {
                    0.55f
                }
                emit(stepLabel, frac)
            }

            if (finished.conclusion != "success") {
                emit("Mengambil log error dari GitHub…", 0.84f)
                val report = GitHubCi.fetchFailureReport(cfg, run.id, finished.jobs)
                line("== Log Error GitHub Actions (run #${run.id}) ==")
                report.logLines.forEach { line(it) }
                val failStep = report.failedStep?.let { "Gagal di step: $it" }
                    ?: "Workflow gagal (${finished.conclusion ?: "unknown"})"
                emit(
                    step = failStep,
                    success = false,
                    error = report.summary,
                )
                error(report.summary)
            }

            // 5) Unduh APK hasil build
            emit("Mengunduh APK…", 0.86f)
            val artifacts = GitHubCi.listArtifacts(cfg, run.id)
            val artifact = artifacts.firstOrNull { it.name.contains("apk", ignoreCase = true) }
                ?: artifacts.firstOrNull()
                ?: error("Tidak ada artifact di run #${run.id}.")

            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val tmpZip = File(ctx.cacheDir, "ci-build-${run.id}.zip")
            GitHubCi.downloadArtifactZip(cfg, artifact, tmpZip)

            val outDir = File(buildsDir(ctx), "apk-$stamp").apply { mkdirs() }
            val outApk = File(outDir, "fr3velora-release.apk")
            GitHubCi.extractFromZip(tmpZip, matches = { name -> name.endsWith(".apk") }, destFile = outApk)
            tmpZip.delete()

            require(outApk.isFile && outApk.length() > 1024) { "APK hasil CI tidak valid." }

            // 6) Simpan ke builds/
            File(outDir, "build-report.txt").writeText(
                buildString {
                    appendLine("FR3VELORA APK Build (via GitHub Actions)")
                    appendLine("time=$stamp")
                    appendLine("run_id=${run.id}")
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
            ),
            onProgress,
        )
        require(platform.isDirectory) { "Platform $PLATFORM gagal terpasang" }
        require(bt.isDirectory) { "build-tools $BUILD_TOOLS gagal terpasang" }
        onProgress("Android SDK siap")
    }

    private fun runSdkManager(ctx: Context, packages: List<String>, onProgress: (String) -> Unit) {
        require(File(sdkDir(ctx), "cmdline-tools/latest/bin/sdkmanager").isFile) { "sdkmanager tidak ada" }
        val base = listOf(
            "/bin/sh",
            "$GUEST_SDK/cmdline-tools/latest/bin/sdkmanager",
            "--sdk_root=$GUEST_SDK",
        )
        val yes = "y\n".repeat(50)
        val log: (String) -> Unit = { if (it.isNotBlank()) onProgress(it.take(100)) }

        runInProot(ctx, base + "--licenses", stdin = yes, onLine = log)
        val code = runInProot(ctx, base + packages, stdin = yes, onLine = log)
        if (code != 0) {
            throw IOException("sdkmanager exit $code — pastikan jaringan stabil & ruang storage cukup")
        }
    }

    // ── aapt2 ARM64 ─────────────────────────────────────────────────

    private fun ensureAapt2(ctx: Context, onProgress: (String) -> Unit) {
        val bin = File(Distro.rootfsDir(ctx), GUEST_AAPT2.removePrefix("/"))
        if (bin.isFile && bin.canExecute()) {
            onProgress("aapt2 ARM64 sudah terpasang")
            return
        }
        onProgress("Mengunduh aapt2 ARM64…")
        val zip = File(ctx.cacheDir, "aapt2-aarch64.zip")
        download(AAPT2_URL, zip)
        val md = MessageDigest.getInstance("SHA-256")
        zip.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (hex != AAPT2_SHA256) {
            zip.delete()
            throw IOException("SHA-256 aapt2 tidak cocok")
        }
        bin.parentFile?.mkdirs()
        ZipFile(zip).use { z ->
            val entry = z.getEntry("build-tools/aapt2") ?: throw IOException("aapt2 tidak ada dalam zip")
            z.getInputStream(entry).use { input -> bin.outputStream().use { input.copyTo(it) } }
        }
        bin.setExecutable(true)
        zip.delete()
        onProgress("aapt2 ARM64 siap")
    }

    // ── proot ───────────────────────────────────────────────────────

    /** Semua tool Linux (java, sdkmanager, gradle) hanya bisa jalan lewat proot. */
    private fun runInProot(
        ctx: Context,
        command: List<String>,
        workDir: String = "/root",
        binds: List<String> = emptyList(),
        stdin: String? = null,
        onLine: (String) -> Unit,
    ): Int {
        val root = Distro.rootfsDir(ctx)
        val proot = Distro.prootFile(ctx) ?: throw IOException("proot tidak ditemukan")
        val tmp = File(ctx.cacheDir, "proot-build").apply { mkdirs() }
        val libDir = ctx.applicationInfo.nativeLibraryDir
        Distro.writeResolv(ctx, root)

        val args = buildList {
            add(proot.absolutePath)
            add("--kill-on-exit")
            add("--link2symlink")
            add("-0")
            add("-r"); add(root.absolutePath)
            add("-w"); add(workDir)
            for (m in listOf("/dev", "/proc", "/sys") + binds) { add("-b"); add(m) }
            add("/usr/bin/env"); add("-i")
            add("HOME=/root")
            add("PATH=$GUEST_JDK/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin")
            add("LANG=C.UTF-8")
            add("TMPDIR=/tmp")
            add("JAVA_HOME=$GUEST_JDK")
            add("ANDROID_HOME=$GUEST_SDK")
            add("ANDROID_SDK_ROOT=$GUEST_SDK")
            add("GRADLE_USER_HOME=/root/.gradle")
            addAll(command)
        }

        val pb = ProcessBuilder(args).directory(ctx.filesDir).redirectErrorStream(true)
        pb.environment().clear()
        pb.environment().putAll(
            mapOf(
                "HOME" to ctx.filesDir.absolutePath,
                "PATH" to "/system/bin",
                "TMPDIR" to tmp.absolutePath,
                "PROOT_TMP_DIR" to tmp.absolutePath,
                "PROOT_LOADER" to File(libDir, "libproot_loader.so").absolutePath,
                "PROOT_LOADER_32" to File(libDir, "libproot_loader32.so").absolutePath,
                "LD_LIBRARY_PATH" to libDir,
            ),
        )
        val proc = pb.start()
        // Proses bisa selesai sebelum stdin habis dibaca; itu bukan kegagalan.
        runCatching { proc.outputStream.use { out -> stdin?.let { out.write(it.toByteArray()) } } }
        proc.inputStream.bufferedReader().useLines { lines -> lines.forEach(onLine) }
        return proc.waitFor()
    }

    // ── Gradle assemble ─────────────────────────────────────────────

    private fun runGradleAssemble(
        ctx: Context,
        project: File,
        onLog: (String) -> Unit,
    ): File {
        require(File(DevPackBootstrap.devtools(ctx), "jdk-17/bin/java").isFile) { "JDK tidak siap" }
        require(File(gradleDir(ctx), "bin/gradle").isFile) { "Gradle tidak siap" }

        // local.properties
        File(project, "local.properties").writeText("sdk.dir=$GUEST_SDK\n")

        // Wrapper dipakai hanya bila lengkap, agar versi Gradle proyek dihormati.
        val useWrapper = File(project, "gradlew").isFile &&
            File(project, "gradle/wrapper/gradle-wrapper.jar").isFile
        val launcher = if (useWrapper) {
            listOf("/bin/sh", "$GUEST_PROJECT/gradlew")
        } else {
            listOf("$GUEST_GRADLE/bin/gradle")
        }
        val cmd = launcher + listOf(
            "assembleDebug",
            "--no-daemon",
            "--stacktrace",
            "-Pandroid.aapt2FromMavenOverride=$GUEST_AAPT2",
            "-Pkotlin.compiler.execution.strategy=in-process",
            // Heap bawaan proyek (sering 3 GB) terlalu besar untuk HP.
            "-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8",
        )

        onLog("> ${cmd.joinToString(" ")}")
        val code = runInProot(
            ctx,
            cmd,
            workDir = GUEST_PROJECT,
            binds = listOf("${project.absolutePath}:$GUEST_PROJECT"),
            onLine = onLog,
        )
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
        ResumableDownloader.download(
            url = url,
            destination = dest,
            userAgent = "FR3VELORA-Build/1",
            readTimeoutMs = 60_000,
        )
    }

    private fun unzipTo(zip: File, dest: File) {
        dest.mkdirs()
        ZipInputStream(zip.inputStream().buffered()).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                val out = File(dest, e.name)
                val rootPath = dest.canonicalFile.toPath()
                val outPath = out.canonicalFile.toPath()
                if (!outPath.startsWith(rootPath)) {
                    throw IOException("Entri ZIP keluar dari direktori tujuan: ${e.name}")
                }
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
