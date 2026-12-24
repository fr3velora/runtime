package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

data class ConnInfo(
    val online: Boolean = false,
    val type: String = "Tidak ada koneksi",
    val localIp: String = "—",
    val dns: String = "—",
    val linkMbps: Int = -1,
    val signalDbm: Int = 0,
    val bandLabel: String = "—",
    val downKbps: Int = 0,
    val upKbps: Int = 0,
    val metered: Boolean = false,
)

data class DeviceInfo(
    val name: String = "—",
    val android: String = "—",
    val hardware: String = "—",
    val abi: String = "—",
    val cores: Int = 0,
    val ramTotal: Long = 0,
    val ramFree: Long = 0,
    val storTotal: Long = 0,
    val storFree: Long = 0,
    val battPct: Int = -1,
    val battTemp: Float = 0f,
    val charging: Boolean = false,
    val screen: String = "—",
    val refresh: Int = 0,
    val uptime: String = "—",
)

enum class Phase(val label: String) {
    IDLE("SIAP"),
    PING("MENGUKUR PING"),
    DOWN("UNDUH"),
    UP("UNGGAH"),
    DONE("SELESAI"),
    ERROR("GAGAL"),
}

data class SpeedState(
    val phase: Phase = Phase.IDLE,
    val live: Float = 0f,
    val pingMs: Int = -1,
    val jitterMs: Int = -1,
    val downMbps: Float = -1f,
    val upMbps: Float = -1f,
    val ip: String = "",
    val isp: String = "",
    val city: String = "",
    val error: String? = null,
)
