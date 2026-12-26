package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.net.Uri
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.fr3velora.service.PaymentListenerPrefs

internal fun oemBackgroundHint(): String? {
    val manufacturer = Build.MANUFACTURER.lowercase(java.util.Locale.ROOT)
    val brand = Build.BRAND.lowercase(java.util.Locale.ROOT)
    val name = when {
        "xiaomi" in manufacturer || "redmi" in brand || "poco" in brand ->
            "MIUI/HyperOS (Xiaomi, Redmi, POCO): aktifkan \"Autostart\" dan set Baterai ke \"Tanpa batasan\" di Pengaturan aplikasi > Fr3velora."
        "oppo" in manufacturer || "realme" in brand ->
            "ColorOS (Oppo, Realme): aktifkan \"Autostart\" dan matikan \"Optimisasi baterai\" untuk Fr3velora."
        "vivo" in manufacturer || "iqoo" in brand ->
            "FuntouchOS/OriginOS (Vivo, iQOO): izinkan \"Autostart Tinggi\" dan \"Latar belakang tanpa batas\" untuk Fr3velora."
        "huawei" in manufacturer || "honor" in manufacturer ->
            "EMUI/MagicOS (Huawei, Honor): kunci Fr3velora di daftar aplikasi terbaru dan matikan pengelolaan baterai otomatis untuknya."
        "oneplus" in manufacturer ->
            "OxygenOS (OnePlus): matikan \"Battery optimization\" dan kunci Fr3velora di recent apps."
        "samsung" in manufacturer ->
            "One UI (Samsung): hapus Fr3velora dari \"Aplikasi yang tidak dipakai\"/\"Sleeping apps\" dan matikan pembatasan baterainya."
        else -> null
    }
    return name?.let { "Perangkat ini terdeteksi $it" }
}

internal object PopupNotification {
    private const val CHANNEL_ID = NotificationChannels.WELCOME
    private const val NOTIFICATION_ID = 31001

    fun isAllowed(context: Context): Boolean {
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(appContext).areNotificationsEnabled()
    }

