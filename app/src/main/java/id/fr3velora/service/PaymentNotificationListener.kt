package id.fr3velora.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.util.Log
import id.fr3velora.BackgroundWorkScheduler
import id.fr3velora.CloudSync
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class PaymentNotificationListener : NotificationListenerService() {
    @Volatile
    private var worker: ExecutorService? = null

    override fun onCreate() {
        super.onCreate()
        worker = Executors.newSingleThreadExecutor { r ->
            Thread(r, "fr3velora-payment-worker").apply { isDaemon = true }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val appCtx = applicationContext
        runCatching {
            worker?.takeIf { !it.isShutdown }?.execute {
                if (PaymentEventQueue.hasPending(appCtx)) {
                    if (!flushPending(appCtx)) {
                        BackgroundWorkScheduler.enqueuePaymentFlush(appCtx)
                    }
                }
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        requestRebindIfNeeded(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val exec = worker?.takeIf { !it.isShutdown } ?: return
        val sourcePackage = sbn.packageName?.lowercase(Locale.ROOT) ?: return
        val appCtx = applicationContext
        if (!PaymentListenerPrefs.isWalletEnabled(appCtx, sourcePackage)) return

        val notification = sbn.notification ?: return
        val flags = notification.flags
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0 || sbn.isOngoing) return

        val snapshot = NotificationSnapshot.from(sourcePackage, sbn) ?: return
        runCatching {
            exec.execute {
                runCatching { handlePosted(appCtx, snapshot) }
                    .onFailure { Log.w(TAG, "Gagal memproses notifikasi pembayaran", it) }
            }
        }.onFailure {
            Log.w(TAG, "Worker tidak aktif saat memproses notifikasi", it)
        }
    }

    private fun handlePosted(context: Context, snapshot: NotificationSnapshot) {
        if (snapshot.snippets.isEmpty()) return
        val amount = parseIncomingAmount(snapshot.snippets.joinToString(" ")) ?: return
        val eventId = sha256("${snapshot.packageName}|${snapshot.key}|${snapshot.postTime}|$amount")
        if (!RecentEventCache.markIfNew(eventId)) {
            Log.d(TAG, "Notifikasi pembayaran duplikat diabaikan: $eventId")
            return
        }
        PaymentRequestStore.recordIncomingNotification(
            context = context,
            amount = amount,
            walletPackage = snapshot.packageName,
            eventId = eventId,
        )
        val deviceKey = CloudSync.deviceKey(context)
        if (deviceKey.isNullOrBlank()) {
            PaymentListenerPrefs.recordSkippedNoLogin(context, amount)
            Log.i(TAG, "Pembayaran Rp$amount terdeteksi tapi belum login; ditunda sampai akun terhubung")
            return
        }
        val receivedAt = System.currentTimeMillis()
        val payload = JSONObject()
            .put("amount", amount)
            .put("event_id", eventId)
            .put("posted_at", iso(snapshot.postTime))
            .put("received_at", iso(receivedAt))
        val ownerHash = sha256(deviceKey)
        PaymentEventQueue.enqueue(context, ownerHash, payload)
        PaymentListenerPrefs.clearSkippedNoLogin(context)
        if (!flushPending(context)) {
            BackgroundWorkScheduler.enqueuePaymentFlush(context)
        }
    }

    override fun onDestroy() {
        val exec = worker
        worker = null
        exec?.let {
            it.shutdown()
            runCatching {
                if (!it.awaitTermination(2, TimeUnit.SECONDS)) {
                    it.shutdownNow()
                }
            }
        }
        super.onDestroy()
    }

    private data class NotificationSnapshot(
        val packageName: String,
        val key: String,
        val postTime: Long,
        val snippets: List<String>,
    ) {
        companion object {
            fun from(sourcePackage: String, sbn: StatusBarNotification): NotificationSnapshot? {
                val extras = sbn.notification?.extras ?: return null
                val snippets = buildList {
                    add(extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty())
                    add(extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty())
                    add(extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty())
                    add(extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty())
                    extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { add(it?.toString().orEmpty()) }
                }.map { it.trim() }
                    .filter(String::isNotBlank)
                    .distinct()
                    .take(10)
                    .map { it.take(2048) }
                if (snippets.isEmpty()) return null
                return NotificationSnapshot(
                    packageName = sourcePackage,
                    key = sbn.key.orEmpty(),
                    postTime = sbn.postTime,
                    snippets = snippets,
                )
            }
        }
    }

    private data class PaymentPostResult(val code: Int)

    companion object {
        private const val TAG = "PaymentNotificationListener"
        private const val API_BASE = "https://fr3velora.xyz"
        private val flushLock = Any()

        private val amountRegex = Regex("(?i)(?:rp\\.?|idr)\\s*([0-9]+(?:[.,][0-9]{1,3})*)")
        private val centsRegex = Regex("[.,]([0-9]{2})$")
        private val negative = listOf(
            "keluar", "mengirim", "dikirim", "transfer ke", "kirim ke", "pembayaran ke",
            "bayar ke", "dibayar", "pembayaran gagal", "gagal", "refund", "pengembalian",
            "dibatalkan", "ditolak", "withdraw", "penarikan", "tidak masuk",
            "belum diterima", "transaksi gagal", "tagihan",
        )
        private val positive = listOf(
            "diterima", "menerima", "terima dana", "terima uang", "terima rp",
            "uang masuk", "dana masuk", "saldo masuk", "saldo bertambah",
            "transfer masuk", "qris masuk", "uang dari", "kiriman dari",
            "pembayaran dari", "payment received", "received",
            "top up berhasil", "topup berhasil", "isi saldo berhasil", "setoran masuk",
        )
        private val amountContextExclusions = listOf(
            "cashback", "promo", "diskon", "voucher", "kupon", "limit", "biaya", "fee",
            "admin", "poin", "bonus", "potongan", "hemat", "minimal", "maksimal",
        )
        private val incomingBalanceContext = listOf(
            "saldo masuk", "saldo bertambah", "saldo dana kamu bertambah", "isi saldo",
        )

        internal fun flushPending(context: Context): Boolean = synchronized(flushLock) {
            val appCtx = context.applicationContext
            val key = CloudSync.deviceKey(appCtx) ?: return true
            val ownerHash = sha256(key)
            val events = PaymentEventQueue.pending(appCtx, ownerHash)
            if (events.isEmpty()) return true
            for (event in events) {
                val result = try {
                    postPayment(key, event.payload)
                } catch (e: Exception) {
                    Log.w(TAG, "Post pembayaran gagal, dijadwalkan ulang via WorkManager: ${e.message}")
                    return false
                }
                when {
                    result.code in 200..299 -> PaymentEventQueue.remove(appCtx, event.eventId)
                    result.code == 408 || result.code == 429 || result.code >= 500 -> return false
                    else -> {
                        Log.w(TAG, "Event ${event.eventId} ditolak server (HTTP ${result.code}), dihapus dari antrean")
                        PaymentEventQueue.remove(appCtx, event.eventId)
                    }
                }
            }
            return true
        }

        private fun postPayment(deviceKey: String, payload: JSONObject): PaymentPostResult {
            val connection = (URL("$API_BASE/api/device/notification").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 10_000
                useCaches = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Cache-Control", "no-store")
                setRequestProperty("X-Device-Key", deviceKey)
                doOutput = true
            }
            return try {
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                if (code in 200..299) {
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    val err = runCatching {
                        connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.take(200)
                    }.getOrNull()
                    if (!err.isNullOrBlank()) {
                        Log.w(TAG, "Server merespons HTTP $code: $err")
                    }
                }
                PaymentPostResult(code)
            } finally {
                connection.disconnect()
            }
        }

        internal fun parseIncomingAmount(text: String): Long? {
            val normalized = text.lowercase(Locale.ROOT)
            if (negative.any(normalized::contains) || positive.none(normalized::contains)) return null
            for (match in amountRegex.findAll(text)) {
                val beforeAmount = text.substring(maxOf(0, match.range.first - 36), match.range.first).lowercase(Locale.ROOT)
                if (amountContextExclusions.any(beforeAmount::contains)) continue
                if ("saldo" in beforeAmount && incomingBalanceContext.none(beforeAmount::contains)) continue
                var digitsSource = match.groupValues[1]
                val cents = centsRegex.find(digitsSource)
                if (cents != null) {
                    if (cents.groupValues[1] != "00") continue
                    digitsSource = digitsSource.dropLast(3)
                }
                val digits = digitsSource.filter(Char::isDigit)
                val amount = digits.toLongOrNull() ?: continue
                if (amount > 0L) return amount
            }
            return null
        }

        private fun iso(millis: Long): String = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(millis))

        private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

        fun enabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            return !TextUtils.isEmpty(flat) && flat.split(':').any {
                it.equals(ComponentName(context, PaymentNotificationListener::class.java).flattenToString(), true)
            }
        }

        fun requestRebindIfNeeded(context: Context) {
            val appCtx = context.applicationContext
            if (!enabled(appCtx)) return
            runCatching {
                requestRebind(ComponentName(appCtx, PaymentNotificationListener::class.java))
            }.onFailure {
                Log.w(TAG, "Gagal meminta rebind NotificationListenerService", it)
            }
        }

        internal fun hasPending(context: Context): Boolean = PaymentEventQueue.hasPending(context)
    }
}

private object RecentEventCache {
    private const val MAX_ENTRIES = 64
    private const val TTL_MS = 10L * 60 * 1000
    private val lock = Any()
    private val seen = LinkedHashMap<String, Long>(MAX_ENTRIES, 0.75f, false)

    fun markIfNew(eventId: String): Boolean = synchronized(lock) {
        val now = System.currentTimeMillis()
        val iter = seen.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (now - entry.value > TTL_MS) iter.remove() else break
        }
        if (seen.containsKey(eventId)) return false
        seen[eventId] = now
        while (seen.size > MAX_ENTRIES) {
            val oldest = seen.entries.firstOrNull()?.key ?: break
            seen.remove(oldest)
        }
        true
    }
}

