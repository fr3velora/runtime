package id.fr3velora

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Download manager shared by runtime, DevPack and SDK bootstrap.
 * Keeps the .part file after transient failures and resumes only when the
 * server confirms the requested byte range with HTTP 206.
 */
object ResumableDownloader {
    fun download(
        url: String,
        destination: File,
        userAgent: String = "FR3VELORA/1",
        connectTimeoutMs: Int = 30_000,
        readTimeoutMs: Int = 45_000,
        expectedSha256: String? = null,
        onProgress: ((downloaded: Long, total: Long) -> Unit)? = null,
    ) {
        require(url.startsWith("https://") || url.startsWith("http://")) {
            "URL download tidak valid"
        }
        destination.parentFile?.mkdirs()
        val partial = File(destination.absolutePath + ".part")
        val sourceMarker = File(destination.absolutePath + ".part.source")
        var lastError: IOException? = null

        // A partial from another mirror/version must never be appended to this URL.
        if (partial.exists() && (!sourceMarker.isFile || sourceMarker.readText() != url)) {
            partial.delete()
        }
        if (!sourceMarker.isFile || sourceMarker.readText() != url) {
            sourceMarker.writeText(url)
        }

        for (attempt in 0 until MAX_ATTEMPTS) {
            var connection: HttpURLConnection? = null
            try {
                val offset = if (partial.isFile) partial.length() else 0L
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", userAgent)
                    if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
                }

                val code = connection.responseCode
                if (code == 416 && offset > 0L) {
                    // Stale/incompatible partial: restart cleanly on the next attempt.
                    partial.delete()
                    throw IOException("Server menolak Range; mengulang file parsial dengan aman")
                }
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    throw IOException("HTTP $code dari ${URL(url).host}")
                }

                val resumed = offset > 0L && code == HttpURLConnection.HTTP_PARTIAL
                val contentRange = connection.getHeaderField("Content-Range")
                if (resumed) {
                    val start = Regex("""bytes\s+(\d+)-""").find(contentRange.orEmpty())
                        ?.groupValues?.getOrNull(1)?.toLongOrNull()
                    if (start != offset) {
                        partial.delete()
                        throw IOException("Server mengirim rentang byte yang tidak sesuai; file parsial direset")
                    }
                }
                // HTTP 200 means the server ignored Range: overwrite rather than append.
                val startBytes = if (resumed) offset else 0L
                val responseLength = connection.contentLengthLong
                val total = if (resumed) {
                    Regex("""/([0-9]+)$""").find(contentRange.orEmpty())
                        ?.groupValues?.getOrNull(1)?.toLongOrNull()
                        ?: if (responseLength >= 0) startBytes + responseLength else -1L
                } else responseLength

                var written = startBytes
                var sinceSync = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(partial, resumed).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            written += count
                            sinceSync += count
                            if (sinceSync >= SYNC_INTERVAL) {
                                output.flush()
                                output.fd.sync()
                                sinceSync = 0L
                            }
                            DownloadProgress.report(destination.name, written, total)
                            onProgress?.invoke(written, total)
                        }
                        output.flush()
                        output.fd.sync()
                    }
                }

                if (total > 0L && written != total) {
                    throw IOException("Download belum lengkap: $written dari $total byte; akan dilanjutkan")
                }
                if (written <= 0L) throw IOException("Server mengirim file kosong")

                if (!expectedSha256.isNullOrBlank()) {
                    val actual = sha256(partial)
                    if (!actual.equals(expectedSha256, ignoreCase = true)) {
                        partial.delete()
                        throw IOException("SHA-256 tidak cocok untuk ${destination.name}; file parsial dibuang")
                    }
                }

                if (destination.exists() && !destination.delete()) {
                    throw IOException("Tidak dapat mengganti file lama: ${destination.name}")
                }
                if (!partial.renameTo(destination)) {
                    partial.copyTo(destination, overwrite = true)
                    if (!partial.delete()) partial.deleteOnExit()
                }
                sourceMarker.delete()
                DownloadProgress.finish(destination.name)
                return
            } catch (e: Exception) {
                val io = if (e is IOException) e else IOException(e.message ?: "Download gagal", e)
                lastError = io
                DownloadProgress.retrying(destination.name, if (partial.isFile) partial.length() else 0L)
                if (attempt == MAX_ATTEMPTS - 1) break
                try {
                    Thread.sleep(RETRY_DELAY_MS * (attempt + 1))
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Download dihentikan; progres parsial tetap disimpan", interrupted)
                }
            } finally {
                connection?.disconnect()
            }
        }
        DownloadProgress.finish(destination.name)
        val saved = if (partial.isFile) partial.length() else 0L
        throw IOException(
            "${lastError?.message ?: "Download gagal"}. " +
                if (saved > 0L) "Progres $saved byte disimpan; jalankan lagi untuk melanjutkan." else "Silakan coba lagi.",
            lastError,
        )
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private const val MAX_ATTEMPTS = 5
    private const val RETRY_DELAY_MS = 1_000L
    private const val SYNC_INTERVAL = 4L * 1024L * 1024L
}
