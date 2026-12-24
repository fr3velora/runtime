package id.fr3velora

import android.content.Context
import android.system.Os
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream

object DevPackBootstrap {

    const val DEVPACK_VERSION = "2026.12.25.14"

    private const val RELEASE_BASE =
        "https://github.com/fr3velora/runtime/releases/download/v1.0.0"

    private const val KOTLIN_VERSION = "2.0.21"
    private const val R8_VERSION = "8.7.18"

    private val JDK_URLS = listOf("$RELEASE_BASE/jdk17-musl-aarch64.tar.gz")
    private val KOTLIN_URLS = listOf("$RELEASE_BASE/kotlin-compiler-$KOTLIN_VERSION.zip")
    private val R8_URLS = listOf("$RELEASE_BASE/r8-$R8_VERSION.jar")
    private val COMPOSE_COMPILER_URLS =
        listOf("$RELEASE_BASE/compose-compiler-plugin.jar")
    private val ANDROID_PLATFORM_ZIP_URLS = listOf("$RELEASE_BASE/platform-35.zip")
    private val COROUTINES_JVM_URLS =
        listOf("$RELEASE_BASE/kotlinx-coroutines-core-jvm-1.9.0.jar")
    private val ANNOTATION_JAR_URLS = listOf("$RELEASE_BASE/annotation-1.9.1.jar")

    private val COMPOSE_JARS = listOf(
        "compose-runtime.jar",
        "compose-ui.jar",
        "material3.jar",
        "compose-foundation.jar",
        "lifecycle-viewmodel.jar",
    )

    var coreClassesUrl: String? = "$RELEASE_BASE/core-classes.jar"
    var rootfsUrl: String? = "$RELEASE_BASE/fr3velora-minirootfs-1.0.0-aarch64.rootfs"
    var cloudflaredUrl: String? = "$RELEASE_BASE/libcloudflared.so"

    @Volatile var lastLog: StringBuilder = StringBuilder()
    @Volatile var lastError: String? = null

    fun resetLog() {
        lastLog = StringBuilder()
        lastError = null
    }

    fun appendLog(line: String) {
        synchronized(this) {
            lastLog.append(line).append('\n')
            if (lastLog.length > 200_000) {
                lastLog.delete(0, lastLog.length - 200_000)
            }
        }
    }

    fun getLogText(): String = synchronized(this) { lastLog.toString() }

    fun rootfs(ctx: Context): File = Distro.rootfsDir(ctx)
    fun devtools(ctx: Context): File = File(rootfs(ctx), "opt/devtools")
    fun versionFile(ctx: Context): File = File(devtools(ctx), "devpack.version")
    fun compileScript(ctx: Context): File = File(devtools(ctx), "compile_plugin.sh")

    fun isInstalled(ctx: Context): Boolean {
        val v = versionFile(ctx)
        if (!v.isFile || v.readText().trim() != DEVPACK_VERSION) return false
        val d = devtools(ctx)
        return File(d, "kotlin-compiler").isDirectory &&
            File(d, "r8.jar").isFile &&
            File(d, "android.jar").isFile &&
            File(d, "core-classes.jar").isFile &&
            compileScript(ctx).isFile &&
            isShellReady(ctx)
    }

    fun isShellReady(ctx: Context): Boolean {
        val root = rootfs(ctx)
        return File(root, "bin/sh").isFile ||
            File(root, "usr/bin/sh").isFile ||
            File(root, "bin/bash").isFile ||
            File(root, "usr/bin/bash").isFile
    }

