package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue


data class SiteInfo(
    val systemRoot: Boolean = false,
    val files: Int = 0,
    val bytes: Long = 0L,
    val stacks: List<Stack> = emptyList(),
    val hints: List<String> = emptyList(),
)

data class SiteEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val children: Int,
    val modified: Long,
)

data class FilePreview(
    val path: String,
    val name: String,
    val size: Long,
    val text: String?,
    val truncated: Boolean,
    val crlf: Boolean,
) {
    val binary: Boolean get() = text == null
    val editable: Boolean get() = text != null && !truncated
}

enum class Stack(val title: String) {
    NODE("Node.js"),
    PHP("PHP"),
    PYTHON("Python"),
    STATIC("Static"),
}

internal fun isArchiveName(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".zip") || lower.endsWith(".tar") || lower.endsWith(".tar.gz") ||
        lower.endsWith(".tgz") || lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") ||
        lower.endsWith(".tar.xz") || lower.endsWith(".txz") || lower.endsWith(".gz")
}

internal fun archiveStem(name: String): String {
    val lower = name.lowercase()
    val suffix = listOf(".tar.gz", ".tar.bz2", ".tar.xz", ".tbz2", ".tgz", ".txz", ".zip", ".tar", ".gz")
        .firstOrNull { lower.endsWith(it) }
    return if (suffix == null) name.substringBeforeLast('.', name) else name.dropLast(suffix.length)
}
