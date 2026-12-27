package id.fr3velora.data
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.content.Context
import android.util.Log
import id.fr3velora.CloudSync
import id.fr3velora.DiagnosticsLog
import id.fr3velora.PopupNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL


internal object ServerEventStream {
    private const val BASE = "https://fr3velora.xyz"
    private const val EVENTS_PATH = "/api/device/events"
    private val allowedTypes = setOf(
        "transaction.created",
        "transaction.updated",
        "transaction.expired",
        "transaction.cancelled",
        "broadcast.info",
    )
    private val withdrawalText = Regex("(?i)\\b(withdraw|withdrawal|penarikan otomatis|auto.?transfer|transfer otomatis)\\b")

    fun start(scope: CoroutineScope, context: Context, deviceKey: String): Job = scope.launch(Dispatchers.IO) {
        var backoffMs = 1_000L
        while (currentCoroutineContext().isActive && CloudSync.deviceKey(context) == deviceKey) {
            try {
                listenOnce(context, deviceKey)
                backoffMs = 1_000L
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                DiagnosticsLog.write("CloudSync", "Aliran notifikasi server terputus; mencoba lagi", error)
                Log.w("ServerEventStream", "SSE terputus; mencoba lagi", error)
            }
            if (currentCoroutineContext().isActive && CloudSync.deviceKey(context) == deviceKey) {
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
            }
        }
    }

    private suspend fun listenOnce(context: Context, deviceKey: String) {
        val connection = (URL(BASE + EVENTS_PATH).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 35_000
            setRequestProperty("Accept", "text/event-stream")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("X-Device-Key", deviceKey)
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("SSE server membalas HTTP ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val data = StringBuilder()
                while (currentCoroutineContext().isActive && CloudSync.deviceKey(context) == deviceKey) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) {
                        if (data.isNotEmpty()) {
                            deliver(context, data.toString())
                            data.setLength(0)
                        }
                    } else if (line.startsWith("data:")) {
                        if (data.isNotEmpty()) data.append('\n')
                        data.append(line.removePrefix("data:").trimStart())
                        if (data.length > 16_384) data.setLength(0)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun deliver(context: Context, raw: String) {
        val message = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val type = message.optString("type")
        if (type !in allowedTypes) return
        if (type == "transaction.updated" && message.optString("status") !in setOf("paid", "expired", "cancelled")) return

        val title = message.optString("title").clean(120)
        val body = message.optString("body").clean(700)
        val key = message.optString("key").clean(180)
        val speech = message.optString("tts_text").clean(400)
        if (title.isBlank() || body.isBlank() || key.isBlank()) return
        if (withdrawalText.containsMatchIn("$title\n$body\n$speech")) return

        withContext(Dispatchers.Main) {
            PopupNotification.showServerEvent(context, type, key, title, body, speech)
        }
    }

    private fun String.clean(maxLength: Int): String =
        filter { it == '\n' || it == '\t' || it >= ' ' && it != '\u007f' }.trim().take(maxLength)
}
