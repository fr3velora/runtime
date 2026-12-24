package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class Fr3veloraApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        DiagnosticsLog.init(this)
        installCrashLogger(this)
        NotificationChannels.ensureGroups(this)
        ErrorBus.init(this)
        NetworkConnectionNotifier.start(this)
        CloudSync.initialize(this)
        startPeriodicCloudSync()
    }


    private fun startPeriodicCloudSync() {
        appScope.launch {
            while (isActive) {
                runCatching {
                    if (CloudSync.state.value.loggedIn) {
                        CloudSync.syncNow(this@Fr3veloraApp)
                    }
                }
                delay(5 * 60_000L)
            }
        }
    }
}

private fun installCrashLogger(app: Application) {
    val prev = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        DiagnosticsLog.writeCrash(app, thread.name, throwable)
        Log.e("Fr3veloraCrash", "Uncaught exception on ${thread.name}", throwable)
        prev?.uncaughtException(thread, throwable)
    }
}

data class ErrorPopup(
    val id: Long,
    val source: String,
    val message: String,
    val details: String,
    val timestamp: String,
) {
    fun copyText(): String = listOfNotNull(
        "[$timestamp] [$source] $message",
        details.takeIf { it.isNotBlank() && it.trim() != message.trim() },
    ).joinToString("\n\n")
}

object ErrorBus {
    private const val CHANNEL = NotificationChannels.ERRORS
    private const val DEDUPE_MS = 5000L
    private const val MIN_GAP_MS = 1200L
    private const val SLOTS = 20
    private const val MAX_QUEUED_POPUPS = 20
    private const val BASE_ID = 100

    private data class PendingError(
        val id: Int,
        val src: Src,
        val text: String,
        val extra: Int,
        val spoken: String,
    )

    private var app: Context? = null
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var readErrors = true

    private var seq = 0
    private var lastText = ""
    private var lastAt = 0L
    private var suppressed = 0
    private var suppressedSource = Src.SYSTEM
    private var suppressedFlushScheduled = false
    private var popupSeq = 0L
    private var popupOverflowCount = 0
    private val queuedPopups = ArrayDeque<ErrorPopup>()
    private val pendingNotifications = ArrayDeque<PendingError>()
    private val _popupError = MutableStateFlow<ErrorPopup?>(null)
    val popupError: StateFlow<ErrorPopup?> = _popupError.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val pendingSpeech = ArrayDeque<String>()

