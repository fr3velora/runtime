package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import android.os.Build


internal object NotificationChannels {
    const val GROUP_APP = "fr3velora_group_app"
    const val GROUP_HOST = "fr3velora_group_host"
    const val GROUP_TERMINAL = "fr3velora_group_terminal"
    const val GROUP_NETWORK = "fr3velora_group_network"
    const val GROUP_PAYMENTS = "fr3velora_group_payments"

    const val ERRORS = "fr3velora_errors_v2"
    const val WELCOME = "fr3velora_welcome_v3"
    const val HOST = "fr3velora_host_status_v2"
    const val TERMINAL = "fr3velora_terminal_sessions_v2"
    const val THERMAL = "fr3velora_terminal_thermal_v2"
    const val RECOVERY = "fr3velora_terminal_recovery_v2"
    const val NETWORK = "fr3velora_network_status_v1"
    const val PAYMENT_MATCHED = "fr3velora_payment_matched_v1"
    const val BACKGROUND_WORK = "fr3velora_background_work_v1"

    private data class ChannelSpec(
        val id: String,
        val name: String,
        val description: String,
        val importance: Int,
        val group: String,
        val legacyIds: List<String> = emptyList(),
        val vibration: Boolean = false,
    )

    private val specs = listOf(
        ChannelSpec(
            ERRORS,
            "Error aplikasi",
            "Error dari server, tunnel, dan sistem Fr3velora.",
            NotificationManager.IMPORTANCE_HIGH,
            GROUP_APP,
            legacyIds = listOf("errors"),
            vibration = true,
        ),
        ChannelSpec(
            WELCOME,
            "Sambutan",
            "Sapaan dan informasi umum dari Fr3velora.",
            NotificationManager.IMPORTANCE_HIGH,
            GROUP_APP,
            legacyIds = listOf("fr3velora_popup_v2"),
        ),
        ChannelSpec(
            HOST,
            "Server & tunnel",
            "Status layanan server web dan tunnel yang berjalan di latar belakang.",
            NotificationManager.IMPORTANCE_LOW,
            GROUP_HOST,
            legacyIds = listOf("webhost"),
        ),
        ChannelSpec(
            TERMINAL,
            "Sesi Terminal",
            "Status sesi Terminal yang tetap berjalan di latar belakang.",
            NotificationManager.IMPORTANCE_LOW,
            GROUP_TERMINAL,
            legacyIds = listOf("terminal"),
        ),
        ChannelSpec(
            THERMAL,
            "Peringatan suhu",
            "Peringatan saat perangkat terlalu panas ketika sesi Terminal aktif.",
            NotificationManager.IMPORTANCE_HIGH,
            GROUP_TERMINAL,
            legacyIds = listOf("terminal_thermal"),
            vibration = true,
        ),
        ChannelSpec(
            RECOVERY,
            "Pemulihan Terminal",
            "Informasi untuk membuka kembali Terminal setelah perangkat restart atau auto-start gagal.",
            NotificationManager.IMPORTANCE_HIGH,
            GROUP_TERMINAL,
            legacyIds = listOf("terminal_recovery"),
            vibration = true,
        ),
        ChannelSpec(
            NETWORK,
            "Koneksi jaringan",
            "Pemberitahuan saat koneksi internet terputus dan pulih kembali.",
            NotificationManager.IMPORTANCE_HIGH,
            GROUP_NETWORK,
            vibration = true,
        ),
        ChannelSpec(
            PAYMENT_MATCHED,
            "Pembayaran & info server",
            "Pemberitahuan transaksi pembayaran dan informasi server web.",
            NotificationManager.IMPORTANCE_HIGH,
            GROUP_PAYMENTS,
            vibration = true,
        ),
        ChannelSpec(
            BACKGROUND_WORK,
            "Pekerjaan latar belakang",
            "Status proses build APK, sinkronisasi cloud, dan penyiapan runtime.",
            NotificationManager.IMPORTANCE_LOW,
            GROUP_APP,
        ),
    )


    fun ensureGroups(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return
        createGroups(manager)
        val usedLegacyChannels = specs.filter { spec ->
            spec.legacyIds.any { manager.getNotificationChannel(it) != null }
        }.map { it.id }.toSet()
        createChannels(manager, usedLegacyChannels)
    }


    fun ensure(context: Context, vararg channelIds: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return
        createGroups(manager)
        val requested = channelIds.toSet()
        val selected = specs.filter { spec ->
            spec.id in requested || spec.legacyIds.any { manager.getNotificationChannel(it) != null }
        }.map { it.id }.toSet()
        createChannels(manager, selected)
    }

    private fun createGroups(manager: NotificationManager) {
        manager.createNotificationChannelGroups(
            listOf(
                NotificationChannelGroup(GROUP_APP, "Umum & error"),
                NotificationChannelGroup(GROUP_HOST, "Server & tunnel"),
                NotificationChannelGroup(GROUP_TERMINAL, "Terminal"),
                NotificationChannelGroup(GROUP_NETWORK, "Jaringan"),
                NotificationChannelGroup(GROUP_PAYMENTS, "Pembayaran"),
            ),
        )
    }

    private fun createChannels(manager: NotificationManager, selectedIds: Set<String>) {
        val selected = specs.filter { it.id in selectedIds }
        for (spec in selected) {
            val existing = manager.getNotificationChannel(spec.id)
            val legacy = spec.legacyIds.mapNotNull { manager.getNotificationChannel(it) }.firstOrNull()
            val channel = NotificationChannel(
                spec.id,
                spec.name,
                existing?.importance ?: legacy?.importance ?: spec.importance,
            ).apply {
                description = spec.description
                setGroup(spec.group)
                enableVibration(legacy?.shouldVibrate() ?: spec.vibration)
                if (legacy != null) {
                    setSound(legacy.sound, legacy.audioAttributes)
                    legacy.vibrationPattern?.let { setVibrationPattern(it) }
                    enableLights(legacy.shouldShowLights())
                    setLightColor(legacy.lightColor)
                    setShowBadge(legacy.canShowBadge())
                }
            }
            manager.createNotificationChannel(channel)
        }


        selected.flatMap { it.legacyIds }.distinct().forEach(manager::deleteNotificationChannel)
    }
}
