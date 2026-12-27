package id.fr3velora

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs

internal enum class DeviceCompatLevel(val label: String) {
    READY("AMAN & KOMPATIBEL"),
    CAUTION("PERLU PERHATIAN"),
    INCOMPATIBLE("TIDAK SESUAI"),
}

internal enum class SpecAlertSeverity {
    WARNING,
    CRITICAL,
}

internal data class DeviceSpecAlert(
    val severity: SpecAlertSeverity,
    val title: String,
    val detail: String,
)

internal data class StudioDeviceHealth(
    val deviceName: String,
    val androidVersion: String,
    val sdkInt: Int,
    val primaryAbi: String,
    val isArm64: Boolean,
    val cpuCores: Int,
    val totalRamBytes: Long,
    val availRamBytes: Long,
    val freeStorageBytes: Long,
    val batteryPercent: Int?,
    val batteryTempC: Float?,
    val thermal: String,
    val charging: Boolean,
    val level: DeviceCompatLevel,
    val alerts: List<DeviceSpecAlert>,
)

internal object StudioDeviceChecker {
    private const val MIN_RAM_COMPAT_BYTES = 2_500L * 1024L * 1024L
    private const val RECOMMENDED_RAM_BYTES = 4_000L * 1024L * 1024L
    private const val MIN_AVAIL_RAM_BYTES = 900L * 1024L * 1024L
    private const val MIN_STORAGE_CRITICAL_BYTES = 800L * 1024L * 1024L
    private const val RECOMMENDED_STORAGE_BYTES = 1_800L * 1024L * 1024L

    fun inspect(context: Context): StudioDeviceHealth {
        val readout = readLiveReadout(context, null)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        if (am != null) {
            am.getMemoryInfo(memInfo)
        }
        val totalRam = memInfo.totalMem.coerceAtLeast(0L)
        val availRam = memInfo.availMem.coerceAtLeast(0L)

        val stat = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
        val freeStorage = stat?.availableBytes ?: 0L

        val abis = Build.SUPPORTED_ABIS.toList()
        val primaryAbi = abis.firstOrNull() ?: "Tidak diketahui"
        val isArm64 = abis.any { it.equals("arm64-v8a", ignoreCase = true) }
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val alerts = mutableListOf<DeviceSpecAlert>()

        if (!isArm64) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.CRITICAL,
                title = "Arsitektur CPU tidak kompatibel ($primaryAbi)",
                detail = "Build APK & toolchain lokal membutuhkan perangkat 64-bit ARM (arm64-v8a).",
            )
        }

        if (totalRam in 1L until MIN_RAM_COMPAT_BYTES) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.CRITICAL,
                title = "RAM total terlalu kecil (${formatBytes(totalRam)})",
                detail = "Kompilasi Gradle & JDK 17 berisiko gagal atau membuat HP sangat lambat/panas (disarankan ≥ 4 GB).",
            )
        } else if (totalRam in MIN_RAM_COMPAT_BYTES until RECOMMENDED_RAM_BYTES) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.WARNING,
                title = "RAM pas-pasan (${formatBytes(totalRam)})",
                detail = "Tutup aplikasi lain sebelum Build APK agar HP tidak macet atau panas.",
            )
        } else if (availRam in 1L until MIN_AVAIL_RAM_BYTES) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.WARNING,
                title = "RAM bebas rendah (${formatBytes(availRam)})",
                detail = "Sisa memori aktif tipis. Bersihkan aplikasi latar belakang sebelum build.",
            )
        }

        if (cpuCores < 4) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.WARNING,
                title = "Jumlah core CPU terbatas ($cpuCores core)",
                detail = "Proses build APK dan preview dex akan berjalan lebih lambat.",
            )
        }

        val temp = readout.batteryTempCCompat()
        val thermal = readout.thermal
        if (thermal in listOf("Tinggi", "Kritis", "Darurat", "Panas") || (temp != null && temp >= 41f)) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.CRITICAL,
                title = "Suhu HP tinggi (${temp?.let { "%.1f°C".format(it) } ?: thermal})",
                detail = "Jangan paksakan Build APK sekarang karena HP berisiko overheat. Diamkan sejenak hingga suhu turun.",
            )
        } else if (thermal == "Hangat" || (temp != null && temp >= 38f)) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.WARNING,
                title = "Suhu HP mulai hangat (${temp?.let { "%.1f°C".format(it) } ?: thermal})",
                detail = "Build APK cukup berat bagi CPU; pantau suhu agar HP tidak cepat panas.",
            )
        }

        if (freeStorage in 1L until MIN_STORAGE_CRITICAL_BYTES) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.CRITICAL,
                title = "Penyimpanan hampir penuh (${formatBytes(freeStorage)})",
                detail = "Toolchain Android SDK & output APK membutuhkan ruang kosong minimal ~1.5 GB.",
            )
        } else if (freeStorage in MIN_STORAGE_CRITICAL_BYTES until RECOMMENDED_STORAGE_BYTES) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.WARNING,
                title = "Penyimpanan terbatas (${formatBytes(freeStorage)})",
                detail = "Disarankan menyisakan minimal 1.8 GB ruang kosong untuk cache Gradle & APK.",
            )
        }

        val batt = readout.batteryPercent
        if (batt != null && batt < 20 && !readout.charging) {
            alerts += DeviceSpecAlert(
                severity = SpecAlertSeverity.WARNING,
                title = "Baterai lemah ($batt%)",
                detail = "Build APK memakan daya tinggi. Sebaiknya isi daya terlebih dahulu.",
            )
        }

        val level = when {
            alerts.any { it.severity == SpecAlertSeverity.CRITICAL } -> DeviceCompatLevel.INCOMPATIBLE
            alerts.isNotEmpty() -> DeviceCompatLevel.CAUTION
            else -> DeviceCompatLevel.READY
        }

        return StudioDeviceHealth(
            deviceName = readout.device.ifBlank { "Perangkat Android" },
            androidVersion = readout.android,
            sdkInt = Build.VERSION.SDK_INT,
            primaryAbi = primaryAbi,
            isArm64 = isArm64,
            cpuCores = cpuCores,
            totalRamBytes = totalRam,
            availRamBytes = availRam,
            freeStorageBytes = freeStorage,
            batteryPercent = batt,
            batteryTempC = temp,
            thermal = thermal,
            charging = readout.charging,
            level = level,
            alerts = alerts,
        )
    }

    private fun LiveReadout.batteryTempCCompat(): Float? = batteryTemperature
}
