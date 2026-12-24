package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class HostService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var tunnel: TunnelManager
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var startJob: Job? = null
    private var notifJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensure(this, CHANNEL)
        tunnel = TunnelManager(applicationContext, scope)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        enterForeground(notification("Menyiapkan…"))

        startJob?.cancel()
        startJob = scope.launch {
            try {
                begin()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogBus.log(Src.SYSTEM, "Layanan Host gagal: ${e.message ?: e.javaClass.simpleName}", true, e)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private suspend fun begin() {
        halt()
        val s = SettingsRepo(applicationContext).flow.first()

        if (s.token.isBlank()) {

            HostState.tunnel.value = TunnelStatus.NO_TOKEN
            HostState.serviceActive.value = false
            LogBus.log(Src.TUNNEL, "Token tunnel belum diisi, tunnel tidak disambungkan", true)

            stopSelf()
            return
        }

        acquireLocks()
        HostState.serviceActive.value = true
        tunnel.start(s.token)
        watchNotification()
    }

    private fun halt() {
        tunnel.stop()
    }

    override fun onDestroy() {
        startJob?.cancel()
        notifJob?.cancel()
        halt()
        releaseLocks()
        HostState.serviceActive.value = false
        HostState.connectedSince.value = null
        LogBus.log(Src.SYSTEM, "Layanan dihentikan")
        scope.cancel()
        super.onDestroy()
    }

    private fun watchNotification() {
        notifJob?.cancel()
        notifJob = scope.launch {
            HostState.tunnel.collect { t ->
                HostState.connectedSince.value =
                    if (t == TunnelStatus.CONNECTED) HostState.connectedSince.value ?: System.currentTimeMillis() else null
                val text = "Tunnel: " + t.label
                try {
                    getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(text))
                } catch (e: Exception) {
                    id.fr3velora.DiagnosticsLog.error("HostService", "Gagal memperbarui notifikasi status Host", e)
                }
            }
        }
    }

    private fun notification(text: String): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_HOME, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            flags,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, HostService::class.java).setAction(ACTION_STOP), flags,
        )
        val title = "Fr3velora"
        val collapsed = PopupNotificationStyle.collapsedView(this, title, text)
        val headsUp = PopupNotificationStyle.headsUpView(this, title, text)
        val expanded = PopupNotificationStyle.expandedView(this, title, text)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsed)
            .setCustomBigContentView(expanded)
            .setCustomHeadsUpContentView(headsUp)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun enterForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        if (wake == null) {
            wake = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fr3velora:server")
                .apply { setReferenceCounted(false); acquire() }
        }
        if (wifi == null) {
            wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "fr3velora:wifi")
                ?.apply { setReferenceCounted(false); acquire() }
        }
    }

    private fun releaseLocks() {
        wake?.takeIf { it.isHeld }?.release()
        wake = null
        wifi?.takeIf { it.isHeld }?.release()
        wifi = null
    }

    companion object {
        const val ACTION_START = "id.fr3velora.START"
        const val ACTION_STOP = "id.fr3velora.STOP"
        private const val CHANNEL = NotificationChannels.HOST
        private const val NOTIF_ID = 1

        fun start(ctx: Context) {
            ContextCompat.startForegroundService(
                ctx.applicationContext,
                Intent(ctx.applicationContext, HostService::class.java).setAction(ACTION_START),
            )
        }


        fun stop(ctx: Context) {
            val app = ctx.applicationContext
            try {
                app.startService(Intent(app, HostService::class.java).setAction(ACTION_STOP))
            } catch (_: Exception) {
                app.stopService(Intent(app, HostService::class.java))
            }
        }
    }
}
