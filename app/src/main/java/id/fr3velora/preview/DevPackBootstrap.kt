package id.fr3velora

import android.content.Context
import android.system.Os
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream

object DevPackBootstrap {

    const val DEVPACK_VERSION = "2026.12.25.7"

    private const val KOTLIN_VERSION = "2.0.21"
    private const val R8_VERSION = "8.7.18"

    private val JDK_URLS = listOf(
        "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.13%2B11/OpenJDK17U-jdk_aarch64_alpine-linux_hotspot_17.0.13_11.tar.gz",
        "https://api.adoptium.net/v3/binary/latest/17/ga/alpine-linux/aarch64/jdk/hotspot/normal/eclipse",
    )
    private val KOTLIN_URLS = listOf(
        "https://github.com/JetBrains/kotlin/releases/download/v$KOTLIN_VERSION/kotlin-compiler-$KOTLIN_VERSION.zip",
    )
    private val R8_URLS = listOf(
        "https://dl.google.com/android/maven2/com/android/tools/r8/$R8_VERSION/r8-$R8_VERSION.jar",
        "https://maven.aliyun.com/repository/google/com/android/tools/r8/$R8_VERSION/r8-$R8_VERSION.jar",
    )
    private val COMPOSE_COMPILER_URLS = listOf(
        "https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-compose-compiler-plugin/$KOTLIN_VERSION/kotlin-compose-compiler-plugin-$KOTLIN_VERSION.jar",
        "https://maven.aliyun.com/repository/central/org/jetbrains/kotlin/kotlin-compose-compiler-plugin/$KOTLIN_VERSION/kotlin-compose-compiler-plugin-$KOTLIN_VERSION.jar",
    )
    private val ANDROID_PLATFORM_ZIP_URLS = listOf(
        "https://dl.google.com/android/repository/platform-34_r02.zip",
        "https://dl.google.com/android/repository/platform-34_r01.zip",
    )

    private data class AarLib(
        val group: String,
        val artifact: String,
        val version: String,
        val outputName: String,
    )

    private val COMPOSE_AARS = listOf(
        AarLib("androidx.compose.runtime", "runtime-android", "1.7.5", "compose-runtime.jar"),
        AarLib("androidx.compose.ui", "ui-android", "1.7.5", "compose-ui.jar"),
        AarLib("androidx.compose.material3", "material3-android", "1.3.1", "material3.jar"),
        AarLib("androidx.compose.foundation", "foundation-android", "1.7.5", "compose-foundation.jar"),
        AarLib("androidx.lifecycle", "lifecycle-viewmodel", "2.8.7", "lifecycle-viewmodel.jar"),
    )

    private val COROUTINES_JVM_URLS = listOf(
        "https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.9.0/kotlinx-coroutines-core-jvm-1.9.0.jar",
    )
    private val ANNOTATION_JAR_URLS = listOf(
        "https://dl.google.com/dl/android/maven2/androidx/annotation/annotation/1.9.1/annotation-1.9.1.jar",
        "https://maven.aliyun.com/repository/google/androidx/annotation/annotation/1.9.1/annotation-1.9.1.jar",
    )

