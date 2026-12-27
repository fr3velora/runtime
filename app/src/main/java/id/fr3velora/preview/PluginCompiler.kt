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
     * Preview via GitHub Actions: push proyek ke repo, trigger workflow "preview.yml"
     * (compile modul :plugin → plugin.dex), tunggu selesai, lalu unduh hasilnya ke
     * filesDir/plugin/current.dex. Tidak ada lagi proot/Termux yang jalan di HP.
     */
    suspend fun compile(
        ctx: Context,
        onProgress: (String) -> Unit = {},
        onLog: (String) -> Unit = {},
        onState: (BuildLockState) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val log = mutableListOf<String>()
        fun addLog(s: String) {
            log += s
            while (log.size > 150) log.removeAt(0)
            onLog(s)
        }
        fun emit(
            step: String,
            fraction: Float? = null,
            success: Boolean? = null,
            error: String? = null,
        ) {
            onProgress(step)
            onState(
                BuildLockState(
                    active = success == null && error == null,
                    title = "Preview Plugin",
                    step = step,
                    fraction = fraction,
                    log = log.toList(),
                    success = success,
                    error = error,
                ),
            )
        }

        val project = projectDir(ctx)
        require(project.isDirectory && project.list()?.isNotEmpty() == true) {
            "Proyek belum disalin. Pilih folder proyek dulu."
        }

        val settings = CiSettingsRepo.current(ctx)
        require(settings.configured) {
            "Setelan GitHub belum diisi (owner/repo/token). Buka Pengaturan > " +
                "\"Build & Preview via GitHub\" dulu."
        }
        val cfg = CiSettingsRepo.toConfig(settings)

        addLog("== FR3VELORA Preview (via GitHub Actions) ==")
        addLog("Push proyek → repo ${cfg.owner}/${cfg.repo}@${cfg.branch}")
        emit("Push proyek ke GitHub…", 0.15f)
        GitHubCi.pushProject(cfg, project) { line ->
            addLog(line)
            emit(line.take(80), 0.25f)
        }

        emit("Memicu workflow ${settings.previewWorkflowFile}…", 0.32f)
        val triggeredAt = System.currentTimeMillis()
        GitHubCi.triggerWorkflow(cfg, settings.previewWorkflowFile)

        emit("Menunggu GitHub Actions mendaftarkan run…", 0.38f)
        val run = GitHubCi.awaitLatestRun(cfg, settings.previewWorkflowFile, triggeredAt)
        addLog("Run terdaftar: id=${run.id}")

        emit("Compile berjalan di GitHub Actions…", 0.42f)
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
                addLog("[GitHub] $stepLabel")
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
            addLog("== Log Error GitHub Actions (run #${run.id}) ==")
            report.logLines.forEach { addLog(it) }
            val failStep = report.failedStep?.let { "Gagal di step: $it" }
                ?: "Workflow preview gagal (${finished.conclusion ?: "unknown"})"
            emit(failStep, fraction = null, success = false, error = report.summary)
            error(report.summary)
        }

        emit("Mengunduh hasil (plugin.dex)…", 0.88f)
        val artifacts = GitHubCi.listArtifacts(cfg, run.id)
        val artifact = artifacts.firstOrNull { it.name.contains("plugin", ignoreCase = true) }
            ?: artifacts.firstOrNull()
            ?: error("Tidak ada artifact di run #${run.id}.")

        val tmpZip = File(ctx.cacheDir, "ci-preview-${run.id}.zip")
        GitHubCi.downloadArtifactZip(cfg, artifact, tmpZip)

        val dex = currentDex(ctx)
        GitHubCi.extractFromZip(
            tmpZip,
            matches = { name -> name.endsWith("plugin.dex") || name.endsWith("classes.dex") },
            destFile = dex,
        )
        tmpZip.delete()

        require(dex.isFile && dex.length() > 32) { "plugin.dex hasil CI tidak valid." }
        addLog("Preview OK — ${dex.length()} bytes (via GitHub Actions)")
        emit("Preview siap", 1f, success = true)
        dex
    }

    /** Hapus current.dex (setelah edit sumber). */
    fun invalidateDex(ctx: Context) {
        currentDex(ctx).delete()
    }
}
