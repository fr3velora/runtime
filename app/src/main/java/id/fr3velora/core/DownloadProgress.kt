package id.fr3velora

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** percent = -1 berarti server tidak memberi ukuran file. */
internal data class DownloadItem(val name: String, val percent: Int, val bytes: Long, val status: String = "Mengunduh")

/** Sumber tunggal untuk layar unduhan; dipanggil dari semua fungsi unduh. */
internal object DownloadProgress {
    private val _state = MutableStateFlow<DownloadItem?>(null)
    val state: StateFlow<DownloadItem?> = _state.asStateFlow()

    fun report(name: String, downloaded: Long, total: Long) {
        val percent = if (total > 0) (downloaded * 100 / total).toInt().coerceIn(0, 100) else -1
        val old = _state.value
        // Hindari memperbarui UI untuk setiap potongan data.
        if (old != null && old.name == name && old.status == "Mengunduh" &&
            old.percent == percent && (percent >= 0 || downloaded - old.bytes < 512 * 1024)
        ) return
        _state.value = DownloadItem(name, percent, downloaded, "Mengunduh")
    }

    fun retrying(name: String, downloaded: Long) {
        val old = _state.value
        val percent = old?.takeIf { it.name == name }?.percent ?: -1
        _state.value = DownloadItem(
            name = name,
            percent = percent,
            bytes = downloaded,
            status = "Koneksi terganggu — mencoba menyambung kembali. Progres tersimpan.",
        )
    }

    fun finish(name: String) {
        if (_state.value?.name == name) _state.value = null
    }
}