    fun init(application: Application) {
        if (app != null) return
        app = application
        NotificationChannels.ensure(application, CHANNEL)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            SettingsRepo(application).flow
                .catch { e ->
                    readErrors = false
                    DiagnosticsLog.write("ERROR ErrorBus", "Preferensi pembacaan error gagal dimuat", e)
                    Log.e("Fr3velora", "Preferensi pembacaan error gagal dimuat", e)
                }
                .collect { readErrors = it.readErrors }
        }
    }

    @Synchronized
    fun report(src: Src, text: String, force: Boolean = false, throwable: Throwable? = null) {
        val ctx = app ?: return
        val t = text.trim().take(300)
        if (t.isEmpty()) return
        DiagnosticsLog.write("ERROR ${src.tag}", t, throwable)
        val detail = throwable?.let { Log.getStackTraceString(it) } ?: t

        if (force) {
            enqueuePopup(
                ErrorPopup(
                    id = ++popupSeq,
                    source = src.tag,
                    message = DiagnosticsLog.redact(t),
                    details = DiagnosticsLog.redact(detail),
                    timestamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(java.util.Date()),
                ),
            )
        } else {
            runCatching {
                id.fr3velora.PopupFeedbackBus.show(DiagnosticsLog.redact(t), isError = true)
            }
        }

        val now = SystemClock.elapsedRealtime()
        if (!force) {
            if (t == lastText && now - lastAt < DEDUPE_MS) {
                suppressed++
                suppressedSource = src
                scheduleSuppressedDigest()
                return
            }
            if (now - lastAt < MIN_GAP_MS) {
                suppressed++
                suppressedSource = src
                scheduleSuppressedDigest()
                return
            }
        }
        lastText = t
        lastAt = now
        val extra = suppressed
        suppressed = 0
        val id = BASE_ID + (seq++ % SLOTS)
        val spoken = "Terjadi error di ${src.spoken()}. $t"
        val pending = PendingError(id, src, t, extra, spoken)
        if (!showNotification(ctx, id, src, t, extra, spoken)) enqueuePending(pending)

        if (readErrors && !isScreenReaderOn(ctx)) speak(ctx, spoken)
    }

    @Synchronized
    fun dismissPopup(id: Long) {
        if (_popupError.value?.id == id) {
            _popupError.value = if (queuedPopups.isEmpty()) null else queuedPopups.removeFirst()
            if (_popupError.value == null) popupOverflowCount = 0
        }
    }

    private fun enqueuePopup(popup: ErrorPopup) {
        if (_popupError.value == null) {
            _popupError.value = popup
        } else if (queuedPopups.size < MAX_QUEUED_POPUPS) {
            queuedPopups.addLast(popup)
        } else {
            popupOverflowCount++
            val last = queuedPopups.lastOrNull()
            if (last?.source == "SISTEM" && last.message.startsWith("Error tambahan")) queuedPopups.removeLast()
            queuedPopups.addLast(
                ErrorPopup(
                    id = ++popupSeq,
                    source = "SISTEM",
                    message = "Error tambahan: $popupOverflowCount",
                    details = "$popupOverflowCount error tambahan terjadi saat antrean penuh. Buka log Terminal untuk melihat semuanya.",
                    timestamp = popup.timestamp,
                ),
            )
        }
    }

    private fun scheduleSuppressedDigest() {
        if (suppressedFlushScheduled) return
        suppressedFlushScheduled = true
        main.postDelayed({ flushSuppressedDigest() }, MIN_GAP_MS)
    }

    @Synchronized
    private fun flushSuppressedDigest() {
        suppressedFlushScheduled = false
        val count = suppressed
        if (count <= 0) return
        suppressed = 0
        val src = suppressedSource
        val text = "$count error lain terjadi berdekatan. Buka log Terminal untuk melihat rinciannya."
        val spoken = "$count error lain terjadi. Periksa log di aplikasi."
        val id = BASE_ID + (seq++ % SLOTS)
        if (!showNotification(app ?: return, id, src, text, 0, spoken)) {
            enqueuePending(PendingError(id, src, text, 0, spoken))
        }
    }

    @Synchronized
    fun retryPendingNotifications() {
        val ctx = app ?: return
        for (pending in pendingNotifications.toList()) {
            if (!showNotification(ctx, pending.id, pending.src, pending.text, pending.extra, pending.spoken)) break
            pendingNotifications.remove(pending)
        }
    }

    @Synchronized
    fun statusMessage(context: Context): String {
        val appContext = context.applicationContext
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
            return "Notifikasi aplikasi mati; notifikasi error tidak dapat dikirim."
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = appContext.getSystemService(NotificationManager::class.java)?.getNotificationChannel(CHANNEL)
            if (channel?.importance == NotificationManager.IMPORTANCE_NONE) {
                return "Kategori “Error aplikasi” diblokir di Android. Aktifkan kategori ini untuk menerima pemberitahuan error."
            }
            if (channel != null && channel.importance < NotificationManager.IMPORTANCE_HIGH) {
                return "Kategori “Error aplikasi” aktif, tetapi prioritasnya diturunkan; banner mungkin tidak tampil."
            }
        }
        val base = "Kategori “Error aplikasi” aktif. Notifikasi duplikat dan yang datang terlalu rapat diringkas."
        return oemBackgroundHint()?.let { "$base\n\n$it" } ?: base
    }

    private fun enqueuePending(pending: PendingError) {
        if (pendingNotifications.any { it.src == pending.src && it.text == pending.text }) return
        if (pendingNotifications.size >= 10) pendingNotifications.removeFirst()
        pendingNotifications.addLast(pending)
        Log.w("ErrorBus", "Notifikasi error antre untuk dicoba ulang saat aplikasi aktif: ${pending.src.tag}")
    }

    fun confirmReadOn() {
        val ctx = app ?: return
        if (!isScreenReaderOn(ctx)) speak(ctx, "Pembacaan error aktif")
    }

    fun readAloud(ctx: Context, text: String) = speak(ctx.applicationContext, text)

    private fun Src.spoken(): String = when (this) {
        Src.SERVER -> "server"
        Src.TUNNEL -> "tunnel"
        Src.SYSTEM -> "sistem"
    }

    private fun showNotification(ctx: Context, id: Int, src: Src, text: String, extra: Int, spoken: String): Boolean {
        try {
            val nm = NotificationManagerCompat.from(ctx)
            if (!nm.areNotificationsEnabled()) {
                Log.w("ErrorBus", "Notifikasi error dilewati: notifikasi aplikasi dimatikan (SDK ${Build.VERSION.SDK_INT})")
                return false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = ctx.getSystemService(NotificationManager::class.java)?.getNotificationChannel(CHANNEL)
                if (channel?.importance == NotificationManager.IMPORTANCE_NONE) {
                    Log.w("ErrorBus", "Notifikasi error dilewati: kanal '$CHANNEL' diblokir pengguna")
                    return false
                }
                if (channel != null && channel.importance < NotificationManager.IMPORTANCE_HIGH) {
                    Log.w("ErrorBus", "Prioritas kanal error di bawah HIGH; banner heads-up tidak dijamin")
                }
            }
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val open = PendingIntent.getActivity(
                ctx, id,
                Intent(ctx, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_OPEN_TERMINAL, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                flags,
            )
            val title = "Terjadi error · ${src.spoken()}"
            val body = if (extra > 0) "$text\n+$extra error lain, lihat log di Terminal" else text
            val collapsedView = PopupNotificationStyle.collapsedView(ctx, title, body)
            val headsUpView = PopupNotificationStyle.headsUpView(ctx, title, body)
            val expandedView = PopupNotificationStyle.expandedView(ctx, title, body)
            val b = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(collapsedView)
                .setCustomBigContentView(expandedView)
                .setCustomHeadsUpContentView(headsUpView)
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(open)
                .setAutoCancel(true)
            if (readErrors) {
                val read = PendingIntent.getBroadcast(
                    ctx, id,
                    Intent(ctx, ErrorActionReceiver::class.java)
                        .setAction(ErrorActionReceiver.ACTION_READ)
                        .putExtra(ErrorActionReceiver.EXTRA_TEXT, spoken),
                    flags,
                )
                b.addAction(0, "Bacakan", read)
            }
            nm.notify(id, b.build())
            Log.i("ErrorBus", "Notifikasi error berhasil dikirim: ${src.tag}")
            return true
        } catch (e: SecurityException) {
            DiagnosticsLog.write("ERROR ErrorBus", "Izin ditolak saat mengirim notifikasi error", e)
            Log.e("ErrorBus", "Izin ditolak saat mengirim notifikasi error", e)
        } catch (e: Exception) {
            DiagnosticsLog.write("ERROR ErrorBus", "Gagal membangun atau mengirim notifikasi error", e)
            Log.e("ErrorBus", "Gagal membangun atau mengirim notifikasi error", e)
        }
        return false
    }

    private fun speak(ctx: Context, text: String) {
        main.post {
            val engine = tts ?: createTts(ctx).also { tts = it }
            if (ttsReady) engine.speak(text, TextToSpeech.QUEUE_ADD, null, "err-${SystemClock.elapsedRealtime()}")
            else pendingSpeech.addLast(text)
        }
    }

    private fun createTts(ctx: Context): TextToSpeech =
        TextToSpeech(ctx.applicationContext) { status ->
            val engine = tts ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                tts = null
                pendingSpeech.clear()
                return@TextToSpeech
            }
            val r = engine.setLanguage(Locale.forLanguageTag("id-ID"))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.getDefault())
            }
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            ttsReady = true
            while (pendingSpeech.isNotEmpty()) {
                engine.speak(pendingSpeech.removeFirst(), TextToSpeech.QUEUE_ADD, null, "err-${SystemClock.elapsedRealtime()}")
            }
        }
}

class ErrorActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_READ) return
        val text = intent.getStringExtra(EXTRA_TEXT) ?: return
        ErrorBus.readAloud(context, text)
    }

    companion object {
        const val ACTION_READ = "id.fr3velora.READ_ERROR"
        const val EXTRA_TEXT = "text"
    }
}

fun isScreenReaderOn(ctx: Context): Boolean {
    val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
    return am.isEnabled && am.isTouchExplorationEnabled
}