    suspend fun ensureInstalledWithCtx(
        ctx: Context,
        onProgress: (String) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val log: (String) -> Unit = { line ->
            appendLog(line)
            onProgress(line)
        }
        try {
            if (!Distro.isReady(ctx)) {
                throw IOException("Linux rootfs belum siap. Pasang distro dulu dari Dashboard.")
            }
            if (isInstalled(ctx)) {
                log("Dev pack sudah terpasang (v$DEVPACK_VERSION)")
                return@withContext
            }
            val dest = File(rootfs(ctx), "opt/devtools").apply { mkdirs() }
            val tmp = File(ctx.cacheDir, "devpack").apply { mkdirs() }

            log("Menyiapkan /opt/devtools …")
            log("Memastikan shell (sh/bash) tersedia …")
            ensureShellAvailable(ctx, log)

            val jdkDir = File(dest, "jdk-17")
            if (!File(jdkDir, "bin/java").isFile) {
                log("Mengunduh OpenJDK 17 (musl) aarch64 …")
                val jdkTar = File(tmp, "jdk17.tar.gz")
                downloadFirst(JDK_URLS, jdkTar, log)
                log("Mengekstrak OpenJDK …")
                jdkDir.deleteRecursively()
                jdkDir.mkdirs()
                extractTarGz(jdkTar, jdkDir)
                flattenSingleChild(jdkDir) { File(it, "bin/java").isFile }
                require(File(jdkDir, "bin/java").isFile) { "OpenJDK gagal diekstrak." }
                File(jdkDir, "bin").listFiles()?.forEach { runCatching { it.setExecutable(true) } }
            } else log("OpenJDK 17 sudah ada")

            val kotlinDir = File(dest, "kotlin-compiler")
            if (!File(kotlinDir, "bin/kotlinc").isFile &&
                !File(kotlinDir, "lib/kotlin-compiler.jar").isFile
            ) {
                log("Mengunduh Kotlin compiler $KOTLIN_VERSION …")
                val zip = File(tmp, "kotlin-compiler.zip")
                downloadFirst(KOTLIN_URLS, zip, log)
                log("Mengekstrak Kotlin compiler …")
                kotlinDir.deleteRecursively()
                unzipTo(zip, kotlinDir)
                flattenSingleChild(kotlinDir) {
                    File(it, "bin/kotlinc").isFile || File(it, "lib").isDirectory
                }
                File(kotlinDir, "bin").listFiles()?.forEach { runCatching { it.setExecutable(true) } }
            } else log("Kotlin compiler sudah ada")

            val r8 = File(dest, "r8.jar")
            if (!r8.isFile) {
                log("Mengunduh R8 (d8) …")
                downloadFirst(R8_URLS, r8, log)
            }

            val ccp = File(dest, "compose-compiler-plugin.jar")
            if (!ccp.isFile || ccp.length() < 1000L) {
                log("Mengunduh Compose compiler plugin (embeddable) …")
                downloadFirst(COMPOSE_COMPILER_URLS, ccp, log)
            }

            val ajar = File(dest, "android.jar")
            if (!ajar.isFile || ajar.length() < 1_000_000L) {
                log("Mengunduh android.jar (API 35) …")
                downloadAndroidJar(ajar, tmp, log)
            }

            for (name in COMPOSE_JARS) {
                val out = File(dest, name)
                if (out.isFile && out.length() > 0L) continue
                log("Mengunduh $name …")
                downloadFirst(listOf("$RELEASE_BASE/$name"), out, log)
            }

            val coroutines = File(dest, "coroutines-core.jar")
            if (!coroutines.isFile) {
                log("Mengunduh kotlinx-coroutines-core-jvm …")
                downloadFirst(COROUTINES_JVM_URLS, coroutines, log)
            }

            val annotation = File(dest, "annotation.jar")
            if (!annotation.isFile) {
                log("Mengunduh androidx.annotation …")
                downloadFirst(ANNOTATION_JAR_URLS, annotation, log)
            }

            val core = File(dest, "core-classes.jar")
            if (!core.isFile || core.length() <= 22L) {
                val cu = coreClassesUrl
                if (!cu.isNullOrBlank()) {
                    log("Mengunduh core-classes.jar …")
                    download(cu, core)
                    if (core.length() <= 22L) {
                        throw IOException("core-classes.jar kosong / tidak valid")
                    }
                } else {
                    core.writeBytes(
                        byteArrayOf(
                            0x50, 0x4B, 0x05, 0x06, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                        ),
                    )
                }
            }

            log("Menulis compile_plugin.sh …")
            val script = compileScript(ctx)
            script.writeText(COMPILE_SCRIPT)
            runCatching { Os.chmod(script.absolutePath, 493) }
            script.setExecutable(true)

            versionFile(ctx).writeText(DEVPACK_VERSION)
            lastError = null
            log("Dev pack v$DEVPACK_VERSION siap")
        } catch (e: Exception) {
            lastError = buildString {
                appendLine("Dev pack install gagal:")
                appendLine(e.message ?: e.javaClass.simpleName)
                appendLine("--- LOG ---")
                append(getLogText().takeLast(4000))
            }
            throw e
        }
    }

