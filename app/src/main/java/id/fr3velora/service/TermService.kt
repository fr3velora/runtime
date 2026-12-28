package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.nio.file.Paths

class TermService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var thermalJob: Job? = null
    private var autoRunJob: Job? = null
    private var cloudSyncJob: Job? = null
    private var wake: PowerManager.WakeLock? = null
    private var thermalWarningShown = false
    private var thermalLastAttemptAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensure(this, CHANNEL, THERMAL_CHANNEL)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_BOOT_RUN_COMMAND) {
            val command = intent.getStringExtra(EXTRA_BOOT_COMMAND).orEmpty().trim()
            val directory = intent.getStringExtra(EXTRA_BOOT_DIRECTORY).orEmpty().trim()
            if (command.isNotEmpty()) {
                enterForeground(notification(0))
                acquireWake()
                watchCloudSync()
                autoRunJob?.cancel()
                autoRunJob = scope.launch { runBootCommand(command, directory) }
                return START_STICKY
            }
        }
        TerminalManager.init(applicationContext)
        if (intent?.action == ACTION_CLOSE_ALL) {
            TerminalManager.closeAll()
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_CTRL_C) {
            TerminalManager.interruptAll()
            LogBus.log(Src.SYSTEM, "Ctrl+C dikirim ke sesi terminal aktif", true)
            return START_NOT_STICKY
        }
        enterForeground(notification(TerminalManager.sessions.value.size))
        acquireWake()
        watchCloudSync()
        watchTemperature()
        watchSessions()
        return START_STICKY
    }

    private suspend fun runBootCommand(command: String, directory: String) {
        try {
            val terminalInput = buildBootInput(command, directory)
            Distro.refresh(applicationContext)
            if (!Distro.isReady(applicationContext)) {

                getSystemService(NotificationManager::class.java)
                    .notify(NOTIF_ID, notificationMessage("Menyiapkan Linux…"))
                Distro.install(applicationContext)
            }
            val state = withTimeout(10 * 60_000L) {
                Distro.state.first { it is DistroState.Ready || it is DistroState.Failed }
            }
            if (state !is DistroState.Ready) error("Linux belum siap: ${(state as? DistroState.Failed)?.message ?: "gagal menyiapkan distro"}")

            getSystemService(NotificationManager::class.java)
                .notify(NOTIF_ID, notificationMessage("Menjalankan perintah auto-start…"))

            TerminalManager.init(applicationContext)
            val session = TerminalManager.create(name = "Auto-start", ensureService = true)
                ?: error("Sesi Terminal tidak dapat dibuat")
            session.startHeadless()
            withTimeout(60_000L) { session.hasOutput.first { it } }
            delay(300)
            session.write(terminalInput)
            postSessionNotification(TerminalManager.sessions.value.size)
            LogBus.log(Src.SYSTEM, "Perintah auto-start dijalankan di Terminal: ${command.take(180)}")
            watchTemperature()
            watchSessions()
        } catch (e: TimeoutCancellationException) {

            reportBootFailure("waktu tunggu habis", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reportBootFailure(e.message ?: e.javaClass.simpleName, e)
        }
    }

    private fun reportBootFailure(message: String, e: Exception) {
        LogBus.log(Src.SYSTEM, "Auto-start Terminal gagal: $message", true, e)
        TerminalRecoveryNotifier.show(
            applicationContext,
            autoStartFailed = true,
            failureDetail = "Auto-start Terminal gagal: $message. Buka Terminal untuk memeriksa pengaturan dan jalankan perintah secara manual.",
        )
        stopSelf()
    }

    private fun buildBootInput(command: String, directory: String): String {
        if (directory.isBlank()) return "$command\n"
        val projectRoot = Paths.get("/root").normalize()
        val requested = Paths.get(directory)
        val resolved = (if (requested.isAbsolute) requested else projectRoot.resolve(requested)).normalize()
        require(resolved.startsWith(projectRoot)) { "Folder kerja harus berada di dalam root Project (/root)" }
        val quotedDirectory = "'${resolved.toString().replace("'", "'\\''")}'"
        return "cd -- $quotedDirectory && $command\n"
    }

    private fun watchSessions() {
        job?.cancel()
        job = scope.launch {
            TerminalManager.sessions.collect { list ->
                if (list.isEmpty()) {
                    stopSelf()
                } else {
                    postSessionNotification(list.size)
                }
            }
        }
    }

    private fun watchCloudSync() {

        cloudSyncJob?.cancel()
        cloudSyncJob = null
    }

    override fun onDestroy() {
        job?.cancel()
        thermalJob?.cancel()
        autoRunJob?.cancel()
        cloudSyncJob?.cancel()
        getSystemService(NotificationManager::class.java).cancel(THERMAL_NOTIF_ID)
        wake?.takeIf { it.isHeld }?.release()
        wake = null
        scope.cancel()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun acquireWake() {
        if (wake != null) return
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fr3velora:terminal")
            .apply { setReferenceCounted(false); acquire() }
    }

    private fun notificationMessage(text: String): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(
            this, 10,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_TERMINAL, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            flags,
        )
        val title = "Terminal Fr3velora"
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun notification(count: Int): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_TERMINAL, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            flags,
        )
        val close = PendingIntent.getService(
            this, 11, Intent(this, TermService::class.java).setAction(ACTION_CLOSE_ALL), flags,
        )
        val title = "Terminal Fr3velora"
        val text = if (count == 0) "Menyiapkan perintah Terminal…" else "$count sesi aktif di background"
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
            .addAction(0, "Tutup semua", close)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun postSessionNotification(count: Int) {
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(count))
        } catch (e: Exception) {
            id.fr3velora.DiagnosticsLog.error("TermService", "Gagal memperbarui notifikasi sesi terminal", e)
        }
    }

    private fun watchTemperature() {
        thermalJob?.cancel()
        thermalJob = scope.launch {
            while (true) {
                val hot = TerminalManager.sessions.value.isNotEmpty() && isDeviceTooHot()
                val now = System.currentTimeMillis()
                if (hot && !thermalWarningShown && now - thermalLastAttemptAt >= 60_000L) {
                    thermalLastAttemptAt = now
                    if (!canShowThermalNotification()) {
                        ErrorBus.report(
                            Src.SYSTEM,
                            "Perangkat panas saat Terminal aktif, tetapi notifikasi suhu diblokir. Hentikan proses berat dan periksa suhu perangkat.",
                            force = true,
                        )
                        thermalWarningShown = true
                    } else {
                        try {
                            getSystemService(NotificationManager::class.java).notify(THERMAL_NOTIF_ID, thermalNotification())
                            thermalWarningShown = true
                            Log.i("TermService", "Peringatan suhu perangkat berhasil dikirim")
                        } catch (e: Exception) {
                            id.fr3velora.DiagnosticsLog.error("TermService", "Gagal mengirim peringatan suhu; akan dicoba kembali", e)
                        }
                    }
                } else if (!hot) {
                    if (thermalWarningShown) {
                        runCatching { getSystemService(NotificationManager::class.java).cancel(THERMAL_NOTIF_ID) }
                            .onFailure { Log.w("TermService", "Gagal menghapus peringatan suhu", it) }
                    }
                    thermalWarningShown = false
                    thermalLastAttemptAt = 0L
                }
                kotlinx.coroutines.delay(15_000)
            }
        }
    }

    private fun canShowThermalNotification(): Boolean {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = getSystemService(NotificationManager::class.java).getNotificationChannel(THERMAL_CHANNEL)
            if (channel == null || channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun isDeviceTooHot(): Boolean {
        val power = getSystemService(PowerManager::class.java)
        val severeThermalStatus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenthsC = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        return severeThermalStatus || tempTenthsC >= 450
    }

    private fun thermalNotification(): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(
            this,
            12,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_TERMINAL, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            flags,
        )
        val interrupt = PendingIntent.getService(
            this,
            13,
            Intent(this, TermService::class.java).setAction(ACTION_CTRL_C),
            flags,
        )
        val title = "Peringatan: perangkat panas"
        val shortText = "Suhu perangkat terdeteksi tinggi saat terminal aktif."
        val detail = "Suhu perangkat terdeteksi tinggi. Hentikan proses yang sedang berjalan di terminal untuk mengurangi beban, atau buka Fr3velora untuk memeriksa sesi."
        val collapsed = PopupNotificationStyle.collapsedView(this, title, shortText)
        val headsUp = PopupNotificationStyle.headsUpView(this, title, shortText)
        return NotificationCompat.Builder(this, THERMAL_CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsed)
            .setCustomBigContentView(PopupNotificationStyle.expandedView(this, title, detail))
            .setCustomHeadsUpContentView(headsUp)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(open)
            .addAction(0, "Kirim Ctrl+C", interrupt)
            .setAutoCancel(false)
            .build()
    }

    private fun enterForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    companion object {
        const val ACTION_CLOSE_ALL = "id.fr3velora.TERM_CLOSE_ALL"
        const val ACTION_CTRL_C = "id.fr3velora.TERM_CTRL_C"
        const val ACTION_BOOT_RUN_COMMAND = "id.fr3velora.TERM_BOOT_RUN_COMMAND"
        const val EXTRA_BOOT_COMMAND = "boot_command"
        const val EXTRA_BOOT_DIRECTORY = "boot_directory"
        private const val CHANNEL = NotificationChannels.TERMINAL
        private const val THERMAL_CHANNEL = NotificationChannels.THERMAL
        private const val NOTIF_ID = 2
        private const val THERMAL_NOTIF_ID = 3

        fun ensure(ctx: Context) {
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, TermService::class.java))
            } catch (e: Exception) {
                LogBus.log(Src.SYSTEM, "Gagal memulai layanan terminal: ${e.message ?: e.javaClass.simpleName}", true, e)
            }
        }

        fun startAutoRun(ctx: Context, command: String, directory: String = ""): Boolean = try {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, TermService::class.java)
                    .setAction(ACTION_BOOT_RUN_COMMAND)
                    .putExtra(EXTRA_BOOT_COMMAND, command)
                    .putExtra(EXTRA_BOOT_DIRECTORY, directory),
            )
            true
        } catch (e: Exception) {
            LogBus.log(Src.SYSTEM, "Gagal memulai auto-start: ${e.message ?: e.javaClass.simpleName}", true, e)
            false
        }
    }
}
