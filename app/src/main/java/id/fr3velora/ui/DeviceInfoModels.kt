package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

internal data class LiveReadout(
    val cpuPercent: Float?,
    val batteryPercent: Int?,
    val batteryTemperature: Float?,
    val charging: Boolean,
    val thermal: String,
    val heapUsed: Long,
    val heapLimit: Long,
    val uptimeMillis: Long,
    val device: String,
    val android: String,
    val architecture: String,
    val updatedAt: Long,
)

internal fun readCpuCounters(): Pair<Long, Long>? = runCatching {
    val row = File("/proc/stat").useLines { lines -> lines.firstOrNull { it.startsWith("cpu ") } }
        ?: return null
    val values = row.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
    if (values.size < 5) return null
    val total = values.take(8).sum()
    val idle = values[3] + values[4]
    total to idle
}.getOrNull()

internal suspend fun sampleCpuPercent(): Float? = withContext(Dispatchers.IO) {
    val first = readCpuCounters() ?: return@withContext null
    delay(260)
    val second = readCpuCounters() ?: return@withContext null
    val totalDelta = (second.first - first.first).coerceAtLeast(1L)
    val idleDelta = (second.second - first.second).coerceAtLeast(0L)
    ((totalDelta - idleDelta).coerceAtLeast(0L) * 100f / totalDelta).coerceIn(0f, 100f)
}

internal fun readLiveReadout(context: android.content.Context, cpu: Float?): LiveReadout {
    val battery = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val percent = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else null
    val rawTemperature = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
    val temperature = if (rawTemperature > 0) rawTemperature / 10f else null
    val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val power = context.getSystemService(PowerManager::class.java)
    val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching { power?.currentThermalStatus }.getOrNull()
    } else null
    val thermal = when (thermalStatus) {
        PowerManager.THERMAL_STATUS_NONE, PowerManager.THERMAL_STATUS_LIGHT -> "Normal"
        PowerManager.THERMAL_STATUS_MODERATE -> "Hangat"
        PowerManager.THERMAL_STATUS_SEVERE -> "Tinggi"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Kritis"
        PowerManager.THERMAL_STATUS_EMERGENCY, PowerManager.THERMAL_STATUS_SHUTDOWN -> "Darurat"
        else -> when {
            temperature == null -> "Tidak tersedia"
            temperature >= 42f -> "Panas"
            temperature >= 38f -> "Hangat"
            else -> "Normal"
        }
    }
    val runtime = Runtime.getRuntime()
    val heapUsed = runtime.totalMemory() - runtime.freeMemory()
    val heapLimit = runtime.maxMemory().coerceAtLeast(1L)
    return LiveReadout(
        cpuPercent = cpu,
        batteryPercent = percent,
        batteryTemperature = temperature,
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
        thermal = thermal,
        heapUsed = heapUsed,
        heapLimit = heapLimit,
        uptimeMillis = SystemClock.elapsedRealtime(),
        device = listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.distinct().joinToString(" "),
        android = Build.VERSION.RELEASE ?: "Tidak diketahui",
        architecture = Build.SUPPORTED_ABIS.firstOrNull() ?: "Tidak diketahui",
        updatedAt = System.currentTimeMillis(),
    )
}
