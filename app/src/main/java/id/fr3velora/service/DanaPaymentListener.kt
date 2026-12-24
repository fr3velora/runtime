package id.fr3velora.service
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.Notification
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.util.Log
import id.fr3velora.CloudSync
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit


class DanaPaymentListener : NotificationListenerService() {
    private lateinit var worker: ScheduledExecutorService

    override fun onCreate() {
        super.onCreate()
        worker = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "fr3velora-payment-worker").apply { isDaemon = true }
        }
        worker.scheduleWithFixedDelay({ runCatching { flushQueue() } }, 15, 60, TimeUnit.SECONDS)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {

        if (!::worker.isInitialized) return
        val snapshot = NotificationSnapshot.from(sbn) ?: return
        val appCtx = applicationContext
        worker.execute {
            runCatching { handlePosted(appCtx, snapshot) }
                .onFailure { Log.w(TAG, "Gagal memproses notifikasi pembayaran", it) }
        }
    }

    private fun handlePosted(context: Context, snapshot: NotificationSnapshot) {
        if (!PaymentListenerPrefs.isWalletEnabled(context, snapshot.packageName)) return
        if (snapshot.isGroupSummary || snapshot.isOngoing) return
        if (snapshot.snippets.isEmpty()) return
        val amount = parseIncomingAmount(snapshot.snippets.joinToString(" ")) ?: return
        val deviceKey = CloudSync.deviceKey(context)
        if (deviceKey.isNullOrBlank()) {

            PaymentListenerPrefs.recordSkippedNoLogin(context, amount)
            Log.i(TAG, "Pembayaran Rp$amount terdeteksi tapi belum login; ditunda sampai akun terhubung")
            return
        }
        val eventId = sha256("${snapshot.packageName}|${snapshot.key}|${snapshot.postTime}|$amount")
        val receivedAt = System.currentTimeMillis()
        val payload = JSONObject()
            .put("amount", amount)
            .put("event_id", eventId)
            .put("posted_at", iso(snapshot.postTime))
            .put("received_at", iso(receivedAt))
        val ownerHash = sha256(deviceKey)
        PaymentEventQueue.enqueue(context, ownerHash, payload)
        PaymentListenerPrefs.clearSkippedNoLogin(context)
        runCatching { flushQueue() }
    }

    private fun flushQueue() {
        val key = CloudSync.deviceKey(this) ?: return
        val ownerHash = sha256(key)
        for (event in PaymentEventQueue.pending(this, ownerHash)) {
            val result = try {
                postPayment(key, event.payload)
            } catch (e: Exception) {
                Log.w(TAG, "Post pembayaran gagal, akan dicoba lagi: ${e.message}")
                return
            }
            when {
                result.code == 202 -> Unit
                result.code in 200..299 -> {


                    PaymentEventQueue.remove(this, event.eventId)
                }
                result.code == 429 || result.code >= 500 -> return
                else -> PaymentEventQueue.remove(this, event.eventId)
            }
        }
    }

    private data class PaymentPostResult(val code: Int)

    private fun postPayment(deviceKey: String, payload: JSONObject): PaymentPostResult {
        val connection = (URL(API_BASE + "/api/device/notification").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Cache-Control", "no-store")
            setRequestProperty("X-Device-Key", deviceKey)
            doOutput = true
        }
        return try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code in 200..299) connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            PaymentPostResult(code)
        } finally {
            connection.disconnect()
        }
    }

    override fun onDestroy() {
        if (::worker.isInitialized) {
            worker.shutdownNow()
            runCatching { worker.awaitTermination(2, TimeUnit.SECONDS) }
        }
        super.onDestroy()
    }


    private data class NotificationSnapshot(
        val packageName: String,
        val key: String,
        val postTime: Long,
        val isGroupSummary: Boolean,
        val isOngoing: Boolean,
        val snippets: List<String>,
    ) {
        companion object {
            fun from(sbn: StatusBarNotification): NotificationSnapshot? {
                val sourcePackage = sbn.packageName?.lowercase(Locale.ROOT) ?: return null
                val flags = sbn.notification?.flags ?: return null
                val extras = sbn.notification.extras ?: return null
                val snippets = buildList {
                    add(extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty())
                    add(extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty())
                    add(extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty())
                    extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { add(it?.toString().orEmpty()) }
                }.filter(String::isNotBlank).take(10).map { it.take(2048) }
                return NotificationSnapshot(
                    packageName = sourcePackage,
                    key = sbn.key.orEmpty(),
                    postTime = sbn.postTime,
                    isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0,
                    isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0,
                    snippets = snippets,
                )
            }
        }
    }

    companion object {
        private const val TAG = "DanaPaymentListener"
        private const val API_BASE = "https://fr3velora.xyz"
        private const val QUEUE_PREFS = "payment_listener_queue"
        private const val QUEUE_KEY = "events_enc"
        private const val MAX_QUEUE = 100
        private const val MAX_AGE_MS = 24L * 60 * 60 * 1000

        private val amountRegex = Regex("(?i)(?:rp\\.?|idr)\\s*([0-9][0-9., ]{0,18})")
        private val centsRegex = Regex("[.,]([0-9]{2})$")
        private val negative = listOf(
            "keluar", "mengirim", "dikirim", "transfer ke", "dibayar", "pembayaran gagal",
            "gagal", "refund", "pengembalian", "dibatalkan", "ditolak", "withdraw",
            "penarikan", "tidak masuk", "belum diterima", "transaksi gagal",
        )
        private val positive = listOf(
            "diterima", "menerima", "terima dana", "uang masuk", "dana masuk", "uang dari",
            "pembayaran dari", "payment received", "received", "top up berhasil", "topup berhasil", "setoran masuk",
        )
        private val amountContextExclusions = listOf(
            "saldo", "cashback", "promo", "diskon", "voucher", "kupon", "limit", "biaya", "fee",
            "admin", "poin", "bonus", "potongan", "hemat", "minimal", "maksimal",
        )

        internal fun parseIncomingAmount(text: String): Long? {
            val normalized = text.lowercase(Locale.ROOT)
            if (negative.any(normalized::contains) || positive.none(normalized::contains)) return null
            for (match in amountRegex.findAll(text)) {
                val beforeAmount = text.substring(maxOf(0, match.range.first - 32), match.range.first).lowercase(Locale.ROOT)
                if (amountContextExclusions.any(beforeAmount::contains)) continue
                var digitsSource = match.groupValues[1].replace(" ", "")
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

        private fun iso(millis: Long): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))

        private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

        fun enabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            return !TextUtils.isEmpty(flat) && flat.split(':').any {
                it.equals(android.content.ComponentName(context, DanaPaymentListener::class.java).flattenToString(), true)
            }
        }
    }
}

