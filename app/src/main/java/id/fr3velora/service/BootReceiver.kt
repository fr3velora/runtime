package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = try {
                    SettingsRepo(context).flow.first()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    ErrorBus.report(Src.SYSTEM, "Gagal membaca pengaturan saat boot: ${e.message ?: e.javaClass.simpleName}", force = true, throwable = e)
                    return@launch
                }
                if (settings.autoStart && settings.token.isBlank()) {

                    HostState.tunnel.value = TunnelStatus.NO_TOKEN
                    LogBus.log(Src.TUNNEL, "Token tunnel belum diisi, Host tidak dijalankan saat boot", true)
                } else if (settings.autoStart) {
                    try {
                        HostService.start(context.applicationContext)
                    } catch (e: Exception) {
                        ErrorBus.report(Src.SYSTEM, "Gagal memulai Host saat boot: ${e.message ?: e.javaClass.simpleName}", force = true, throwable = e)
                    }
                }
                val command = settings.startupCommand.trim()
                if (command.isNotEmpty()) {
                    if (!TermService.startAutoRun(context.applicationContext, command, settings.startupDirectory)) {
                        TerminalRecoveryNotifier.show(
                            context,
                            autoStartFailed = true,
                            failureDetail = "Android tidak berhasil memulai layanan auto-start. Buka Terminal dan jalankan atau periksa perintah secara manual.",
                        )
                    }
                } else if (hasSavedTerminalSessions(context)) {
                    TerminalRecoveryNotifier.show(context)
                }
                BackgroundWorkScheduler.schedulePeriodicCloudSync(context.applicationContext)
                id.fr3velora.service.PaymentNotificationListener.requestRebindIfNeeded(context.applicationContext)
                if (id.fr3velora.service.PaymentNotificationListener.hasPending(context.applicationContext)) {
                    BackgroundWorkScheduler.enqueuePaymentFlush(context.applicationContext)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                id.fr3velora.DiagnosticsLog.error("Fr3velora", "Gagal membaca pengaturan saat boot", e)
            } finally {
                pending.finish()
            }
        }
    }

    private fun hasSavedTerminalSessions(context: Context): Boolean {
        val index = File(context.filesDir, "term/index.txt")
        if (!index.isFile) return false
        return runCatching {
            index.readLines().any { row ->
                val fields = row.split('\t')
                fields.size >= 2 && fields[0].toIntOrNull() != null && fields[1].isNotBlank()
            }
        }.onFailure { id.fr3velora.DiagnosticsLog.error("Fr3velora", "Gagal membaca indeks sesi Terminal; menampilkan pemulihan", it) }
            .getOrDefault(true)
    }
}

internal object TerminalRecoveryNotifier {
    private const val CHANNEL = NotificationChannels.RECOVERY
    private const val NOTIFICATION_ID = 4
    private const val STATE_PREFS = "notification_state"
    private const val PENDING_KEY = "terminal_recovery_pending"
    const val EXTRA_RECOVER_TERMINAL = "id.fr3velora.RECOVER_TERMINAL"

    fun show(context: Context, autoStartFailed: Boolean = false, failureDetail: String? = null): Boolean {
        val appContext = context.applicationContext
        try {
            val compat = NotificationManagerCompat.from(appContext)
            if (!compat.areNotificationsEnabled()) {
                Log.w("Fr3velora", "Notifikasi pemulihan tidak dikirim karena notifikasi aplikasi dimatikan")
                markPending(appContext)
                return false
            }
            NotificationChannels.ensure(appContext, CHANNEL)
            val manager = appContext.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) {
                    Log.w("Fr3velora", "Kanal pemulihan Terminal diblokir oleh pengguna")
                    markPending(appContext)
                    return false
                }
            }
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val open = PendingIntent.getActivity(
                appContext,
                NOTIFICATION_ID,
                Intent(appContext, MainActivity::class.java)
                    .putExtra(EXTRA_RECOVER_TERMINAL, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                flags,
            )
            val title = if (autoStartFailed) "Auto-start Terminal gagal" else "Terminal perlu dimulai kembali"
            val shortText = if (autoStartFailed) {
                "Perintah Terminal saat boot tidak berhasil dijalankan. Ketuk untuk memeriksa."
            } else {
                "Perangkat restart saat Terminal aktif. Ketuk untuk membuka sesi tersimpan."
            }
            val detail = when {
                failureDetail != null -> failureDetail
                autoStartFailed -> "Layanan atau perintah auto-start tidak berhasil dijalankan. Buka Terminal untuk memeriksa pengaturan dan jalankan perintah secara manual."
                else -> "Tab dan shell terminal yang tersimpan dapat dibuka kembali, tetapi proses dan perintah yang berjalan sebelum perangkat mati atau restart tidak dapat dipulihkan. Jalankan kembali perintah yang diperlukan secara manual."
            }
            val collapsed = PopupNotificationStyle.collapsedView(appContext, title, shortText)
            val headsUp = PopupNotificationStyle.headsUpView(appContext, title, shortText)
            val notification = NotificationCompat.Builder(appContext, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(title)
                .setContentText(shortText)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(collapsed)
                .setCustomBigContentView(PopupNotificationStyle.expandedView(appContext, title, detail))
                .setCustomHeadsUpContentView(headsUp)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            compat.notify(NOTIFICATION_ID, notification)
            appContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).edit().remove(PENDING_KEY).commit()
            Log.i("Fr3velora", "Notifikasi pemulihan Terminal berhasil dikirim")
            return true
        } catch (e: Exception) {
            markPending(appContext)
            id.fr3velora.DiagnosticsLog.error("Fr3velora", "Gagal membangun atau mengirim notifikasi pemulihan Terminal", e)
            return false
        }
    }

    fun consumePending(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
        synchronized(prefs) {
            if (!prefs.getBoolean(PENDING_KEY, false)) return false
            prefs.edit().remove(PENDING_KEY).commit()
            return true
        }
    }

    private fun markPending(context: Context) {
        context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).edit().putBoolean(PENDING_KEY, true).commit()
    }
}