    suspend fun ensureShellAvailable(
        ctx: Context,
        onProgress: (String) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val root = rootfs(ctx)
        val hasSh = File(root, "bin/sh").isFile || File(root, "usr/bin/sh").isFile
        val hasBash = File(root, "bin/bash").isFile || File(root, "usr/bin/bash").isFile
        if (hasSh && hasBash) {
            onProgress("Shell (sh + bash) sudah tersedia")
            return@withContext
        }
        if (!hasBash && File(root, "bin/busybox").isFile) {
            runCatching {
                Os.symlink("/bin/busybox", File(root, "bin/bash").absolutePath)
            }.onSuccess { onProgress("bash → busybox (symlink) dibuat") }
        }
        if (File(root, "bin/bash").isFile || File(root, "usr/bin/bash").isFile) {
            onProgress("bash tersedia")
            return@withContext
        }
        onProgress("bash belum ada — mencoba install lewat package manager di rootfs …")
        val candidates = listOf(
            listOf("apk", "add", "--no-cache", "bash"),
            listOf("apt-get", "update"),
            listOf("apt-get", "install", "-y", "bash"),
            listOf("apt", "update"),
            listOf("apt", "install", "-y", "bash"),
            listOf("pkg", "install", "-y", "bash"),
        )
        for (cmd in candidates) {
            val ok = runCatching {
                onProgress("Menjalankan: ${cmd.joinToString(" ")}")
                val pb = ProcessBuilder(cmd)
                    .directory(root)
                    .redirectErrorStream(true)
                val proc = pb.start()
                val reader = BufferedReader(InputStreamReader(proc.inputStream))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    onProgress("[shell] ${line?.take(160)}")
                }
                proc.waitFor() == 0
            }.getOrDefault(false)
            if (File(root, "bin/bash").isFile || File(root, "usr/bin/bash").isFile) {
                onProgress("bash terinstall")
                return@withContext
            }
            if (!ok) onProgress("Perintah gagal, lanjut ke kandidat berikutnya …")
        }
        if (!isShellReady(ctx)) {
            onProgress("PERINGATAN: sh/bash tidak ditemukan setelah semua percobaan.")
        } else {
            onProgress("Shell siap dipakai (tanpa bash, hanya sh)")
        }
    }

    suspend fun runCompilePlugin(
        ctx: Context,
        onProgress: (String) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        resetLog()
        val log: (String) -> Unit = { line ->
            appendLog(line)
            onProgress(line)
        }
        try {
            if (!Distro.isReady(ctx)) {
                throw IOException("Linux rootfs belum siap.")
            }
            if (!isInstalled(ctx)) {
                ensureInstalledWithCtx(ctx, log)
            }
            ensureShellAvailable(ctx, log)
            val script = compileScript(ctx)
            val root = rootfs(ctx)
            val shPath = listOf(
                File(root, "bin/bash"),
                File(root, "usr/bin/bash"),
                File(root, "bin/sh"),
                File(root, "usr/bin/sh"),
            ).firstOrNull { it.isFile }?.absolutePath
                ?: throw IOException("Tidak ada /bin/sh atau /bin/bash di rootfs")

            log("Menjalankan compile_plugin.sh via $shPath …")
            val pb = ProcessBuilder(shPath, script.absolutePath)
                .directory(root)
                .redirectErrorStream(true)
            val env = pb.environment()
            env["PATH"] = "/opt/devtools/jdk-17/bin:/opt/devtools/kotlin-compiler/bin:/bin:/usr/bin:/sbin:/usr/sbin"
            env["JAVA_HOME"] = "/opt/devtools/jdk-17"
            val proc = pb.start()
            val reader = BufferedReader(InputStreamReader(proc.inputStream))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                log(line ?: "")
            }
            val code = proc.waitFor()
            if (code != 0) {
                throw IOException("Compile gagal (exit $code)")
            }
            log("Compile selesai")
            lastError = null
        } catch (e: Exception) {
            lastError = buildString {
                appendLine("Compile gagal:")
                appendLine(e.message ?: e.javaClass.simpleName)
                appendLine("--- LOG ---")
                append(getLogText().takeLast(4000))
            }
            throw e
        }
    }

    private fun downloadAndroidJar(dest: File, tmpDir: File, onProgress: (String) -> Unit) {
        val zip = File(tmpDir, "platform-35.zip")
        downloadFirst(ANDROID_PLATFORM_ZIP_URLS, zip, onProgress)
        val extractDir = File(tmpDir, "platform-35").apply {
            deleteRecursively()
            mkdirs()
        }
        unzipTo(zip, extractDir)
        val found = extractDir.walkTopDown()
            .firstOrNull { it.isFile && it.name == "android.jar" }
            ?: throw IOException("android.jar tidak ditemukan di platform-35.zip")
        found.copyTo(dest, overwrite = true)
        zip.delete()
        extractDir.deleteRecursively()
    }

    private fun flattenSingleChild(dir: File, pred: (File) -> Boolean) {
        dir.listFiles()?.firstOrNull { it.isDirectory && pred(it) }?.let { nested ->
            nested.listFiles()?.forEach { child ->
                val target = File(dir, child.name)
                if (!child.renameTo(target)) {
                    child.copyRecursively(target, overwrite = true)
                    child.deleteRecursively()
                }
            }
            nested.deleteRecursively()
        }
    }

    private fun downloadFirst(urls: List<String>, dest: File, onProgress: (String) -> Unit) {
        var last: Exception? = null
        for (u in urls) {
            try {
                download(u, dest)
                return
            } catch (e: Exception) {
                last = e
                onProgress("Gagal ${runCatching { URL(u).host }.getOrDefault("?")}: ${e.message?.take(80)}")
            }
        }
        throw IOException("Semua mirror gagal untuk ${dest.name}", last)
    }

    private fun download(url: String, dest: File) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.absolutePath + ".part")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 180_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "FR3VELORA-DevPack/1")
        }
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode} ($url)")
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(64 * 1024)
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
                    if (e.name.contains("/bin/") || e.name.endsWith(".sh")) out.setExecutable(true)
                }
                zis.closeEntry()
            }
        }
    }

    private fun extractTarGz(tarGz: File, dest: File) {
        dest.mkdirs()
        TarArchiveInputStream(GZIPInputStream(tarGz.inputStream().buffered(1 shl 16))).use { tin ->
            var e = tin.nextEntry as TarArchiveEntry?
            while (e != null) {
                val name = e.name.trimStart('/')
                if (name.isNotEmpty() && name != ".") {
                    val out = File(dest, name)
                    when {
                        e.isDirectory -> out.mkdirs()
                        e.isLink -> {
                            out.parentFile?.mkdirs()
                            val linkTarget = e.linkName ?: ""
                            runCatching {
                                out.delete()
                                Os.symlink(linkTarget, out.absolutePath)
                            }.onFailure {
                                out.parentFile?.mkdirs()
                                out.writeBytes(ByteArray(0))
                            }
                        }
                        else -> {
                            out.parentFile?.mkdirs()
                            FileOutputStream(out).use { tin.copyTo(it) }
                            if ((e.mode and 0b001001001) != 0) out.setExecutable(true)
                        }
                    }
                }
                e = tin.nextEntry as TarArchiveEntry?
            }
        }
    }

    private val COMPILE_SCRIPT = """
#!/bin/sh
set -e
DEVTOOLS=/opt/devtools
PROJECT=/project
OUT=/plugin
WORKDIR=/tmp/fvx-compile

export PATH="/bin:/usr/bin:/sbin:/usr/sbin:§{PATH}"

export JAVA_HOME="§{DEVTOOLS}/jdk-17"
export PATH="§{JAVA_HOME}/bin:§{DEVTOOLS}/kotlin-compiler/bin:§{PATH}"

echo "==> FR3VELORA compile_plugin"
echo "    JAVA_HOME=§{JAVA_HOME}"
echo "    PROJECT=§{PROJECT}"

if [ ! -x "§{JAVA_HOME}/bin/java" ]; then
  echo "ERROR: java tidak ditemukan di §{JAVA_HOME}"
  exit 1
fi

rm -rf "§{WORKDIR}"
mkdir -p "§{WORKDIR}/classes" "§{OUT}"

SOURCES=""
if [ -d "§{PROJECT}/plugin/src" ]; then
  SOURCES=§(find "§{PROJECT}/plugin/src" -name '*.kt' 2>/dev/null || true)
fi
if [ -z "§{SOURCES}" ]; then
  SOURCES=§(find "§{PROJECT}" -name '*.kt' -not -path '*/build/*' -not -path '*/.gradle/*' 2>/dev/null || true)
fi
if [ -z "§{SOURCES}" ]; then
  echo "ERROR: tidak ada file .kt di §{PROJECT}"
  exit 1
fi

echo "==> Sumber:"
echo "§{SOURCES}" | tr ' ' '\n' | sed 's/^/    /'

CP="§{DEVTOOLS}/android.jar"
for j in compose-runtime.jar compose-ui.jar material3.jar compose-foundation.jar \
         lifecycle-viewmodel.jar coroutines-core.jar annotation.jar core-classes.jar; do
  [ -f "§{DEVTOOLS}/§{j}" ] && CP="§{CP}:§{DEVTOOLS}/§{j}"
done
if [ -d "§{DEVTOOLS}/kotlin-compiler/lib" ]; then
  for j in "§{DEVTOOLS}/kotlin-compiler/lib"/*.jar; do
    [ -f "§j" ] && CP="§{CP}:§j"
  done
fi

PLUGIN_OPTS=""
if [ -f "§{DEVTOOLS}/compose-compiler-plugin.jar" ]; then
  PLUGIN_OPTS="-Xplugin=§{DEVTOOLS}/compose-compiler-plugin.jar"
fi

echo "==> kotlinc (K2JVMCompiler) …"
if [ ! -f "§{DEVTOOLS}/kotlin-compiler/lib/kotlin-compiler.jar" ]; then
  echo "ERROR: kotlin-compiler.jar tidak ditemukan"
  exit 1
fi

java -cp "§{DEVTOOLS}/kotlin-compiler/lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -jvm-target 17 \
  -classpath "§{CP}" \
  -Xfriend-paths="§{DEVTOOLS}/core-classes.jar" \
  -d "§{WORKDIR}/classes" \
  §{PLUGIN_OPTS} \
  §{SOURCES}

echo "==> d8 …"
if [ ! -f "§{DEVTOOLS}/r8.jar" ]; then
  echo "ERROR: r8.jar tidak ada"
  exit 1
fi

CLASS_LIST=§(find "§{WORKDIR}/classes" -name '*.class' | tr '\n' ' ')
if [ -z "§{CLASS_LIST}" ]; then
  echo "ERROR: tidak ada .class hasil compile"
  exit 1
fi

java -cp "§{DEVTOOLS}/r8.jar" com.android.tools.r8.D8 \
  --min-api 26 \
  --output "§{WORKDIR}" \
  --lib "§{DEVTOOLS}/android.jar" \
  §{CLASS_LIST}

if [ ! -f "§{WORKDIR}/classes.dex" ]; then
  echo "ERROR: classes.dex tidak dihasilkan"
  exit 1
fi

cp -f "§{WORKDIR}/classes.dex" "§{OUT}/current.dex"
echo "==> Selesai: §{OUT}/current.dex (§(wc -c < "§{OUT}/current.dex") bytes)"
""".trimIndent().replace('§', '$') + "\n"
}