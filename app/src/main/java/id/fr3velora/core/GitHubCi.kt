package id.fr3velora

import android.util.Base64
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * Klien GitHub minimal untuk pipeline Build & Preview via GitHub Actions.
 *
 * Sengaja tidak pakai library HTTP baru (Retrofit/OkHttp dll) — murni
 * HttpURLConnection + org.json bawaan Android, supaya tidak menambah
 * dependensi baru ke app/build.gradle.kts.
 *
 * Alur yang didukung:
 *  1. pushProject()      — commit isi folder proyek ke repo lewat Contents API
 *  2. triggerWorkflow()  — panggil workflow_dispatch
 *  3. awaitLatestRun()   — cari run yang baru saja dibuat
 *  4. pollUntilComplete()— tunggu run selesai
 *  5. listArtifacts() + downloadArtifactZip() + extractFromZip() — ambil hasilnya
 */
object GitHubCi {

    class CiException(message: String) : IOException(message)

    data class Config(
        val owner: String,
        val repo: String,
        val branch: String,
        val token: String,
    )

    data class RunInfo(val id: Long, val status: String, val conclusion: String?)
    data class StepInfo(
        val number: Int,
        val name: String,
        val status: String,
        val conclusion: String?,
    )
    data class JobInfo(
        val id: Long,
        val name: String,
        val status: String,
        val conclusion: String?,
        val steps: List<StepInfo>,
    )
    data class RunProgress(
        val runId: Long,
        val status: String,
        val conclusion: String?,
        val jobs: List<JobInfo>,
        val currentStepName: String?,
        val completedSteps: Int,
        val totalSteps: Int,
    )
    data class FailureReport(
        val summary: String,
        val failedStep: String?,
        val logLines: List<String>,
    )
    data class ArtifactInfo(val id: Long, val name: String, val archiveDownloadUrl: String)

    private const val API = "https://api.github.com"

