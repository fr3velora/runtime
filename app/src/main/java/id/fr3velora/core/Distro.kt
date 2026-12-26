package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import android.system.Os
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

object Distro {
    const val PROOT_URL = ""
    const val PROOT_SHA256 = ""

    private const val MARKER = ".fvx-installed"
    private const val MODE_OWNER_RWX = 448
    private const val MODE_OWNER_RW = 384
    private const val MODE_X755 = 493
    private const val MODE_TMP = 1023
    private const val BUSYBOX_LINK_STUB = "/bin/busybox"
    private const val BUSYBOX_REPAIR_MARKER = ".fvx-busybox-links-fixed"
    private const val APK_KEYS_REPAIR_MARKER = ".fvx-apk-keys-fixed"
    private const val FASTFETCH_LOGO_ASSET = "fr3velora-fastfetch-logo.txt"
    private const val FASTFETCH_LOGO_PATH = "usr/share/fr3velora/fastfetch-logo.txt"

    private const val MAX_RETRIES = 3

    private const val READ_TIMEOUT_MS = 0
    private const val CONNECT_TIMEOUT_MS = 20_000

    private val _state = MutableStateFlow<DistroState>(DistroState.NotInstalled)
    val state: StateFlow<DistroState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private fun base(c: Context) = File(c.filesDir, "linux")
    private fun rootfs(c: Context) = File(base(c), "alpine")

    fun rootfsDir(c: Context): File = rootfs(c)
    private fun staging(c: Context) = File(base(c), "alpine.tmp")
    private fun downloads(c: Context) = File(base(c), "dl")
    private fun prootDownloaded(c: Context) = File(File(base(c), "bin"), "proot")

    fun prootFile(c: Context): File? {
        val bundled = File(c.applicationInfo.nativeLibraryDir, "libproot.so")
        if (bundled.isFile) return bundled
        return prootDownloaded(c).takeIf { it.isFile && it.canExecute() }
    }

    fun isReady(c: Context): Boolean = File(rootfs(c), MARKER).isFile && prootFile(c) != null

    fun refresh(c: Context) {
        if (_state.value is DistroState.Installing) return
        _state.value = if (isReady(c)) DistroState.Ready else DistroState.NotInstalled
    }

