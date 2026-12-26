package id.fr3velora

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Memindai folder proyek mentah (belum di-build) dan membandingkannya
 * dengan konfigurasi host (Kotlin, Compose, JDK, minSdk, dll.).
 */
data class ProjectReport(
    val hasKotlinSources: Boolean,
    val kotlinFileCount: Int,
    val hasPluginModule: Boolean,
    val hasAndroidManifest: Boolean,
    val hasGradle: Boolean,
    val detectedKotlinVersion: String?,
    val detectedComposeBom: String?,
    val detectedAgp: String?,
    val detectedMinSdk: Int?,
    val detectedCompileSdk: Int?,
    val detectedJvmTarget: String?,
    val issues: List<String>,
    val warnings: List<String>,
    val adjustments: List<String>,
) {
    val ok: Boolean get() = issues.isEmpty()
}

object ProjectInspector {

    /** Versi yang dipakai host — harus selaras dengan build.gradle.kts. */
    const val HOST_KOTLIN = "2.0.21"
    const val HOST_COMPOSE_BOM = "2024.10.01"
    const val HOST_AGP = "8.7.3"
    const val HOST_JVM = "17"
    const val HOST_MIN_SDK = 26
    const val HOST_COMPILE_SDK = 35

    suspend fun inspectTree(ctx: Context, treeUri: Uri): ProjectReport = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(ctx, treeUri)
            ?: return@withContext emptyFail("Folder tidak bisa dibuka")
        inspectDoc(ctx, root)
    }

    suspend fun inspectLocal(projectDir: File): ProjectReport = withContext(Dispatchers.IO) {
        if (!projectDir.isDirectory) return@withContext emptyFail("Project dir tidak ada")
        var kt = 0
        var hasPlugin = false
        var hasManifest = false
        var hasGradle = false
        val texts = mutableMapOf<String, String>()

        fun walk(f: File, depth: Int = 0) {
            if (depth > 8) return
            val name = f.name
            if (name in listOf("build", ".gradle", ".idea", ".git", "node_modules")) return
            if (f.isDirectory) {
                if (name == "plugin") hasPlugin = true
                f.listFiles()?.forEach { walk(it, depth + 1) }
            } else {
                when {
                    name.endsWith(".kt") -> kt++
                    name == "AndroidManifest.xml" -> hasManifest = true
                    name.endsWith(".gradle.kts") || name.endsWith(".gradle") -> {
                        hasGradle = true
                        if (f.length() < 200_000) runCatching { texts[name] = f.readText() }
                    }
                    name == "gradle.properties" || name == "libs.versions.toml" -> {
                        if (f.length() < 100_000) runCatching { texts[name] = f.readText() }
                    }
                }
            }
        }
        walk(projectDir)
        buildReport(kt, hasPlugin, hasManifest, hasGradle, texts)
    }

    private fun inspectDoc(ctx: Context, root: DocumentFile): ProjectReport {
        var kt = 0
        var hasPlugin = false
        var hasManifest = false
        var hasGradle = false
        val texts = mutableMapOf<String, String>()

        fun walk(doc: DocumentFile, depth: Int = 0) {
            if (depth > 8) return
            val name = doc.name ?: return
            if (name.startsWith(".") || name in listOf("build", ".gradle", ".idea", "node_modules")) return
            if (doc.isDirectory) {
                if (name == "plugin") hasPlugin = true
                doc.listFiles().forEach { walk(it, depth + 1) }
            } else {
                when {
                    name.endsWith(".kt") -> kt++
                    name == "AndroidManifest.xml" -> hasManifest = true
                    name.endsWith(".gradle.kts") || name.endsWith(".gradle") ||
                        name == "gradle.properties" || name == "libs.versions.toml" -> {
                        hasGradle = hasGradle || name.contains("gradle")
                        if (doc.length() in 1..200_000) {
                            runCatching {
                                ctx.contentResolver.openInputStream(doc.uri)?.use {
                                    texts[name] = it.readBytes().toString(Charsets.UTF_8)
                                }
                            }
                        }
                    }
                }
            }
        }
        walk(root)
        return buildReport(kt, hasPlugin, hasManifest, hasGradle, texts)
    }

    private fun buildReport(
        kt: Int,
        hasPlugin: Boolean,
        hasManifest: Boolean,
        hasGradle: Boolean,
        texts: Map<String, String>,
    ): ProjectReport {
        val blob = texts.values.joinToString("\n")
        val kotlinVer = regexGroup(
            blob,
            Regex("""kotlin(?:\.android)?["']?\s*version\s*["']([0-9.]+)["']"""),
            Regex("""id\(["']org\.jetbrains\.kotlin\.android["']\)\s+version\s+["']([0-9.]+)["']"""),
            Regex("""kotlin\s*=\s*"([0-9.]+)""""),
        )
        val composeBom = regexGroup(
            blob,
            Regex("""compose(?:-bom|:compose-bom)\s*:\s*["']?([0-9.]+)"""),
            Regex("""composeBom\s*=\s*"([0-9.]+)""""),
            Regex("""androidx\.compose:compose-bom:([0-9.]+)"""),
        )
        val agp = regexGroup(
            blob,
            Regex("""com\.android\.(?:application|library)["']?\s*version\s*["']([0-9.]+)["']"""),
            Regex("""agp\s*=\s*"([0-9.]+)""""),
        )
        val minSdk = regexGroup(blob, Regex("""minSdk(?:\s*=\s*|\s+)(\d+)"""))?.toIntOrNull()
        val compileSdk = regexGroup(blob, Regex("""compileSdk(?:\s*=\s*|\s+)(\d+)"""))?.toIntOrNull()
        val jvm = regexGroup(
            blob,
            Regex("""jvmTarget\s*=\s*"(\d+)""""),
            Regex("""JavaVersion\.VERSION_(\d+)"""),
        )

        val issues = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val adjustments = mutableListOf<String>()

        if (kt == 0) issues += "Tidak ada file .kt di proyek"
        if (!hasPlugin && kt > 0) warnings += "Modul plugin/ tidak terdeteksi — compile akan mencari semua .kt"

        if (kotlinVer != null && kotlinVer != HOST_KOTLIN) {
            warnings += "Kotlin proyek $kotlinVer ≠ host $HOST_KOTLIN"
            adjustments += "Compile memakai Kotlin host $HOST_KOTLIN (dev pack)"
        }
        if (composeBom != null && composeBom != HOST_COMPOSE_BOM) {
            warnings += "Compose BOM proyek $composeBom ≠ host $HOST_COMPOSE_BOM"
            adjustments += "Classpath Compose mengikuti host / dev pack"
        }
        if (jvm != null && jvm != HOST_JVM) {
            warnings += "JVM target proyek $jvm ≠ host $HOST_JVM"
            adjustments += "kotlinc -jvm-target $HOST_JVM"
        }
        if (minSdk != null && minSdk > HOST_MIN_SDK) {
            warnings += "minSdk proyek $minSdk > host $HOST_MIN_SDK — plugin mungkin butuh host lebih baru"
        }
        if (compileSdk != null && compileSdk > HOST_COMPILE_SDK) {
            warnings += "compileSdk proyek $compileSdk > host $HOST_COMPILE_SDK"
        }
        if (agp != null && agp != HOST_AGP) {
            warnings += "AGP proyek $agp (host $HOST_AGP) — tidak dipakai di on-device compile"
        }

        // On-device build APK penuh butuh Gradle+SDK; kita tandai jelas
        if (hasGradle) {
            adjustments += "Build on-device menghasilkan plugin.dex + laporan; APK penuh butuh CI/PC bila Gradle penuh diperlukan"
        }

        return ProjectReport(
            hasKotlinSources = kt > 0,
            kotlinFileCount = kt,
            hasPluginModule = hasPlugin,
            hasAndroidManifest = hasManifest,
            hasGradle = hasGradle,
            detectedKotlinVersion = kotlinVer,
            detectedComposeBom = composeBom,
            detectedAgp = agp,
            detectedMinSdk = minSdk,
            detectedCompileSdk = compileSdk,
            detectedJvmTarget = jvm,
            issues = issues,
            warnings = warnings,
            adjustments = adjustments,
        )
    }

    private fun regexGroup(text: String, vararg patterns: Regex): String? {
        for (p in patterns) {
            val m = p.find(text) ?: continue
            return m.groupValues.getOrNull(1)
        }
        return null
    }

    private fun emptyFail(msg: String) = ProjectReport(
        hasKotlinSources = false,
        kotlinFileCount = 0,
        hasPluginModule = false,
        hasAndroidManifest = false,
        hasGradle = false,
        detectedKotlinVersion = null,
        detectedComposeBom = null,
        detectedAgp = null,
        detectedMinSdk = null,
        detectedCompileSdk = null,
        detectedJvmTarget = null,
        issues = listOf(msg),
        warnings = emptyList(),
        adjustments = emptyList(),
    )
}