private data class QueuedPayment(val eventId: String, val payload: JSONObject)


private object PaymentEventQueue {
    private val lock = Any()
    private const val TAG = "PaymentEventQueue"

    fun enqueue(context: Context, ownerHash: String, payload: JSONObject) = synchronized(lock) {
        val entries = read(context)
        val now = System.currentTimeMillis()
        val fresh = mutableListOf<JSONObject>()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            if (now - item.optLong("queued_at", 0) > 24L * 60 * 60 * 1000) continue
            if (item.optString("owner_hash") != ownerHash) continue
            if (item.optJSONObject("payload")?.optString("event_id") == payload.optString("event_id")) continue
            fresh += item
        }
        fresh += JSONObject().put("owner_hash", ownerHash).put("queued_at", now).put("payload", payload)
        save(context, JSONArray(fresh.takeLast(100)))
    }

    fun pending(context: Context, ownerHash: String): List<QueuedPayment> = synchronized(lock) {
        val entries = read(context)
        val now = System.currentTimeMillis()
        val keep = mutableListOf<JSONObject>()
        val result = mutableListOf<QueuedPayment>()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            val event = item.optJSONObject("payload") ?: continue
            val id = event.optString("event_id")
            if (now - item.optLong("queued_at", 0) > 24L * 60 * 60 * 1000) continue
            if (item.optString("owner_hash") != ownerHash || id.isBlank()) continue
            keep += item
            result += QueuedPayment(id, event)
        }
        save(context, JSONArray(keep.takeLast(100)))
        result
    }

    fun remove(context: Context, eventId: String) = synchronized(lock) {
        val entries = read(context)
        val keep = (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }
            .filter { it.optJSONObject("payload")?.optString("event_id") != eventId }
        save(context, JSONArray(keep))
    }

    private fun read(context: Context): JSONArray {
        val prefs = context.getSharedPreferences("payment_listener_queue", Context.MODE_PRIVATE)
        val encrypted = prefs.getString("events_enc", null) ?: return JSONArray()
        val decrypted = runCatching { CloudSync.decryptLocal(encrypted) }
            .onFailure { Log.w(TAG, "Decrypt antrean pembayaran gagal; antrean diabaikan sampai kunci siap", it) }
            .getOrNull()
        if (decrypted == null) {

            return JSONArray()
        }
        return runCatching { JSONArray(decrypted) }
            .onFailure { Log.w(TAG, "JSON antrean pembayaran rusak, mereset antrean", it) }
            .getOrElse {

                prefs.edit().remove("events_enc").apply()
                JSONArray()
            }
    }

    private fun save(context: Context, entries: JSONArray) {
        val prefs = context.getSharedPreferences("payment_listener_queue", Context.MODE_PRIVATE)
        if (entries.length() == 0) {
            prefs.edit().remove("events_enc").apply()
            return
        }
        val encrypted = runCatching { CloudSync.encryptLocal(entries.toString()) }
            .onFailure { Log.e(TAG, "Encrypt antrean pembayaran gagal", it) }
            .getOrNull()
        if (encrypted != null) {
            prefs.edit().putString("events_enc", encrypted).apply()
        }
    }
}
