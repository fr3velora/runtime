package id.fr3velora

import android.content.Context
import android.system.Os
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object RuntimePayloads {

    var GITHUB_OWNER: String = "fr3velora"
    var GITHUB_REPO: String = "runtime"
    var RELEASE_TAG: String = "v1.0.0"

    fun releaseBase(): String =
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/download/$RELEASE_TAG"

    fun assetUrl(filename: String): String = "${releaseBase()}/$filename"

    var ROOTFS_NAME: String = "fr3velora-minirootfs-1.0.0-aarch64.rootfs"
    var CLOUDFLARED_NAME: String = "libcloudflared.so"
    var PROOT_NAME: String = ""

    var ROOTFS_SHA256: String =
        "048055788089289357db1314c171a9a91bf2bd1170a57708c57efde2099a9189"
    var CLOUDFLARED_SHA256: String =
        "abe54a006acf9faf2d19ee9d953cb0d0804e92f59c5382a162e57b84d086f56f"
    var PROOT_SHA256: String = ""

    var ROOTFS_URL: String = ""
        get() = field.ifBlank { assetUrl(ROOTFS_NAME) }
        set(value) { field = value }

    var CLOUDFLARED_URL: String = ""
        get() = field.ifBlank { if (CLOUDFLARED_NAME.isBlank()) "" else assetUrl(CLOUDFLARED_NAME) }
        set(value) { field = value }

    var PROOT_URL: String = ""
        get() = field.ifBlank { if (PROOT_NAME.isBlank()) "" else assetUrl(PROOT_NAME) }
        set(value) { field = value }

    private const val MODE_X755 = 493

    sealed interface SetupState {
        data object Checking : SetupState
        data object Ready : SetupState
        data class NeedInstall(val missing: List<String>) : SetupState
        data class Progress(val step: String, val fraction: Float?) : SetupState
        data class Failed(val message: String) : SetupState
    }

    private val _setup = MutableStateFlow<SetupState>(SetupState.Checking)
    val setup: StateFlow<SetupState> = _setup.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private fun dlDir(c: Context) = File(c.filesDir, "runtime-dl").apply { mkdirs() }
    private fun binDir(c: Context) = File(c.filesDir, "runtime-bin").apply { mkdirs() }

    fun cloudflaredFile(c: Context): File = File(binDir(c), "cloudflared")
    fun rootfsCache(c: Context): File = File(dlDir(c), ROOTFS_NAME)

    fun refresh(c: Context) {
        val missing = missingLabels(c)
        _setup.value = if (missing.isEmpty()) SetupState.Ready else SetupState.NeedInstall(missing)
    }

    fun missingLabels(c: Context): List<String> {
        val out = mutableListOf<String>()
        if (!Distro.isReady(c)) out += "Linux rootfs"
        if (!cloudflaredAvailable(c)) out += "cloudflared"
        return out
    }

    fun cloudflaredAvailable(c: Context): Boolean {
        val bundled = File(c.applicationInfo.nativeLibraryDir, "libcloudflared.so")
        if (bundled.isFile) return true
        val dl = cloudflaredFile(c)
        return dl.isFile && dl.canExecute()
    }

    fun resolveCloudflared(c: Context): File? {
        val dl = cloudflaredFile(c)
        if (dl.isFile) return dl
        val bundled = File(c.applicationInfo.nativeLibraryDir, "libcloudflared.so")
        return bundled.takeIf { it.isFile }
    }

    fun installAll(ctx: Context) {
        val c = ctx.applicationContext
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                _setup.value = SetupState.Progress("Menyiapkan…", 0.05f)
                lineLog("Sumber: ${releaseBase()}")

                if (!cloudflaredAvailable(c)) {
                    downloadCloudflared(c) { step, frac ->
                        _setup.value = SetupState.Progress(step, frac)
                    }
                }

                if (!Distro.isReady(c)) {
                    _setup.value = SetupState.Progress("Mengunduh & memasang Linux…", 0.4f)
                    Distro.installBlocking(c) { step, frac ->
                        _setup.value = SetupState.Progress(
                            step,
                            frac?.let { 0.4f + it * 0.6f } ?: 0.7f,
                        )
                    }
                }

                Distro.refresh(c)
                val still = missingLabels(c)
                if (still.isEmpty()) {
                    LogBus.log(Src.SYSTEM, "Semua data runtime siap (${releaseBase()})")
                    _setup.value = SetupState.Ready
                } else {
                    _setup.value = SetupState.NeedInstall(still)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val msg = e.message ?: e.javaClass.simpleName
                LogBus.log(Src.SYSTEM, "Setup runtime gagal: $msg", true)
                _setup.value = SetupState.Failed(msg)
            }
        }
    }

    private fun lineLog(s: String) {
        LogBus.log(Src.SYSTEM, s)
    }

    private fun downloadCloudflared(c: Context, onProgress: (String, Float?) -> Unit) {
        val url = CLOUDFLARED_URL
        if (url.isBlank()) {
            if (!cloudflaredAvailable(c)) {
                throw IOException(
                    "cloudflared belum ada. Upload '$CLOUDFLARED_NAME' ke GitHub release " +
                        "$GITHUB_OWNER/$GITHUB_REPO $RELEASE_TAG, atau isi CLOUDFLARED_URL.",
                )
            }
            return
        }
        val dest = cloudflaredFile(c)
        onProgress("Mengunduh $CLOUDFLARED_NAME…", 0.2f)
        downloadTo(url, dest, CLOUDFLARED_SHA256.ifBlank { null })
        Os.chmod(dest.absolutePath, MODE_X755)
        dest.setExecutable(true)
        onProgress("cloudflared terpasang", 0.35f)
    }

    fun ensureRootfsArchive(c: Context, onProgress: (String) -> Unit): File {
        val dest = rootfsCache(c)
        if (dest.isFile && ROOTFS_SHA256.isNotBlank()) {
            if (runCatching { verifySha256(dest, ROOTFS_SHA256) }.isSuccess) return dest
            dest.delete()
        }
        val fromAssets = runCatching {
            c.assets.open(ROOTFS_NAME).use { input ->
                onProgress("Menyalin rootfs dari assets (dev)…")
                FileOutputStream(dest).use { input.copyTo(it) }
            }
            dest
        }.getOrNull()
        if (fromAssets != null && fromAssets.isFile) {
            if (ROOTFS_SHA256.isBlank() || runCatching { verifySha256(fromAssets, ROOTFS_SHA256) }.isSuccess) {
                return fromAssets
            }
            fromAssets.delete()
        }
        val url = ROOTFS_URL
        if (url.isBlank()) {
            throw IOException(
                "Rootfs tidak ada. Upload '$ROOTFS_NAME' ke release " +
                    "$GITHUB_OWNER/$GITHUB_REPO tag $RELEASE_TAG.",
            )
        }
        onProgress("Mengunduh $ROOTFS_NAME dari GitHub…")
        downloadTo(url, dest, ROOTFS_SHA256.ifBlank { null })
        return dest
    }

    private fun downloadTo(
        url: String,
        dest: File,
        expectedSha256: String?,
        onProgress: ((downloaded: Long, total: Long) -> Unit)? = null,
    ) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.absolutePath + ".part")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 0
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "FR3VELORA-Runtime/1")
        }
        try {
            if (conn.responseCode !in 200..299) {
                throw IOException("HTTP ${conn.responseCode} — cek file ada di release: $url")
            }
            val total = conn.contentLengthLong
            val md = expectedSha256?.let { MessageDigest.getInstance("SHA-256") }
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        md?.update(buf, 0, n)
                        DownloadProgress.report(dest.name, downloaded, total)
                        if (total > 0) onProgress?.invoke(downloaded, total)
                    }
                }
            }
            if (expectedSha256 != null && md != null) {
                val actual = md.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedSha256, ignoreCase = true)) {
                    tmp.delete()
                    throw IOException("SHA-256 tidak cocok untuk ${dest.name}")
                }
            }
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } finally {
            DownloadProgress.finish(dest.name)
            conn.disconnect()
        }
    }

    private fun verifySha256(file: File, expected: String) {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        val actual = md.digest().joinToString("") { "%02x".format(it) }
        check(actual.equals(expected, ignoreCase = true)) {
            "SHA-256 tidak cocok: $actual"
        }
    }
}