    fun statusMessage(context: Context): String {
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return "Izin notifikasi Android belum diberikan. Aktifkan izin agar notifikasi dapat dikirim."
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
            return "Notifikasi Fr3velora sedang dimatikan di pengaturan Android."
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = appContext.getSystemService(NotificationManager::class.java)
                ?.getNotificationChannel(CHANNEL_ID)
            if (channel?.importance == NotificationManager.IMPORTANCE_NONE) {
                return "Kategori “Sambutan” diblokir. Aktifkan kategori ini di pengaturan notifikasi Android."
            }
            if (channel != null && channel.importance < NotificationManager.IMPORTANCE_HIGH) {
                return "Izin aktif, tetapi prioritas kategori “Sambutan” diturunkan; banner mungkin tidak tampil."
            }
        }
        val base = "Izin notifikasi aktif. Tampilan banner juga mengikuti setelan kanal, Jangan Ganggu, dan perangkat."
        return oemBackgroundHint()?.let { "$base\n\n$it" } ?: base
    }

    fun openNotificationSettings(context: Context) {
        val appContext = context.applicationContext
        ensureChannel(appContext)
        val channelIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
        } else null
        val appIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
        try {
            appContext.startActivity((channelIntent ?: appIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w("PopupNotification", "Pengaturan kanal tidak tersedia; membuka info aplikasi", e)
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:${appContext.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(fallback)
        }
    }

    fun showServerEvent(context: Context, type: String, key: String, title: String, body: String, speech: String) {
        val appContext = context.applicationContext
        val channel = if (type == "broadcast.info") NotificationChannels.WELCOME else NotificationChannels.PAYMENT_MATCHED
        if (PaymentListenerPrefs.popupEnabled(appContext) && isAllowed(appContext)) {
            try {
                NotificationChannels.ensure(appContext, channel)
                val id = ("server-event:$key".hashCode() and 0x7fffffff).coerceAtLeast(1)
                val intent = Intent(appContext, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_OPEN_HOME, true)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val open = PendingIntent.getActivity(
                    appContext, id, intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val notification = NotificationCompat.Builder(appContext, channel)
                    .setSmallIcon(R.drawable.ic_notif)
                    .setContentTitle(title.take(120))
                    .setContentText(body.take(200))
                    .setSubText("Fr3velora")
                    .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                    .setCustomContentView(PopupNotificationStyle.collapsedView(appContext, title, body))
                    .setCustomBigContentView(PopupNotificationStyle.expandedView(appContext, title, body))
                    .setCustomHeadsUpContentView(PopupNotificationStyle.headsUpView(appContext, title, body))
                    .setCategory(if (type == "broadcast.info") NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_STATUS)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(appContext).notify(id, notification)
            } catch (e: Exception) {
                DiagnosticsLog.error("PopupNotification", "Gagal menampilkan notifikasi server", e)
            }
        }
        if (speech.isNotBlank() && PaymentListenerPrefs.speechEnabled(appContext)) {
            ErrorBus.readAloud(appContext, speech.take(400))
        }
    }

    fun showWelcome(context: Context): Boolean {
        val appContext = context.applicationContext
        if (!isAllowed(appContext)) {
            Log.w("PopupNotification", "Notifikasi sapaan dilewati: ${statusMessage(appContext)}")
            return false
        }

        return try {
            val manager = NotificationManagerCompat.from(appContext)
            ensureChannel(appContext)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = appContext.getSystemService(NotificationManager::class.java)
                    ?.getNotificationChannel(CHANNEL_ID)
                if (channel?.importance == NotificationManager.IMPORTANCE_NONE) {
                    Log.w("PopupNotification", "Notifikasi sapaan tidak dikirim: kanal diblokir pengguna")
                    return false
                }
                if (channel != null && channel.importance < NotificationManager.IMPORTANCE_HIGH) {
                    Log.w("PopupNotification", "Prioritas kanal sapaan di bawah HIGH; heads-up tidak dijamin")
                }
            }

            val title = "Selamat datang di Fr3velora!"
            val detail = "Terminal coding-mu siap digunakan."
            val collapsed = PopupNotificationStyle.collapsedView(appContext, title, detail)
            val headsUp = PopupNotificationStyle.headsUpView(appContext, title, detail)
            val expanded = PopupNotificationStyle.expandedView(appContext, title, detail)
            val intent = Intent(appContext, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_HOME, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val open = PendingIntent.getActivity(
                appContext,
                NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(title)
                .setContentText("Maskot Fr3velora menyapa kamu.")
                .setSubText("Fr3velora")
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(collapsed)
                .setCustomBigContentView(expanded)
                .setCustomHeadsUpContentView(headsUp)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()

            manager.notify(NOTIFICATION_ID, notification)
            Log.i("PopupNotification", "Notifikasi sapaan berhasil dikirim")
            true
        } catch (e: Exception) {
            id.fr3velora.DiagnosticsLog.error("PopupNotification", "Gagal mengirim notifikasi sapaan (SDK ${Build.VERSION.SDK_INT})", e)
            false
        }
    }

    private fun ensureChannel(context: Context) {
        NotificationChannels.ensure(context, CHANNEL_ID)
    }
}

internal object PopupNotificationStyle {
    fun collapsedView(context: Context, title: String, detail: String): RemoteViews =
        RemoteViews(context.packageName, R.layout.notification_collapsed).apply {
            setImageViewResource(R.id.notification_collapsed_art, R.drawable.notif_banner)
            setTextViewText(R.id.notification_collapsed_title, title.take(120))
            setTextViewText(R.id.notification_collapsed_text, detail.take(200))
        }

    fun headsUpView(context: Context, title: String, detail: String): RemoteViews =
        RemoteViews(context.packageName, R.layout.notification_heads_up).apply {
            setImageViewResource(R.id.notification_heads_up_art, R.drawable.notif_banner)
            setTextViewText(R.id.notification_heads_up_title, title.take(120))
            setTextViewText(R.id.notification_heads_up_text, detail.take(200))
        }

    fun expandedView(context: Context, title: String, detail: String): RemoteViews =
        RemoteViews(context.packageName, R.layout.notification_expanded).apply {
            setImageViewResource(R.id.notification_full_art, R.drawable.notif_banner)
            setTextViewText(R.id.notification_detail_title, title.take(120))
            setTextViewText(R.id.notification_detail, detail.take(800))
        }
}