    var coreClassesUrl: String? =
        "https://github.com/fr3velora/runtime/releases/download/v1.0.0/core-classes.jar"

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
            compileScript(ctx).isFile
    }

    suspend fun ensureInstalledWithCtx(
        ctx: Context,
        onProgress: (String) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        if (!Distro.isReady(ctx)) {
            error("Linux rootfs belum siap. Pasang distro dulu dari Dashboard.")
        }
        if (isInstalled(ctx)) {
            onProgress("Dev pack sudah terpasang (v$DEVPACK_VERSION)")
            return@withContext
        }
        val dest = File(rootfs(ctx), "opt/devtools").apply { mkdirs() }
        val tmp = File(ctx.cacheDir, "devpack").apply { mkdirs() }

        onProgress("Menyiapkan /opt/devtools …")

        val jdkDir = File(dest, "jdk-17")
        if (!File(jdkDir, "bin/java").isFile) {
            onProgress("Mengunduh OpenJDK 17 (musl) aarch64 …")
            val jdkTar = File(tmp, "jdk17.tar.gz")
            downloadFirst(JDK_URLS, jdkTar, onProgress)
            onProgress("Mengekstrak OpenJDK …")
            jdkDir.deleteRecursively()
            jdkDir.mkdirs()
            extractTarGz(jdkTar, jdkDir)
            flattenSingleChild(jdkDir) { File(it, "bin/java").isFile }
            require(File(jdkDir, "bin/java").isFile) { "OpenJDK gagal diekstrak." }
            File(jdkDir, "bin").listFiles()?.forEach { runCatching { it.setExecutable(true) } }
        } else onProgress("OpenJDK 17 sudah ada")

        val kotlinDir = File(dest, "kotlin-compiler")
        if (!File(kotlinDir, "bin/kotlinc").isFile && !File(kotlinDir, "lib/kotlin-compiler.jar").isFile) {
            onProgress("Mengunduh Kotlin compiler $KOTLIN_VERSION …")
            val zip = File(tmp, "kotlin-compiler.zip")
            downloadFirst(KOTLIN_URLS, zip, onProgress)
            onProgress("Mengekstrak Kotlin compiler …")
            kotlinDir.deleteRecursively()
            unzipTo(zip, kotlinDir)
            flattenSingleChild(kotlinDir) {
                File(it, "bin/kotlinc").isFile || File(it, "lib").isDirectory
            }
            File(kotlinDir, "bin").listFiles()?.forEach { runCatching { it.setExecutable(true) } }
        } else onProgress("Kotlin compiler sudah ada")

        val r8 = File(dest, "r8.jar")
        if (!r8.isFile) {
            onProgress("Mengunduh R8 (d8) …")
            downloadFirst(R8_URLS, r8, onProgress)
        }

        val ccp = File(dest, "compose-compiler-plugin.jar")
        if (!ccp.isFile) {
            onProgress("Mengunduh Compose compiler plugin …")
            downloadFirst(COMPOSE_COMPILER_URLS, ccp, onProgress)
        }

        val ajar = File(dest, "android.jar")
        if (!ajar.isFile || ajar.length() < 1_000_000L) {
            onProgress("Mengunduh android.jar (API 34) …")
            downloadAndroidJar(ajar, tmp, onProgress)
        }

        for (lib in COMPOSE_AARS) {
            val out = File(dest, lib.outputName)
            if (out.isFile && out.length() > 0L) continue
            onProgress("Mengunduh ${lib.artifact} (AAR) …")
            val base = lib.group.replace('.', '/')
            val file = "${lib.artifact}-${lib.version}.aar"
            val urls = listOf(
                "https://dl.google.com/dl/android/maven2/$base/${lib.artifact}/${lib.version}/$file",
                "https://maven.aliyun.com/repository/google/$base/${lib.artifact}/${lib.version}/$file",
                "https://repo.huaweicloud.com/repository/maven/$base/${lib.artifact}/${lib.version}/$file",
            )
            downloadAarClassesJar(urls, out, tmp, onProgress)
        }

        val coroutines = File(dest, "coroutines-core.jar")
        if (!coroutines.isFile) {
            onProgress("Mengunduh kotlinx-coroutines-core-jvm …")
            downloadFirst(COROUTINES_JVM_URLS, coroutines, onProgress)
        }

        val annotation = File(dest, "annotation.jar")
        if (!annotation.isFile) {
            onProgress("Mengunduh androidx.annotation …")
            downloadFirst(ANNOTATION_JAR_URLS, annotation, onProgress)
        }

        val core = File(dest, "core-classes.jar")
        if (!core.isFile || core.length() <= 22L) {
            val cu = coreClassesUrl
            if (!cu.isNullOrBlank()) {
                onProgress("Mengunduh core-classes.jar …")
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

        onProgress("Menulis compile_plugin.sh …")
        val script = compileScript(ctx)
        script.writeText(COMPILE_SCRIPT)
        runCatching { Os.chmod(script.absolutePath, 493) }
        script.setExecutable(true)

        versionFile(ctx).writeText(DEVPACK_VERSION)
        onProgress("Dev pack v$DEVPACK_VERSION siap")
    }

    private fun downloadAndroidJar(dest: File, tmpDir: File, onProgress: (String) -> Unit) {
        val zip = File(tmpDir, "platform-34.zip")
        downloadFirst(ANDROID_PLATFORM_ZIP_URLS, zip, onProgress)
        val extractDir = File(tmpDir, "platform-34").apply {
            deleteRecursively()
            mkdirs()
        }
        unzipTo(zip, extractDir)
        val found = extractDir.walkTopDown()
            .firstOrNull { it.isFile && it.name == "android.jar" }
            ?: throw IOException("android.jar tidak ditemukan di platform-34.zip")
        found.copyTo(dest, overwrite = true)
        zip.delete()
        extractDir.deleteRecursively()
    }

    private fun downloadAarClassesJar(
        urls: List<String>,
        destJar: File,
        tmpDir: File,
        onProgress: (String) -> Unit,
    ) {
        var last: Exception? = null
        for (u in urls) {
            val aar = File(tmpDir, destJar.name + ".aar")
            try {
                download(u, aar)
                ZipInputStream(aar.inputStream().buffered()).use { zis ->
                    var found = false
                    while (true) {
                        val e = zis.nextEntry ?: break
                        if (e.name == "classes.jar" || e.name.endsWith("/classes.jar")) {
                            destJar.parentFile?.mkdirs()
                            FileOutputStream(destJar).use { out -> zis.copyTo(out) }
                            found = true
                            break
                        }
                        zis.closeEntry()
                    }
                    if (!found) throw IOException("classes.jar tidak ada di ${aar.name}")
                }
                aar.delete()
                return
            } catch (e: Exception) {
                last = e
                aar.delete()
                onProgress("Gagal AAR ${runCatching { URL(u).host }.getOrDefault("?")}: ${e.message?.take(80)}")
            }
        }
        throw IOException("Semua mirror gagal untuk ${destJar.name}", last)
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
                        e.isSymbolicLink -> {
                            out.parentFile?.mkdirs()
                            val linkTarget = e.linkName
                            runCatching {
                                if (out.exists() || out.isSymbolicLink) out.delete()
                                Os.symlink(linkTarget, out.absolutePath)
                            }.onFailure {
                                FileOutputStream(out).use { tin.copyTo(it) }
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

echo "==> kotlinc …"
if [ -x "§{DEVTOOLS}/kotlin-compiler/bin/kotlinc" ]; then
  "§{DEVTOOLS}/kotlin-compiler/bin/kotlinc" \
    -jvm-target 17 \
    -classpath "§{CP}" \
    -d "§{WORKDIR}/classes" \
    §{PLUGIN_OPTS} \
    §{SOURCES}
elif [ -f "§{DEVTOOLS}/kotlin-compiler/lib/kotlin-compiler.jar" ]; then
  java -cp "§{DEVTOOLS}/kotlin-compiler/lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
    -jvm-target 17 \
    -classpath "§{CP}" \
    -d "§{WORKDIR}/classes" \
    §{PLUGIN_OPTS} \
    §{SOURCES}
else
  echo "ERROR: kotlin-compiler tidak lengkap"
  exit 1
fi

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