private data class QueuedPayment(val eventId: String, val payload: JSONObject)

private object PaymentEventQueue {
    private val lock = Any()
    private const val TAG = "PaymentEventQueue"
    private const val PREFS = "payment_listener_queue"
    private const val KEY = "events_enc"
    private const val MAX_QUEUE = 100
    private const val MAX_AGE_MS = 24L * 60 * 60 * 1000

    fun hasPending(context: Context): Boolean = synchronized(lock) {
        !context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
            .isNullOrBlank()
    }

    fun enqueue(context: Context, ownerHash: String, payload: JSONObject) = synchronized(lock) {
        val entries = read(context) ?: return@synchronized
        val now = System.currentTimeMillis()
        val fresh = mutableListOf<JSONObject>()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            if (now - item.optLong("queued_at", 0) > MAX_AGE_MS) continue
            if (item.optString("owner_hash") != ownerHash) continue
            if (item.optJSONObject("payload")?.optString("event_id") == payload.optString("event_id")) continue
            fresh += item
        }
        fresh += JSONObject().put("owner_hash", ownerHash).put("queued_at", now).put("payload", payload)
        save(context, JSONArray(fresh.takeLast(MAX_QUEUE)))
    }

    fun pending(context: Context, ownerHash: String): List<QueuedPayment> = synchronized(lock) {
        val entries = read(context) ?: return@synchronized emptyList()
        val now = System.currentTimeMillis()
        val keep = mutableListOf<JSONObject>()
        val result = mutableListOf<QueuedPayment>()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            val event = item.optJSONObject("payload") ?: continue
            val id = event.optString("event_id")
            if (now - item.optLong("queued_at", 0) > MAX_AGE_MS) continue
            if (item.optString("owner_hash") != ownerHash || id.isBlank()) continue
            keep += item
            result += QueuedPayment(id, event)
        }
        save(context, JSONArray(keep.takeLast(MAX_QUEUE)))
        result
    }

    fun remove(context: Context, eventId: String) = synchronized(lock) {
        val entries = read(context) ?: return@synchronized
        val keep = (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }
            .filter { it.optJSONObject("payload")?.optString("event_id") != eventId }
        save(context, JSONArray(keep))
    }

    private fun read(context: Context): JSONArray? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val encrypted = prefs.getString(KEY, null) ?: return JSONArray()
        val decrypted = runCatching { CloudSync.decryptLocal(encrypted) }
            .onFailure { Log.w(TAG, "Decrypt antrean pembayaran gagal; antrean dipertahankan sampai kunci siap", it) }
            .getOrNull()
            ?: return null
        return runCatching { JSONArray(decrypted) }
            .onFailure { Log.w(TAG, "JSON antrean pembayaran rusak, mereset antrean", it) }
            .getOrElse {
                prefs.edit().remove(KEY).apply()
                JSONArray()
            }
    }

    private fun save(context: Context, entries: JSONArray) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (entries.length() == 0) {
            prefs.edit().remove(KEY).apply()
            return
        }
        val encrypted = runCatching { CloudSync.encryptLocal(entries.toString()) }
            .onFailure { Log.e(TAG, "Encrypt antrean pembayaran gagal", it) }
            .getOrNull()
        if (encrypted != null) {
            prefs.edit().putString(KEY, encrypted).apply()
        }
    }
}
