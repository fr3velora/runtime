package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class Src(val tag: String) {
    SERVER("SRV"),
    TUNNEL("TUN"),
    SYSTEM("SYS"),
}

data class LogLine(
    val id: Long,
    val time: String,
    val src: Src,
    val isError: Boolean,
    val text: String,
)

object LogBus {
    private const val MAX = 1000
    private val fmt = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val _lines = MutableStateFlow<List<LogLine>>(emptyList())
    val lines: StateFlow<List<LogLine>> = _lines.asStateFlow()
    private var seq = 0L

    @Synchronized
    private fun nextId(): Long = seq++

    fun log(src: Src, text: String, error: Boolean = false, throwable: Throwable? = null) {
        val line = LogLine(nextId(), LocalTime.now().format(fmt), src, error, text.take(500))
        _lines.update { (it + line).takeLast(MAX) }
        if (error) ErrorBus.report(src, text, throwable = throwable)
    }

    fun clear() {
        _lines.value = emptyList()
    }
}
