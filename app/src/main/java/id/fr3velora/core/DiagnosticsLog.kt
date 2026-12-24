package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors


object DiagnosticsLog {
    private const val TAG = "Fr3veloraDiagnostics"
    private const val RELATIVE_DIR = "Download/log"
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "fr3velora-diagnostics").apply { isDaemon = true } }
    @Volatile private var appContext: Context? = null
    private val lock = Any()
    private val persistLock = Any()
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US)
    private val fileStamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)
    @Volatile private var activeFileName: String? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        synchronized(lock) {
            if (activeFileName == null) activeFileName = "errors-${fileStamp.format(Date())}.txt"
        }
    }

    fun write(category: String, message: String, throwable: Throwable? = null) {
        val ctx = appContext ?: return
        val text = synchronized(lock) {
            buildString {
                append('[').append(stamp.format(Date())).append("] [").append(category.take(40)).append("] ")
                append(sanitize(message).take(8_000)).append('\n')
                if (throwable != null) append(sanitize(Log.getStackTraceString(throwable)).take(24_000)).append('\n')
            }
        }
        runCatching { io.execute { persist(ctx, text) } }
            .onFailure { Log.e(TAG, "Gagal antrekan tulis log", it) }
    }


    fun error(tag: String, message: String, throwable: Throwable? = null) {
        Log.e(tag, message, throwable)
        ErrorBus.report(Src.SYSTEM, "$tag: $message", throwable = throwable)
    }


    fun writeCrash(context: Context, threadName: String, throwable: Throwable) {
        val text = buildString {
            append('[').append(stamp.format(Date())).append("] [FATAL] Uncaught exception pada thread ")
                .append(sanitize(threadName)).append('\n')
            append(sanitize(Log.getStackTraceString(throwable)).take(48_000)).append('\n')
        }
        runCatching { persist(context.applicationContext, text) }
            .onFailure { Log.e(TAG, "Gagal menyimpan crash log", it) }
    }

    private fun persist(context: Context, text: String) {
        synchronized(persistLock) {
        var privateSaved = false
        runCatching {
            val privateDir = File(context.filesDir, "diagnostics").apply { mkdirs() }
            File(privateDir, currentFileName()).appendText(text, Charsets.UTF_8)
            privateSaved = true
        }.onFailure { Log.e(TAG, "Gagal menyimpan log privat", it) }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) appendMediaStore(context, text)
            else appendLegacy(text)
        }.onFailure { Log.w(TAG, "Ekspor Download tidak tersedia; cadangan privat=${privateSaved}", it) }
        }
    }

    private fun appendMediaStore(context: Context, text: String) {
        val name = currentFileName()
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
        val existing: Uri? = context.contentResolver.query(
            collection, projection, selection, arrayOf(name, "$RELATIVE_DIR/"), null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) Uri.withAppendedPath(collection, cursor.getLong(0).toString()) else null
        }
        val uri = existing ?: context.contentResolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$RELATIVE_DIR/")
        }) ?: error("MediaStore menolak membuat file log")
        context.contentResolver.openOutputStream(uri, if (existing == null) "w" else "wa")
            ?.bufferedWriter(Charsets.UTF_8)?.use { it.write(text) }
            ?: error("OutputStream file log tidak tersedia")
    }

    @Suppress("DEPRECATION")
    private fun appendLegacy(text: String) {
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "log")
        if (!folder.exists() && !folder.mkdirs()) error("Folder Download tidak dapat dibuat")
        File(folder, currentFileName()).appendText(text, Charsets.UTF_8)
    }

    private fun currentFileName(): String = activeFileName ?: synchronized(lock) {
        activeFileName ?: "errors-${fileStamp.format(Date())}.txt".also { activeFileName = it }
    }

    fun redact(value: String): String = sanitize(value)

    private fun sanitize(value: String): String = value
        .replace(Regex("(?i)(authorization\\s*[:=]\\s*bearer\\s+)\\S+"), "$1[REDACTED]")
        .replace(Regex("(?i)(access[_-]?token|refresh[_-]?token|password|secret|api[_-]?key)(\\s*[:=]\\s*)[^\\s,;]+"), "$1$2[REDACTED]")
}
