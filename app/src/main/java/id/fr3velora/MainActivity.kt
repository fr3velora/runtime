package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

class MainActivity : FragmentActivity() {
    private val inForeground = MutableStateFlow(false)
    private val terminalRecoveryRequest = MutableStateFlow(0)
    private val homeNavigationRequest = MutableStateFlow(0)
    private var settingsLoadJob: Job? = null
    private var cloudSyncJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        CloudSync.initialize(applicationContext)
        CloudSync.handleCallback(intent?.data)

        lifecycleScope.launch {
            combine(AppLock.ready, AppLock.enabledFlow, AppLock.locked, inForeground) { ready, enabled, locked, fg ->
                !ready || (enabled && (locked || !fg))
            }.distinctUntilChanged().collect { secure ->
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        lifecycleScope.launch {
            CloudSync.state.map { it.loggedIn }.distinctUntilChanged().collect { loggedIn ->
                if (loggedIn) CloudSync.syncNow(applicationContext)
            }
        }
        val openTerminal =
            intent?.getBooleanExtra(TerminalRecoveryNotifier.EXTRA_RECOVER_TERMINAL, false) == true ||
                intent?.getBooleanExtra(EXTRA_OPEN_TERMINAL, false) == true
        val openHome = intent?.getBooleanExtra(EXTRA_OPEN_HOME, false) == true
        val initialTab = if (openTerminal) 3 else 0
        if (openTerminal) terminalRecoveryRequest.value++
        if (openHome) homeNavigationRequest.value++
        intent?.removeExtra(TerminalRecoveryNotifier.EXTRA_RECOVER_TERMINAL)
        intent?.removeExtra(EXTRA_OPEN_TERMINAL)
        intent?.removeExtra(EXTRA_OPEN_HOME)
        setContent {
            val recoveryRequest = terminalRecoveryRequest.collectAsStateWithLifecycle().value
            val homeRequest = homeNavigationRequest.collectAsStateWithLifecycle().value
            Fr3veloraTheme {
                App(
                    onRetryStartup = ::loadSettings,
                    initialTab = initialTab,
                    recoveryRequest = recoveryRequest,
                    homeRequest = homeRequest,
                )
            }
        }
        loadSettings()
    }

    private fun loadSettings() {
        settingsLoadJob?.cancel()
        AppLock.initializationError.value = null
        settingsLoadJob = lifecycleScope.launch {
            Log.i("Fr3veloraStartup", "Membaca pengaturan")
            try {
                val settings = withTimeout(12_000) {
                    SettingsRepo(applicationContext).flow.first()
                }
                AppLock.init(settings.pinEnabled)
                Log.i("Fr3veloraStartup", "Pengaturan berhasil dibaca")
                Distro.refresh(applicationContext)
                RuntimePayloads.refresh(applicationContext)
                if (!Distro.isReady(applicationContext)) Distro.install(applicationContext)
            } catch (e: TimeoutCancellationException) {
                val msg = "Pengaturan belum terbaca setelah 12 detik. Coba lagi; jika berulang, kirim log Fr3veloraStartup."
                AppLock.initializationError.value = msg
                id.fr3velora.DiagnosticsLog.error("Fr3veloraStartup", "Batas waktu pembacaan pengaturan terlampaui", e)
                ErrorBus.report(Src.SYSTEM, msg, throwable = e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                AppLock.initializationError.value = msg
                id.fr3velora.DiagnosticsLog.error("Fr3veloraStartup", "Pengaturan awal gagal dibaca", e)
                ErrorBus.report(Src.SYSTEM, "Gagal memulai aplikasi: $msg", throwable = e)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CloudSync.handleCallback(intent.data)
        if (intent.getBooleanExtra(EXTRA_OPEN_HOME, false)) {
            homeNavigationRequest.value++
            intent.removeExtra(EXTRA_OPEN_HOME)
        }
        if (intent.getBooleanExtra(TerminalRecoveryNotifier.EXTRA_RECOVER_TERMINAL, false) ||
            intent.getBooleanExtra(EXTRA_OPEN_TERMINAL, false)
        ) {
            terminalRecoveryRequest.value++
            intent.removeExtra(TerminalRecoveryNotifier.EXTRA_RECOVER_TERMINAL)
            intent.removeExtra(EXTRA_OPEN_TERMINAL)
        }
    }

    override fun onResume() {
        super.onResume()
        AppLock.onResume()
        ErrorBus.retryPendingNotifications()
        if (TerminalRecoveryNotifier.consumePending(applicationContext)) {
            ErrorBus.report(
                Src.SYSTEM,
                "Terminal perlu dibuka kembali setelah perangkat restart. Proses/perintah yang berjalan sebelumnya tidak dapat dipulihkan otomatis.",
                force = true,
            )
        }
        inForeground.value = true
        cloudSyncJob?.cancel()
        cloudSyncJob = lifecycleScope.launch {
            while (true) {
                if (CloudSync.state.value.loggedIn) CloudSync.syncNow(applicationContext)
                delay(60_000)
            }
        }
    }

    override fun onPause() {
        inForeground.value = false
        cloudSyncJob?.cancel()
        cloudSyncJob = null
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        AppLock.onStop(isChangingConfigurations)
    }
    companion object {
        const val EXTRA_OPEN_TERMINAL = "id.fr3velora.OPEN_TERMINAL"
        const val EXTRA_OPEN_HOME = "id.fr3velora.OPEN_HOME"
    }
}
