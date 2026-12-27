package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat


internal object NetworkConnectionNotifier {
    private const val NOTIFICATION_ID = 4601
    private const val DEBOUNCE_MS = 1_200L

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile
    private var appContext: Context? = null
    private var connectivityManager: ConnectivityManager? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var lastOnline: Boolean? = null
    private var notificationPosted = false

    private val checkRunnable = Runnable {
        val manager = connectivityManager ?: return@Runnable
        val online = hasValidatedInternet(manager)
        val previous = lastOnline
        if (previous == online) return@Runnable
        lastOnline = online

        if (online) {
            if (notificationPosted) {
                showRestored()
            }
        } else {
            notificationPosted = showOffline()
        }
    }

    @Synchronized
    fun start(context: Context) {
        if (callback != null) return
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        this.appContext = appContext
        connectivityManager = manager

        val notifications = NotificationManagerCompat.from(appContext)
        val alreadyVisible = runCatching {
            notifications.activeNotifications.any { it.id == NOTIFICATION_ID }
        }.getOrDefault(false)
        notificationPosted = alreadyVisible

        val initiallyOnline = hasValidatedInternet(manager)
        lastOnline = initiallyOnline
        if (!initiallyOnline) {
            notificationPosted = showOffline()
        } else if (alreadyVisible) {
            showRestored()
        }

        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = scheduleCheck()
            override fun onLost(network: Network) = scheduleCheck()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = scheduleCheck()
        }
        callback = networkCallback
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                manager.registerDefaultNetworkCallback(networkCallback)
            } else {
                manager.registerNetworkCallback(
                    NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .build(),
                    networkCallback,
                )
            }
        } catch (_: RuntimeException) {
            callback = null
        }
    }

    fun retryIfOffline() {
        if (lastOnline == false && !notificationPosted) {
            notificationPosted = showOffline()
        }
    }

    private fun scheduleCheck() {
        mainHandler.removeCallbacks(checkRunnable)
        mainHandler.postDelayed(checkRunnable, DEBOUNCE_MS)
    }

    private fun hasValidatedInternet(manager: ConnectivityManager): Boolean {
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun showOffline(): Boolean = post(
        title = "Koneksi internet terputus",
        message = "Tidak ada akses internet. Periksa Wi-Fi atau data seluler perangkat.",
        restored = false,
    )

    private fun showRestored() {
        post(
            title = "Koneksi internet pulih",
            message = "Perangkat sudah kembali terhubung ke internet.",
            restored = true,
        )
    }

    private fun post(title: String, message: String, restored: Boolean): Boolean {
        val context = appContext ?: return false
        NotificationChannels.ensure(context, NotificationChannels.NETWORK)
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false

        val openApp = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val collapsed = PopupNotificationStyle.collapsedView(context, title, message)
        val headsUp = PopupNotificationStyle.headsUpView(context, title, message)
        val expanded = PopupNotificationStyle.expandedView(context, title, message)
        val notification = NotificationCompat.Builder(context, NotificationChannels.NETWORK)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsed)
            .setCustomBigContentView(expanded)
            .setCustomHeadsUpContentView(headsUp)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp)
            .setAutoCancel(restored)
            .setOnlyAlertOnce(false)
            .apply { if (restored) setTimeoutAfter(8_000L) }
            .build()

        return runCatching {
            notifications.notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }
}
