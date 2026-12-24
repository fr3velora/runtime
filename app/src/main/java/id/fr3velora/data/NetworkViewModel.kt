package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.app.Application
import android.net.TrafficStats
import android.os.SystemClock
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

class NetViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext

    private val _conn = MutableStateFlow(ConnInfo())
    val conn: StateFlow<ConnInfo> = _conn.asStateFlow()

    private val _device = MutableStateFlow(DeviceInfo())
    val device: StateFlow<DeviceInfo> = _device.asStateFlow()

    private val _rx = MutableStateFlow<List<Float>>(emptyList())
    val rx: StateFlow<List<Float>> = _rx.asStateFlow()

    private val _tx = MutableStateFlow<List<Float>>(emptyList())
    val tx: StateFlow<List<Float>> = _tx.asStateFlow()

    private val _speed = MutableStateFlow(SpeedState())
    val speed: StateFlow<SpeedState> = _speed.asStateFlow()

    private var sampler: Job? = null
    private var testJob: Job? = null

    fun startSampling() {
        if (sampler?.isActive == true) return
        sampler = viewModelScope.launch(Dispatchers.IO) {
            _conn.value = readConn(ctx)
            _device.value = readDevice(ctx)
            var lastRx = TrafficStats.getTotalRxBytes()
            var lastTx = TrafficStats.getTotalTxBytes()
            var lastT = SystemClock.elapsedRealtime()
            var tick = 0
            while (isActive) {
                delay(1000)
                val now = SystemClock.elapsedRealtime()
                val r = TrafficStats.getTotalRxBytes()
                val t = TrafficStats.getTotalTxBytes()
                val dt = max(0.2f, (now - lastT) / 1000f)
                if (lastRx >= 0 && r >= 0) _rx.value = (_rx.value + max(0f, (r - lastRx) / dt)).takeLast(40)
                if (lastTx >= 0 && t >= 0) _tx.value = (_tx.value + max(0f, (t - lastTx) / dt)).takeLast(40)
                lastRx = r
                lastTx = t
                lastT = now
                tick++
                if (tick % 3 == 0) {
                    _conn.value = readConn(ctx)
                    _device.value = readDevice(ctx)
                }
            }
        }
    }

    fun stopSampling() {
        sampler?.cancel()
        sampler = null
    }

    fun runTest() {
        if (testJob?.isActive == true) return
        testJob = viewModelScope.launch {
            _speed.value = SpeedState(phase = Phase.PING)
            try {
                val meta = fetchMeta()
                _speed.value = _speed.value.copy(
                    ip = meta?.optString("clientIp").orEmpty(),
                    isp = meta?.optString("asOrganization").orEmpty(),
                    city = meta?.optString("city").orEmpty(),
                )

                val pings = measurePing()
                if (pings.isEmpty()) throw IOException("Tidak bisa menjangkau server tes. Cek koneksi internet.")
                val avg = pings.average().roundToInt()
                val jitter = if (pings.size > 1) pings.zipWithNext { a, b -> kotlin.math.abs(a - b) }.average().roundToInt() else 0
                _speed.value = _speed.value.copy(phase = Phase.DOWN, pingMs = avg, jitterMs = jitter, live = 0f)

                val down = measureDown { v -> _speed.value = _speed.value.copy(live = v) }
                _speed.value = _speed.value.copy(phase = Phase.UP, downMbps = down, live = 0f)

                val up = measureUp { v -> _speed.value = _speed.value.copy(live = v) }
                _speed.value = _speed.value.copy(phase = Phase.DONE, upMbps = up, live = up)

                LogBus.log(
                    Src.SYSTEM,
                    "Tes kecepatan: unduh ${"%.1f".format(down)} Mbps, unggah ${"%.1f".format(up)} Mbps, ping $avg ms",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                _speed.value = _speed.value.copy(phase = Phase.ERROR, live = 0f, error = msg)
                LogBus.log(Src.SYSTEM, "Tes kecepatan gagal: $msg", true)
            }
        }
    }
}

internal fun fmtRate(bytesPerSec: Float): String = when {
    bytesPerSec >= 1_048_576f -> "%.1f MB/s".format(bytesPerSec / 1_048_576f)
    bytesPerSec >= 1024f -> "%.0f KB/s".format(bytesPerSec / 1024f)
    else -> "%.0f B/s".format(bytesPerSec)
}

internal fun fmtMbps(v: Float): String = if (v < 0f) "—" else if (v >= 100f) "%.0f".format(v) else "%.1f".format(v)

internal fun signalLabel(dbm: Int): Pair<String, Color> = when {
    dbm == 0 -> "—" to Text3
    dbm >= -55 -> "Sangat kuat" to Success
    dbm >= -67 -> "Kuat" to Success
    dbm >= -80 -> "Sedang" to Warning
    else -> "Lemah" to Danger
}

internal fun rating(down: Float): Pair<String, Color> = when {
    down >= 100f -> "SANGAT CEPAT" to Success
    down >= 30f -> "CEPAT" to Success
    down >= 10f -> "CUKUP" to Warning
    else -> "LAMBAT" to Danger
}