    private fun conn(url: String, token: String, method: String = "GET"): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("Authorization", "Bearer $token")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        c.setRequestProperty("User-Agent", "FR3VELORA-CI/1")
        return c
    }

    private fun readBody(c: HttpURLConnection): String {
        val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
        return stream?.bufferedReader()?.use { it.readText() } ?: ""
    }

    /** sha1 blob ala git ("blob <len>\0<content>"), dipakai untuk skip commit kalau isi tidak berubah. */
    private fun gitBlobSha1(bytes: ByteArray): String {
        val header = "blob ${bytes.size}\u0000".toByteArray(Charsets.UTF_8)
        val md = MessageDigest.getInstance("SHA-1")
        md.update(header)
        md.update(bytes)
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Ambil sha file yang sudah ada di repo (null kalau file belum ada). */
    private fun existingSha(cfg: Config, path: String): String? {
        val url = "$API/repos/${cfg.owner}/${cfg.repo}/contents/$path?ref=${cfg.branch}"
        val c = conn(url, cfg.token)
        return try {
            if (c.responseCode == 200) {
                JSONObject(readBody(c)).optString("sha").takeIf { it.isNotBlank() }
            } else {
                null
            }
        } finally {
            c.disconnect()
        }
    }

    /** Commit satu file (buat baru atau update) lewat Contents API. */
    fun pushFile(cfg: Config, path: String, bytes: ByteArray, message: String) {
        val sha = existingSha(cfg, path)
        if (sha != null && sha == gitBlobSha1(bytes)) return // isi sama persis, tidak perlu commit

        val url = "$API/repos/${cfg.owner}/${cfg.repo}/contents/$path"
        val body = JSONObject().apply {
            put("message", message)
            put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
            put("branch", cfg.branch)
            if (sha != null) put("sha", sha)
        }
        val c = conn(url, cfg.token, "PUT")
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        if (code !in 200..299) {
            val err = readBody(c)
            c.disconnect()
            throw CiException("Push $path gagal (HTTP $code): ${err.take(300)}")
        }
        c.disconnect()
    }

    /**
     * Push seluruh folder proyek (rekursif) ke repo lewat Contents API.
     * Folder berat (build/.gradle/.idea/node_modules/.git) dilewati.
     * File yang isinya identik dengan yang sudah ada di repo otomatis dilewati (hemat kuota API).
     */
    fun pushProject(cfg: Config, projectDir: File, onProgress: (String) -> Unit = {}) {
        val skipDirs = setOf("build", ".gradle", ".idea", ".git", "node_modules")
        var pushed = 0
        var skipped = 0

        fun walk(dir: File, relBase: String) {
            val children = dir.listFiles()?.sortedBy { it.name } ?: return
            for (f in children) {
                if (f.isDirectory) {
                    if (f.name in skipDirs) continue
                    walk(f, if (relBase.isEmpty()) f.name else "$relBase/${f.name}")
                } else {
                    if (f.name.startsWith(".") && f.name != ".fvx-build.properties") continue
                    if (f.length() > 20L * 1024 * 1024) {
                        onProgress("Lewati (>20MB): ${f.name}")
                        skipped++
                        continue
                    }
                    val rel = if (relBase.isEmpty()) f.name else "$relBase/${f.name}"
                    onProgress("Push $rel …")
                    pushFile(cfg, rel, f.readBytes(), "fr3velora studio: update $rel")
                    pushed++
                }
            }
        }
        walk(projectDir, "")
        onProgress("Selesai: $pushed file dikirim, $skipped dilewati")
    }

    /** Trigger workflow_dispatch pada file workflow tertentu (mis. "preview.yml"). */
    fun triggerWorkflow(cfg: Config, workflowFile: String, inputs: Map<String, String> = emptyMap()) {
        val url = "$API/repos/${cfg.owner}/${cfg.repo}/actions/workflows/$workflowFile/dispatches"
        val body = JSONObject().apply {
            put("ref", cfg.branch)
            if (inputs.isNotEmpty()) {
                val inputsObj = JSONObject()
                inputs.forEach { (k, v) -> inputsObj.put(k, v) }
                put("inputs", inputsObj)
            }
        }
        val c = conn(url, cfg.token, "POST")
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        if (code != 204) {
            val err = readBody(c)
            c.disconnect()
            throw CiException("Trigger workflow '$workflowFile' gagal (HTTP $code): ${err.take(300)}")
        }
        c.disconnect()
    }

    /**
     * Cari run workflow_dispatch yang dibuat setelah [afterEpochMs].
     * GitHub butuh beberapa detik untuk mendaftarkan run baru, jadi di-poll.
     */
    suspend fun awaitLatestRun(cfg: Config, workflowFile: String, afterEpochMs: Long): RunInfo {
        val url = "$API/repos/${cfg.owner}/${cfg.repo}/actions/workflows/$workflowFile/runs" +
            "?branch=${cfg.branch}&event=workflow_dispatch&per_page=5"
        repeat(30) {
            val c = conn(url, cfg.token)
            val code = c.responseCode
            val body = readBody(c)
            c.disconnect()
            if (code in 200..299) {
                val runs = JSONObject(body).optJSONArray("workflow_runs") ?: JSONArray()
                for (i in 0 until runs.length()) {
                    val r = runs.getJSONObject(i)
                    val createdAt = parseIso8601(r.getString("created_at"))
                    if (createdAt >= afterEpochMs - 5_000) {
                        return RunInfo(
                            id = r.getLong("id"),
                            status = r.getString("status"),
                            conclusion = r.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
                        )
                    }
                }
            }
            delay(4_000)
        }
        throw CiException("Run workflow '$workflowFile' tidak terdeteksi (timeout menunggu GitHub mendaftarkan run).")
    }

    /** Ambil daftar job & step untuk sebuah workflow run. */
    fun listJobs(cfg: Config, runId: Long): List<JobInfo> {
        val url = "$API/repos/${cfg.owner}/${cfg.repo}/actions/runs/$runId/jobs?per_page=20"
        val c = conn(url, cfg.token)
        val code = c.responseCode
        val body = readBody(c)
        c.disconnect()
        if (code !in 200..299) return emptyList()
        val arr = JSONObject(body).optJSONArray("jobs") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val j = arr.getJSONObject(i)
            val stepsArr = j.optJSONArray("steps") ?: JSONArray()
            val steps = (0 until stepsArr.length()).map { sIdx ->
                val s = stepsArr.getJSONObject(sIdx)
                StepInfo(
                    number = s.optInt("number", sIdx + 1),
                    name = s.optString("name", "Step ${sIdx + 1}"),
                    status = s.optString("status", "queued"),
                    conclusion = s.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
                )
            }
            JobInfo(
                id = j.getLong("id"),
                name = j.optString("name", "Job"),
                status = j.optString("status", "queued"),
                conclusion = j.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
                steps = steps,
            )
        }
    }

    /**
     * Poll status run + jobs/steps sampai statusnya "completed", atau timeout.
     */
    suspend fun pollUntilComplete(
        cfg: Config,
        runId: Long,
        maxWaitMs: Long = 15 * 60_000,
        onProgress: (RunProgress) -> Unit = {},
    ): RunProgress {
        val url = "$API/repos/${cfg.owner}/${cfg.repo}/actions/runs/$runId"
        val started = System.currentTimeMillis()
        while (true) {
            val c = conn(url, cfg.token)
            val code = c.responseCode
            val body = readBody(c)
            c.disconnect()
            if (code !in 200..299) throw CiException("Cek status run #$runId gagal (HTTP $code)")
            val obj = JSONObject(body)
            val status = obj.getString("status")
            val conclusion = obj.optString("conclusion").takeIf { it.isNotBlank() && it != "null" }
            val jobs = runCatching { listJobs(cfg, runId) }.getOrDefault(emptyList())
            val allSteps = jobs.flatMap { it.steps }
            val totalSteps = allSteps.size
            val completedSteps = allSteps.count { it.status == "completed" }
            val activeStep = allSteps.firstOrNull { it.status == "in_progress" }?.name
                ?: if (status == "queued") "Menunggu runner GitHub…" else allSteps.lastOrNull { it.status == "completed" }?.name

            val progress = RunProgress(
                runId = runId,
                status = status,
                conclusion = conclusion,
                jobs = jobs,
                currentStepName = activeStep,
                completedSteps = completedSteps,
                totalSteps = totalSteps,
            )
            onProgress(progress)
            if (status == "completed") {
                return progress
            }
            if (System.currentTimeMillis() - started > maxWaitMs) {
                throw CiException("Timeout menunggu run #$runId selesai (>${maxWaitMs / 60_000} menit)")
            }
            delay(4_000)
        }
    }

    /**
     * Unduh log mentah job dari GitHub Actions.
     * Menangani redirect 302 secara manual tanpa mengirim header Authorization ke URL CDN bertanda tangan.
     */
    fun fetchJobLogs(cfg: Config, jobId: Long): String {
        val url = "$API/repos/${cfg.owner}/${cfg.repo}/actions/jobs/$jobId/logs"
        val c = conn(url, cfg.token).apply { instanceFollowRedirects = false }
        val code = c.responseCode
        val location = c.getHeaderField("Location")
        val directBody = if (code in 200..299) readBody(c) else ""
        c.disconnect()
        if (code in 200..299) return directBody
        if (code in 301..308 && !location.isNullOrBlank()) {
            val cdn = (URL(location).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "FR3VELORA-CI/1")
            }
            return try {
                if (cdn.responseCode in 200..299) readBody(cdn) else ""
            } finally {
                cdn.disconnect()
            }
        }
        return ""
    }

    /**
     * Ambil ringkasan error & potongan log dari job yang gagal pada run tertentu.
     */
    fun fetchFailureReport(
        cfg: Config,
        runId: Long,
        jobs: List<JobInfo> = emptyList(),
    ): FailureReport {
        val resolvedJobs = jobs.ifEmpty { runCatching { listJobs(cfg, runId) }.getOrDefault(emptyList()) }
        val failedJob = resolvedJobs.firstOrNull { it.conclusion == "failure" }
            ?: resolvedJobs.firstOrNull { it.steps.any { s -> s.conclusion == "failure" } }
            ?: resolvedJobs.firstOrNull()
        val failedStep = failedJob?.steps?.firstOrNull { it.conclusion == "failure" }?.name

        val rawLog = if (failedJob != null) {
            runCatching { fetchJobLogs(cfg, failedJob.id) }.getOrDefault("")
        } else {
            ""
        }

        val cleaned = cleanActionsLog(rawLog)
        if (cleaned.isEmpty()) {
            val fallbackMsg = buildString {
                append("Workflow gagal (run #$runId)")
                if (!failedStep.isNullOrBlank()) append(" di step '$failedStep'")
                append(".")
            }
            return FailureReport(summary = fallbackMsg, failedStep = failedStep, logLines = emptyList())
        }

        val errorKeywords = listOf(
            "FAILURE:",
            "What went wrong:",
            "Execution failed for task",
            "e: file://",
            "e: ",
            "error:",
            "ERROR:",
            "Exception",
            "FAILED",
        )
        val anchorIdx = cleaned.indexOfLast { line ->
            errorKeywords.any { kw -> line.contains(kw, ignoreCase = false) }
        }.let { idx ->
            if (idx >= 0) idx else cleaned.indexOfLast { line ->
                line.contains("error", ignoreCase = true) || line.contains("failed", ignoreCase = true)
            }
        }

        val excerpt = if (anchorIdx >= 0) {
            val from = (anchorIdx - 18).coerceAtLeast(0)
            val to = (anchorIdx + 24).coerceAtMost(cleaned.size)
            cleaned.subList(from, to)
        } else {
            cleaned.takeLast(60)
        }

        val summaryLines = cleaned.filter { line ->
            line.startsWith("FAILURE:") ||
                line.startsWith("* What went wrong:") ||
                line.startsWith("Execution failed for task") ||
                line.startsWith("e: ") ||
                line.startsWith("> Task ") && line.contains("FAILED") ||
                line.contains("error:", ignoreCase = true)
        }.takeLast(6)

        val summary = buildString {
            if (!failedStep.isNullOrBlank()) {
                appendLine("Gagal di step: $failedStep")
            }
            if (summaryLines.isNotEmpty()) {
                append(summaryLines.joinToString("\n"))
            } else {
                append(excerpt.takeLast(6).joinToString("\n"))
            }
        }.trim()

        return FailureReport(
            summary = summary.ifBlank { "Workflow gagal (run #$runId)" },
            failedStep = failedStep,
            logLines = excerpt.takeLast(80),
        )
    }

    private val ANSI_REGEX = Regex("\u001B\\[[;?\\d]*[ -/]*[@-~]")
    private val TIMESTAMP_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d+Z\\s?")

    private fun cleanActionsLog(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.replace(ANSI_REGEX, "").replace(TIMESTAMP_REGEX, "").trimEnd() }
            .filter { it.isNotBlank() && !it.startsWith("##[group]") && !it.startsWith("##[endgroup]") }
            .map { line ->
                when {
                    line.startsWith("##[error]") -> "ERROR: " + line.removePrefix("##[error]").trim()
                    line.startsWith("##[warning]") -> "WARN: " + line.removePrefix("##[warning]").trim()
                    line.startsWith("##[command]") -> "$ " + line.removePrefix("##[command]").trim()
                    else -> line
                }
            }
            .toList()
            .takeLast(500)
    }

    fun listArtifacts(cfg: Config, runId: Long): List<ArtifactInfo> {
        val url = "$API/repos/${cfg.owner}/${cfg.repo}/actions/runs/$runId/artifacts"
        val c = conn(url, cfg.token)
        val code = c.responseCode
        val body = readBody(c)
        c.disconnect()
        if (code !in 200..299) throw CiException("Ambil daftar artifact run #$runId gagal (HTTP $code)")
        val arr = JSONObject(body).optJSONArray("artifacts") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val a = arr.getJSONObject(i)
            ArtifactInfo(
                id = a.getLong("id"),
                name = a.getString("name"),
                archiveDownloadUrl = a.getString("archive_download_url"),
            )
        }
    }

    /**
     * Download artifact (selalu dalam bentuk zip, format baku GitHub Actions).
     * Butuh header Authorization karena endpoint ini privat, bukan CDN publik.
     */
    fun downloadArtifactZip(cfg: Config, artifact: ArtifactInfo, destZip: File) {
        val c = conn(artifact.archiveDownloadUrl, cfg.token)
        val code = c.responseCode
        if (code !in 200..299) {
            val err = readBody(c)
            c.disconnect()
            throw CiException("Download artifact '${artifact.name}' gagal (HTTP $code): ${err.take(200)}")
        }
        destZip.parentFile?.mkdirs()
        c.inputStream.use { input -> destZip.outputStream().use { out -> input.copyTo(out) } }
        c.disconnect()
    }

    /** Ekstrak satu entry dari dalam zip artifact berdasarkan predikat nama file, tulis ke [destFile]. */
    fun extractFromZip(zipFile: File, matches: (String) -> Boolean, destFile: File) {
        ZipInputStream(zipFile.inputStream()).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                if (!entry.isDirectory && matches(entry.name)) {
                    destFile.parentFile?.mkdirs()
                    destFile.outputStream().use { out -> zin.copyTo(out) }
                    return
                }
            }
        }
        throw CiException("Tidak ada file yang cocok di dalam artifact '${zipFile.name}'.")
    }

    private fun parseIso8601(s: String): Long = try {
        java.time.Instant.parse(s).toEpochMilli()
    } catch (e: Exception) {
        0L
    }
}