    fun install(ctx: Context) {
        val c = ctx.applicationContext
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                installBlocking(c) { step, frac ->
                    _state.value = DistroState.Installing(step, frac)
                }
                LogBus.log(Src.SYSTEM, "Fr3velora Linux terpasang")
                _state.value = DistroState.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val msg = e.message ?: e.javaClass.simpleName
                LogBus.log(Src.SYSTEM, "Pasang Linux gagal: $msg", true)
                runCatching { deleteTree(staging(c)) }
                _state.value = DistroState.Failed(msg)
            }
        }
    }

    /** Versi blocking untuk RuntimePayloads.installAll (IO thread). */
    fun installBlocking(c: Context, onProgress: (String, Float?) -> Unit = { _, _ -> }) {
        onProgress("Menyiapkan proot…", 0.05f)
        ensureProot(c)
        onProgress("Memasang rootfs…", 0.15f)
        installAlpine(c, onProgress)
        onProgress("Linux siap", 1f)
        _state.value = DistroState.Ready
    }

    private fun ensureProot(c: Context) {
        if (prootFile(c) != null) return
        if (PROOT_URL.isBlank() || PROOT_SHA256.isBlank()) {
            throw IOException(
                "proot belum ada. Taruh binary proot statis arm64 sebagai " +
                    "app/src/main/jniLibs/arm64-v8a/libproot.so lalu build ulang " +
                    "(atau isi Distro.PROOT_URL dan PROOT_SHA256).",
            )
        }
        val dest = prootDownloaded(c)
        downloadWithRetry(PROOT_URL, dest, "Mengunduh proot", PROOT_SHA256)
        val magic = dest.inputStream().use { i -> ByteArray(4).also { i.read(it) } }
        if (!(magic[0] == 0x7f.toByte() && magic[1] == 'E'.code.toByte() && magic[2] == 'L'.code.toByte())) {
            dest.delete()
            throw IOException("Berkas proot bukan ELF")
        }
        Os.chmod(dest.absolutePath, MODE_X755)
    }

    private fun installAlpine(c: Context, onProgress: (String, Float?) -> Unit = { _, _ -> }) {
        onProgress("Mengambil arsip rootfs…", 0.2f)
        // Prioritas: unduhan RuntimePayloads (APK ramping). Assets hanya fallback dev.
        val tarball = RuntimePayloads.ensureRootfsArchive(c) { onProgress(it, 0.3f) }

        onProgress("Mengekstrak Fr3velora Linux…", 0.45f)
        val stage = staging(c)
        deleteTree(stage)
        stage.mkdirs()
        extract(tarball, stage)
        repairBusyBoxLinks(stage)
        ensureApkKeys(stage)
        configure(stage)
        installFastfetchLogo(c, stage)

        onProgress("Memfinalisasi rootfs…", 0.85f)
        deleteTree(rootfs(c))
        if (!stage.renameTo(rootfs(c))) throw IOException("Gagal memindahkan rootfs")
        File(rootfs(c), MARKER).writeText(RuntimePayloads.ROOTFS_NAME)
        // Jangan hapus cache rootfs — bisa dipakai reinstall offline
        onProgress("Rootfs siap", 0.95f)
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "fr3velora")
        }

    private fun downloadWithRetry(url: String, dest: File, step: String, expectedSha256: String) {
        var lastError: Exception? = null
        repeat(MAX_RETRIES) { attempt ->
            try {
                if (attempt > 0) {
                    _state.value = DistroState.Installing("$step (percobaan ${attempt + 1}/$MAX_RETRIES)…", null)
                    Thread.sleep(2000L * attempt)
                }
                downloadOnce(url, dest, step, expectedSha256)
                return
            } catch (e: Exception) {
                lastError = e
                dest.delete()
                LogBus.log(Src.SYSTEM, "Download gagal (percobaan ${attempt + 1}): ${e.message}", true)
            }
        }
        throw lastError ?: IOException("Download gagal setelah $MAX_RETRIES percobaan")
    }

    private fun downloadOnce(url: String, dest: File, step: String, expectedSha256: String) {
        val conn = open(url)
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode} dari ${URL(url).host}")
            val total = conn.contentLengthLong
            val md = MessageDigest.getInstance("SHA-256")
            dest.parentFile?.mkdirs()
            var got = 0L

            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                        got += n
                        DownloadProgress.report(dest.name, got, total)
                        _state.value = DistroState.Installing(step, if (total > 0) got.toFloat() / total else null)
                    }
                }
            }

            if (total > 0 && got < total) {
                throw IOException("Download tidak lengkap: dapat $got dari $total byte")
            }

            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (!hex.equals(expectedSha256, ignoreCase = true)) {
                throw IOException("SHA-256 tidak cocok untuk ${dest.name} (dapat $got byte)")
            }
        } finally {
            DownloadProgress.finish(dest.name)
            conn.disconnect()
        }
    }

    private fun verifySha256(file: File, expected: String) {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (!hex.equals(expected, ignoreCase = true)) {
            throw IOException("SHA-256 tidak cocok untuk ${file.name}")
        }
    }

    private fun entryPath(root: Path, raw: String): Path {
        val p = root.resolve(raw.trimStart('/').removePrefix("./")).normalize()
        if (!p.startsWith(root)) throw IOException("Entri tar tidak aman: $raw")
        return p
    }

    private fun extract(tarball: File, dest: File) {
        val root = dest.toPath().toAbsolutePath().normalize()
        TarArchiveInputStream(GZIPInputStream(tarball.inputStream().buffered(1 shl 16))).use { tin ->
            var e = tin.nextEntry as TarArchiveEntry?
            while (e != null) {
                val name = e.name.trimStart('/').removePrefix("./")
                if (name.isNotEmpty() && name != ".") extractEntry(tin, e, root)
                e = tin.nextEntry as TarArchiveEntry?
            }
        }
    }

    private fun extractEntry(tin: TarArchiveInputStream, e: TarArchiveEntry, root: Path) {
        val target = entryPath(root, e.name)
        val f = target.toFile()
        val mode = e.mode and 0xFFF
        when {
            e.isDirectory -> {
                f.mkdirs()
                Os.chmod(f.path, mode or MODE_OWNER_RWX)
            }
            e.isSymbolicLink -> {
                f.parentFile?.mkdirs()
                Files.deleteIfExists(target)
                Os.symlink(e.linkName, f.path)
            }
            e.isLink -> {
                val src = entryPath(root, e.linkName)
                if (Files.isRegularFile(src, LinkOption.NOFOLLOW_LINKS)) {
                    f.parentFile?.mkdirs()
                    Files.copy(src, target, StandardCopyOption.REPLACE_EXISTING)
                    Os.chmod(f.path, mode or MODE_OWNER_RW)
                }
            }
            e.isCharacterDevice || e.isBlockDevice || e.isFIFO -> Unit
            e.isFile -> {
                f.parentFile?.mkdirs()
                Files.deleteIfExists(target)
                val stubBytes = if (e.size == BUSYBOX_LINK_STUB.length.toLong()) {
                    ByteArray(BUSYBOX_LINK_STUB.length).also { bytes ->
                        var offset = 0
                        while (offset < bytes.size) {
                            val n = tin.read(bytes, offset, bytes.size - offset)
                            if (n < 0) break
                            offset += n
                        }
                    }
                } else {
                    null
                }
                if (stubBytes != null && String(stubBytes, Charsets.UTF_8) == BUSYBOX_LINK_STUB) {

                    Os.symlink(BUSYBOX_LINK_STUB, f.path)
                } else {
                    f.outputStream().use { out ->
                        if (stubBytes != null) out.write(stubBytes) else tin.copyTo(out)
                    }
                    Os.chmod(f.path, mode or MODE_OWNER_RW)
                }
            }
            else -> Unit
        }
    }

    private fun repairBusyBoxLinks(root: File) {
        val marker = File(root, BUSYBOX_REPAIR_MARKER)
        if (marker.isFile) return
        val stub = BUSYBOX_LINK_STUB.toByteArray(Charsets.UTF_8)
        Files.walkFileTree(
            root.toPath(),
            object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (attrs.isRegularFile && attrs.size() == stub.size.toLong()) {
                        val contents = runCatching { Files.readAllBytes(file) }.getOrNull()
                        if (contents?.contentEquals(stub) == true) {
                            Files.delete(file)
                            Os.symlink(BUSYBOX_LINK_STUB, file.toString())
                        }
                    }
                    return FileVisitResult.CONTINUE
                }
            },
        )
        marker.writeText("1")
    }

    private fun ensureApkKeys(root: File) {
        val marker = File(root, APK_KEYS_REPAIR_MARKER)
        if (marker.isFile) return
        val source = File(root, "usr/share/apk/keys/aarch64")
        val keys = source.listFiles()?.filter { it.isFile && it.name.endsWith(".rsa.pub") }.orEmpty()
        if (keys.isEmpty()) {
            LogBus.log(Src.SYSTEM, "Kunci Fr3velora Linux aarch64 tidak ditemukan di rootfs", true)
            return
        }
        val destDir = File(root, "etc/apk/keys").apply { mkdirs() }
        keys.forEach { key ->
            Files.copy(key.toPath(), File(destDir, key.name).toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        marker.writeText("aarch64")
    }

    private const val MOTD = """if [ -z "@FVX_MOTD" ]; then
  export FVX_MOTD=1
  E=@(printf '\033'); R="@E[0m"
  O="@E[1;38;5;252m"; G="@E[38;5;114m"; Y="@E[38;5;250m"; C="@E[38;5;81m"
  P="@E[38;5;141m"; D="@E[38;5;240m"; T="@E[38;5;252m"; M="@E[38;5;245m"
  __r() { printf '  %s●%s %s%-7s%s %s%s\n' "@1" "@R" "@T" "@2" "@R" "@3" "@R"; }
  __p() { printf '  %s●%s %s%s%s\n' "@Y" "@R" "@C" "@1" "@R"; }
  __l() { printf '  %s──────────────────────────────%s\n' "@D" "@R"; }
  os=@(cat /etc/alpine-release 2>/dev/null); os=@{os:--}
  arch=@(uname -m 2>/dev/null); arch=@{arch:--}
  kern=@(uname -r 2>/dev/null); kern=@{kern:--}
  cpu=@(nproc 2>/dev/null); cpu=@{cpu:--}
  mem=@(awk '/MemTotal/{t=@2} /MemAvailable/{a=@2} END{if(t>0) printf "%.1f / %.1f GB",(t-a)/1048576,t/1048576}' /proc/meminfo 2>/dev/null); mem=@{mem:--}
  dsk=@(df -h /root 2>/dev/null | awk 'NR==2{print @3 " / " @2}'); dsk=@{dsk:--}
  printf '  %s◆ Fr3velora Linux%s\n' "@O" "@R"
  printf '  %sproot%s\n' "@M" "@R"
  __l
  __r "@G" "Sistem" "@M@os · @arch"
  __r "@G" "Kernel" "@M@kern"
  __r "@G" "CPU" "@M@cpu core"
  __r "@G" "RAM" "@M@mem"
  __r "@G" "Disk" "@M@dsk"
  __l
  __p "pkg install nodejs npm"
  __p "pkg install python3 git"
  __p "pkg install fastfetch"
  echo
fi
"""

    private const val FASTFETCH_FN = """fastfetch() {
  if [ ! -x /usr/bin/fastfetch ]; then
    printf 'Fastfetch belum terpasang. Gunakan: pkg install fastfetch\n'
    return 127
  fi
  command /usr/bin/fastfetch --logo-type file --logo /usr/share/fr3velora/fastfetch-logo.txt --logo-position top "%A"
}
"""

    private const val NOTFOUND = """if [ -n "@BASH_VERSION" ]; then
  command_not_found_handle() {
    local c=@1 p
    printf '\n  \033[1;38;5;196m✘\033[0m \033[1;38;5;252m%s\033[0m belum terpasang\n' "@c"
    p=@(pkg search -q "cmd:@c" 2>/dev/null | sed 's/-[0-9][^-]*-r[0-9]*@//' | sort -u | head -3 | tr '\n' ' ')
    if [ -n "@p" ]; then
      printf '  \033[38;5;245mPasang dengan:\033[0m pkg install \033[38;5;81m%s\033[0m\n\n' "@{p% }"
    elif [ -z "@(pkg search -q busybox 2>/dev/null)" ]; then
      printf '  \033[38;5;245mIndeks paket belum tersedia. Gunakan:\033[0m pkg install <nama-paket>\n\n'
    else
      printf '  \033[38;5;245mTidak ada paket Fr3velora Linux dengan perintah ini.\033[0m\n\n'
    fi
    return 127
  }
else
__has() { _i=@IFS; IFS=:; for _d in @PATH; do if [ -x "@_d/@1" ]; then IFS=@_i; return 0; fi; done; IFS=@_i; return 1; }
__w() {
  local c=@1 p=@2
  shift 2
  if __has "@c"; then command "@c" "%A"; return; fi
  printf '\n  \033[1;38;5;196m✘\033[0m \033[1;38;5;252m%s\033[0m belum terpasang\n' "@c"
  printf '  \033[38;5;245mPasang dengan:\033[0m pkg install \033[38;5;81m%s\033[0m\n\n' "@p"
  return 127
}
npm() { __w npm "nodejs npm" "%A"; }
npx() { __w npx "nodejs npm" "%A"; }
node() { __w node "nodejs" "%A"; }
yarn() { __w yarn "yarn" "%A"; }
python3() { __w python3 "python3" "%A"; }
python() { __w python "python3" "%A"; }
pip() { __w pip "py3-pip" "%A"; }
pip3() { __w pip3 "py3-pip" "%A"; }
git() { __w git "git" "%A"; }
curl() { __w curl "curl" "%A"; }
nano() { __w nano "nano" "%A"; }
vim() { __w vim "vim" "%A"; }
bash() { __w bash "bash" "%A"; }
php() { __w php "php" "%A"; }
ruby() { __w ruby "ruby" "%A"; }
go() { __w go "go" "%A"; }
cargo() { __w cargo "cargo" "%A"; }
gcc() { __w gcc "gcc musl-dev" "%A"; }
make() { __w make "make" "%A"; }
ssh() { __w ssh "openssh-client" "%A"; }
zip() { __w zip "zip" "%A"; }
sqlite3() { __w sqlite3 "sqlite" "%A"; }
htop() { __w htop "htop" "%A"; }
if [ ! -e /etc/.fvx-bash ] && ! __has bash; then
  : > /etc/.fvx-bash
  if pkg install -q bash >/dev/null 2>&1; then exec bash -l; fi
  printf '  \033[38;5;245mGagal. Coba lagi nanti:\033[0m pkg install bash\n'
fi
fi
"""

    private val PROFILE = ("# fr3velora\n$FVX_PROMPT_FN" +
        "S=0\nexport PS1='${fvxPs1("\\[", "\\]", "\\w")}'\n" +
        "alias ll='ls -la'\nalias la='ls -A'\n$FASTFETCH_FN$NOTFOUND$MOTD").replace('@', '$').replace("%A", "\$@")

    private fun installFastfetchLogo(c: Context, root: File) {
        runCatching {
            val dest = File(root, FASTFETCH_LOGO_PATH)
            dest.parentFile?.mkdirs()
            c.assets.open(FASTFETCH_LOGO_ASSET).buffered().use { input ->
                dest.outputStream().use { input.copyTo(it) }
            }
        }
    }

    private fun configure(root: File) {
        File(root, "etc").mkdirs()
        File(root, "etc/hosts").writeText("127.0.0.1 localhost\n::1 localhost ip6-localhost\n")
        File(root, "etc/profile.d").mkdirs()
        File(root, "etc/profile.d/fvx.sh").writeText(PROFILE)
        File(root, "root").mkdirs()
        File(root, "tmp").mkdirs()
        Os.chmod(File(root, "tmp").path, MODE_TMP)
        Os.chmod(File(root, "root").path, MODE_OWNER_RWX)
    }

    fun launchSpec(c: Context): LaunchSpec? {
        if (!isReady(c)) return null
        val proot = prootFile(c) ?: return null
        val root = rootfs(c)
        repairBusyBoxLinks(root)
        ensureApkKeys(root)
        installFastfetchLogo(c, root)
        writeResolv(c, root)

        runCatching { File(root, "etc/profile.d/fvx.sh").writeText(PROFILE) }
        val proc = writeFakeProc(c)

        cleanupLegacySite(root)
        val tmp = File(c.cacheDir, "proot").apply { mkdirs() }

        val args = buildList {
            add("proot")
            add("--kill-on-exit")
            add("--link2symlink")
            add("-0")
            add("-r"); add(root.absolutePath)
            add("-w"); add("/root")
            for (m in listOf("/dev", "/proc", "/sys")) { add("-b"); add(m) }
            add("-b"); add("${File(root, "tmp").absolutePath}:/dev/shm")
            for (n in listOf("stat", "loadavg", "uptime")) {
                add("-b"); add("${File(proc, n).absolutePath}:/proc/$n")
            }
            add("/usr/bin/env"); add("-i")
            add("HOME=/root")
            add("PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
            add("TERM=xterm-256color")
            add("COLORTERM=truecolor")
            add("LANG=C.UTF-8")
            add("SHELL=/bin/sh")
            add("TMPDIR=/tmp")
            add(if (File(root, "bin/bash").isFile) "/bin/bash" else "/bin/sh"); add("-l")
        }
        val env = listOf(
            "HOME=${c.filesDir.absolutePath}",
            "PATH=/system/bin",
            "TMPDIR=${tmp.absolutePath}",
            "PROOT_TMP_DIR=${tmp.absolutePath}",
            "PROOT_LOADER=${File(c.applicationInfo.nativeLibraryDir, "libproot_loader.so").absolutePath}",
            "PROOT_LOADER_32=${File(c.applicationInfo.nativeLibraryDir, "libproot_loader32.so").absolutePath}",
            "LD_LIBRARY_PATH=${c.applicationInfo.nativeLibraryDir}",
        )
        return LaunchSpec(proot.absolutePath, args, env, base(c).absolutePath)
    }

    internal fun writeResolv(c: Context, root: File) {
        val servers = linkedSetOf<String>()
        runCatching {
            val cm = c.getSystemService(ConnectivityManager::class.java)
            cm?.getLinkProperties(cm.activeNetwork)?.dnsServers
                ?.filterIsInstance<Inet4Address>()
                ?.forEach { servers.add(it.hostAddress ?: return@forEach) }
        }
        servers.add("1.1.1.1")
        servers.add("8.8.8.8")
        runCatching {
            File(root, "etc/resolv.conf").writeText(servers.joinToString("\n", postfix = "\n") { "nameserver $it" })
        }
    }

    private fun writeFakeProc(c: Context): File {
        val dir = File(base(c), "proc").apply { mkdirs() }
        val cpus = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val row = "1957 0 2877 93280 262 342 254 87 0 0"
        File(dir, "stat").writeText(
            buildString {
                append("cpu  ").append(row).append('\n')
                for (i in 0 until cpus) append("cpu").append(i).append(' ').append(row).append('\n')
                append("intr 0\nctxt 0\nbtime ${System.currentTimeMillis() / 1000 - 86_400}\n")
                append("processes 1\nprocs_running 1\nprocs_blocked 0\n")
            },
        )
        File(dir, "loadavg").writeText("0.10 0.07 0.02 1/100 1\n")
        File(dir, "uptime").writeText("%.2f 0.00\n".format(SystemClock.elapsedRealtime() / 1000.0))
        return dir
    }


    private fun cleanupLegacySite(root: File) {
        val site = File(root, "site")
        val path = site.toPath()
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
        runCatching {
            if (Files.isSymbolicLink(path) || !site.isDirectory || site.list()?.isEmpty() == true) {
                Files.delete(path)
            } else {
                val home = File(root, "root").apply { mkdirs() }
                var target = File(home, "site-lama")
                var n = 2
                while (Files.exists(target.toPath(), LinkOption.NOFOLLOW_LINKS)) target = File(home, "site-lama-${n++}")
                Files.move(path, target.toPath())
                LogBus.log(Src.SYSTEM, "Isi /site dipindah ke /root/${target.name}")
            }
        }.onFailure { LogBus.log(Src.SYSTEM, "Gagal membersihkan /site: ${it.message}", true) }
    }

    private fun deleteTree(f: File) {
        val p = f.toPath()
        if (!Files.exists(p, LinkOption.NOFOLLOW_LINKS)) return
        Files.walkFileTree(
            p,
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    runCatching { Os.chmod(dir.toString(), MODE_OWNER_RWX) }
                    return FileVisitResult.CONTINUE
                }
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    Files.deleteIfExists(file)
                    return FileVisitResult.CONTINUE
                }
                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    Files.deleteIfExists(dir)
                    return FileVisitResult.CONTINUE
                }
            },
        )
    }
}
