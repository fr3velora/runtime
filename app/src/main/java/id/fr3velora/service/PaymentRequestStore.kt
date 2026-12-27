package id.fr3velora.service

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

internal enum class PaymentRequestStatus(val label: String) {
    PENDING("TERTUNDA"),
    SUCCESS("SUKSES"),
    CANCELLED("DIBATALKAN"),
}

internal enum class PaymentConfirmMode(val label: String) {
    NONE("-"),
    AUTO_NOTIF("Notifikasi Otomatis"),
    MANUAL("Manual"),
}

internal data class PaymentRequestItem(
    val id: String,
    val amount: Long,
    val walletLabel: String,
    val note: String,
    val status: PaymentRequestStatus,
    val confirmMode: PaymentConfirmMode,
    val createdAt: Long,
    val updatedAt: Long,
)

internal data class PaymentSummary(
    val totalRevenue: Long = 0L,
    val totalRequests: Int = 0,
    val pendingCount: Int = 0,
    val pendingAmount: Long = 0L,
    val successCount: Int = 0,
    val cancelledCount: Int = 0,
)

internal object PaymentRequestStore {
    private const val PREFS = "payment_request_ledger"
    private const val KEY = "requests_json"
    private const val MAX_ITEMS = 200
    private val lock = Any()

    private val _items = MutableStateFlow<List<PaymentRequestItem>>(emptyList())
    val items: StateFlow<List<PaymentRequestItem>> = _items.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            _items.value = readFromPrefs(context)
            loaded = true
        }
    }

    fun refresh(context: Context) {
        synchronized(lock) {
            _items.value = readFromPrefs(context)
            loaded = true
        }
    }

    fun createRequest(
        context: Context,
        amount: Long,
        walletLabel: String,
        note: String,
        customId: String = "",
    ): PaymentRequestItem {
        val now = System.currentTimeMillis()
        val id = customId.trim().ifBlank { generateRequestId(now) }
        val item = PaymentRequestItem(
            id = id,
            amount = amount.coerceAtLeast(1L),
            walletLabel = walletLabel.ifBlank { "DANA" },
            note = note.trim(),
            status = PaymentRequestStatus.PENDING,
            confirmMode = PaymentConfirmMode.NONE,
            createdAt = now,
            updatedAt = now,
        )
        synchronized(lock) {
            val current = readFromPrefs(context).toMutableList()
            current.add(0, item)
            val trimmed = current.take(MAX_ITEMS)
            saveToPrefs(context, trimmed)
            _items.value = trimmed
            loaded = true
        }
        return item
    }

    fun markManualSuccess(context: Context, requestId: String): PaymentRequestItem? =
        updateStatus(context, requestId, PaymentRequestStatus.SUCCESS, PaymentConfirmMode.MANUAL)

    fun markManualCancelled(context: Context, requestId: String): PaymentRequestItem? =
        updateStatus(context, requestId, PaymentRequestStatus.CANCELLED, PaymentConfirmMode.MANUAL)

    fun recordIncomingNotification(
        context: Context,
        amount: Long,
        walletPackage: String,
        eventId: String,
    ): PaymentRequestItem {
        val walletLabel = PaymentListenerPrefs.knownWallets[walletPackage] ?: walletPackage
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val current = readFromPrefs(context).toMutableList()
            val matchIndex = current.indexOfFirst {
                it.status == PaymentRequestStatus.PENDING && it.amount == amount
            }
            val result = if (matchIndex >= 0) {
                val updated = current[matchIndex].copy(
                    status = PaymentRequestStatus.SUCCESS,
                    confirmMode = PaymentConfirmMode.AUTO_NOTIF,
                    walletLabel = walletLabel,
                    updatedAt = now,
                )
                current[matchIndex] = updated
                updated
            } else {
                val shortId = "PAY-${eventId.take(6).uppercase(Locale.ROOT)}"
                val created = PaymentRequestItem(
                    id = shortId,
                    amount = amount,
                    walletLabel = walletLabel,
                    note = "Pembayaran masuk otomatis",
                    status = PaymentRequestStatus.SUCCESS,
                    confirmMode = PaymentConfirmMode.AUTO_NOTIF,
                    createdAt = now,
                    updatedAt = now,
                )
                current.add(0, created)
                created
            }
            val trimmed = current.take(MAX_ITEMS)
            saveToPrefs(context, trimmed)
            _items.value = trimmed
            loaded = true
            return result
        }
    }

    fun deleteRequest(context: Context, requestId: String) {
        synchronized(lock) {
            val current = readFromPrefs(context).filterNot { it.id == requestId }
            saveToPrefs(context, current)
            _items.value = current
            loaded = true
        }
    }

    fun clearHistory(context: Context) {
        synchronized(lock) {
            val keepPending = readFromPrefs(context).filter { it.status == PaymentRequestStatus.PENDING }
            saveToPrefs(context, keepPending)
            _items.value = keepPending
            loaded = true
        }
    }

    fun summarize(list: List<PaymentRequestItem>): PaymentSummary {
        var revenue = 0L
        var pendingCount = 0
        var pendingAmount = 0L
        var successCount = 0
        var cancelledCount = 0
        for (item in list) {
            when (item.status) {
                PaymentRequestStatus.SUCCESS -> {
                    revenue += item.amount
                    successCount++
                }
                PaymentRequestStatus.PENDING -> {
                    pendingCount++
                    pendingAmount += item.amount
                }
                PaymentRequestStatus.CANCELLED -> cancelledCount++
            }
        }
        return PaymentSummary(
            totalRevenue = revenue,
            totalRequests = list.size,
            pendingCount = pendingCount,
            pendingAmount = pendingAmount,
            successCount = successCount,
            cancelledCount = cancelledCount,
        )
    }

    fun formatRupiah(amount: Long): String {
        val nf = NumberFormat.getIntegerInstance(Locale("id", "ID"))
        return "Rp ${nf.format(amount)}"
    }

    fun formatTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID"))
        return sdf.format(Date(millis))
    }

    private fun updateStatus(
        context: Context,
        requestId: String,
        newStatus: PaymentRequestStatus,
        confirmMode: PaymentConfirmMode,
    ): PaymentRequestItem? {
        synchronized(lock) {
            val current = readFromPrefs(context).toMutableList()
            val idx = current.indexOfFirst { it.id == requestId }
            if (idx < 0) return null
            val updated = current[idx].copy(
                status = newStatus,
                confirmMode = confirmMode,
                updatedAt = System.currentTimeMillis(),
            )
            current[idx] = updated
            saveToPrefs(context, current)
            _items.value = current
            loaded = true
            return updated
        }
    }

    private fun generateRequestId(now: Long): String {
        val stamp = SimpleDateFormat("MMdd", Locale.US).format(Date(now))
        val rand = Random.nextInt(1000, 9999)
        return "REQ-$stamp-$rand"
    }

    private fun readFromPrefs(context: Context): List<PaymentRequestItem> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
            ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<PaymentRequestItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isBlank()) continue
            val status = runCatching {
                PaymentRequestStatus.valueOf(obj.optString("status", PaymentRequestStatus.PENDING.name))
            }.getOrDefault(PaymentRequestStatus.PENDING)
            val mode = runCatching {
                PaymentConfirmMode.valueOf(obj.optString("confirm_mode", PaymentConfirmMode.NONE.name))
            }.getOrDefault(PaymentConfirmMode.NONE)
            out += PaymentRequestItem(
                id = id,
                amount = obj.optLong("amount", 0L),
                walletLabel = obj.optString("wallet", "DANA"),
                note = obj.optString("note", ""),
                status = status,
                confirmMode = mode,
                createdAt = obj.optLong("created_at", 0L),
                updatedAt = obj.optLong("updated_at", 0L),
            )
        }
        return out
    }

    private fun saveToPrefs(context: Context, list: List<PaymentRequestItem>) {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("amount", item.amount)
                    .put("wallet", item.walletLabel)
                    .put("note", item.note)
                    .put("status", item.status.name)
                    .put("confirm_mode", item.confirmMode.name)
                    .put("created_at", item.createdAt)
                    .put("updated_at", item.updatedAt),
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, arr.toString())
            .apply()
    }
}
