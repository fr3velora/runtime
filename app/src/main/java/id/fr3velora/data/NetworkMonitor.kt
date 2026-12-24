package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.Inet4Address
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.roundToInt

internal fun readConn(ctx: Context): ConnInfo {
    val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return ConnInfo()
    val net = cm.activeNetwork ?: return ConnInfo()
    val caps = cm.getNetworkCapabilities(net) ?: return ConnInfo()
    val lp = cm.getLinkProperties(net)

    val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    val type = when {
        isWifi -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Seluler"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "Lainnya"
    }

    val addrs = lp?.linkAddresses?.map { it.address }.orEmpty()
    val ip = (addrs.firstOrNull { it is Inet4Address && !it.isLoopbackAddress } ?: addrs.firstOrNull())
        ?.hostAddress.orEmpty().ifBlank { "—" }
    val dns = lp?.dnsServers?.joinToString(", ") { it.hostAddress.orEmpty() }.orEmpty().ifBlank { "—" }

    var link = -1
    var rssi = 0
    var band = "—"
    if (isWifi) {
        runCatching {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val wi = wm.connectionInfo
            if (wi != null) {
                link = wi.linkSpeed
                rssi = wi.rssi
                val f = wi.frequency
                band = when {
                    f in 2400..2500 -> "2.4 GHz"
                    f in 4900..5900 -> "5 GHz"
                    f >= 5925 -> "6 GHz"
                    else -> "—"
                }
            }
        }
    }

    return ConnInfo(
        online = true,
        type = type,
        localIp = ip,
        dns = dns,
        linkMbps = link,
        signalDbm = rssi,
        bandLabel = band,
        downKbps = caps.linkDownstreamBandwidthKbps,
        upKbps = caps.linkUpstreamBandwidthKbps,
        metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
    )
}

internal fun readDevice(ctx: Context): DeviceInfo {
    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }

    val st = StatFs(Environment.getDataDirectory().path)
    val storTotal = st.blockCountLong * st.blockSizeLong
    val storFree = st.availableBlocksLong * st.blockSizeLong

    val bi = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val lvl = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = bi?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val pct = if (lvl >= 0 && scale > 0) lvl * 100 / scale else -1
    val temp = (bi?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
    val status = bi?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

    val dm = ctx.resources.displayMetrics
    val hz = runCatching {
        ctx.getSystemService(DisplayManager::class.java).getDisplay(0).refreshRate.roundToInt()
    }.getOrDefault(0)

    val up = SystemClock.elapsedRealtime() / 1000
    val uptime = "${up / 86400}h ${up % 86400 / 3600}j ${up % 3600 / 60}m"

    val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    val model = Build.MODEL
    return DeviceInfo(
        name = if (model.startsWith(Build.MANUFACTURER, ignoreCase = true)) model else "$maker $model",
        android = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
        hardware = Build.HARDWARE,
        abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "—",
        cores = Runtime.getRuntime().availableProcessors(),
        ramTotal = mi.totalMem,
        ramFree = mi.availMem,
        storTotal = storTotal,
        storFree = storFree,
        battPct = pct,
        battTemp = temp,
        charging = charging,
        screen = "${dm.widthPixels} × ${dm.heightPixels} px · ${dm.densityDpi} dpi",
        refresh = hz,
        uptime = uptime,
    )
}

internal const val CF = "https://speed.cloudflare.com"

internal suspend fun fetchMeta(): JSONObject? = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL("$CF/meta").openConnection() as HttpURLConnection
        c.connectTimeout = 4000
        c.readTimeout = 4000
        try {
            JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}

internal suspend fun measurePing(): List<Int> = withContext(Dispatchers.IO) {
    val out = mutableListOf<Int>()
    repeat(7) { i ->
        val t0 = SystemClock.elapsedRealtime()
        val ok = runCatching {
            val c = URL("$CF/__down?bytes=0").openConnection() as HttpURLConnection
            c.connectTimeout = 4000
            c.readTimeout = 4000
            c.inputStream.use { it.readBytes() }
        }.isSuccess
        if (ok && i > 0) out += (SystemClock.elapsedRealtime() - t0).toInt()
    }
    out
}

internal suspend fun measureDown(onLive: (Float) -> Unit): Float = coroutineScope {
    val total = AtomicLong(0)
    val failure = AtomicReference<Throwable?>(null)
    val t0 = SystemClock.elapsedRealtime()
    val jobs = List(3) {
        launch(Dispatchers.IO) {
            try {
                val c = URL("$CF/__down?bytes=20000000").openConnection() as HttpURLConnection
                c.connectTimeout = 5000
                c.readTimeout = 8000
                try {
                    val code = c.responseCode
                    if (code !in 200..299) throw IOException("Server unduh mengembalikan HTTP $code")
                    c.inputStream.use { ins ->
                        val buf = ByteArray(32768)
                        while (isActive) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            total.addAndGet(n.toLong())
                        }
                    }
                } finally {
                    c.disconnect()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                failure.compareAndSet(null, e)
            }
        }
    }
    var last = 0L
    var lastT = t0
    while (jobs.any { it.isActive } && failure.get() == null && SystemClock.elapsedRealtime() - t0 < 8000) {
        delay(200)
        val now = SystemClock.elapsedRealtime()
        val b = total.get()
        onLive((b - last) * 8f / 1_000_000f / ((now - lastT) / 1000f))
        last = b
        lastT = now
    }
    val transferFailure = failure.get()
    jobs.forEach { it.cancel() }
    if (transferFailure != null) throw IOException("Tes unduh gagal: ${transferFailure.message ?: transferFailure.javaClass.simpleName}", transferFailure)
    if (total.get() == 0L) throw IOException("Tes unduh tidak menerima data dari server")
    val dt = max(0.2f, (SystemClock.elapsedRealtime() - t0) / 1000f)
    total.get() * 8f / 1_000_000f / dt
}

internal suspend fun measureUp(onLive: (Float) -> Unit): Float = coroutineScope {
    val total = AtomicLong(0)
    val failure = AtomicReference<Throwable?>(null)
    val t0 = SystemClock.elapsedRealtime()
    val size = 6_000_000
    val jobs = List(3) {
        launch(Dispatchers.IO) {
            try {
                val c = URL("$CF/__up").openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 5000
                c.readTimeout = 8000
                c.setFixedLengthStreamingMode(size)
                try {
                    c.outputStream.use { os ->
                        val buf = ByteArray(32768)
                        var sent = 0
                        while (isActive && sent < size) {
                            val n = minOf(buf.size, size - sent)
                            os.write(buf, 0, n)
                            sent += n
                            total.addAndGet(n.toLong())
                        }
                    }
                    val code = c.responseCode
                    if (code !in 200..299) throw IOException("Server unggah mengembalikan HTTP $code")
                    c.inputStream.use { it.readBytes() }
                } finally {
                    c.disconnect()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                failure.compareAndSet(null, e)
            }
        }
    }
    var last = 0L
    var lastT = t0
    while (jobs.any { it.isActive } && failure.get() == null && SystemClock.elapsedRealtime() - t0 < 7000) {
        delay(200)
        val now = SystemClock.elapsedRealtime()
        val b = total.get()
        onLive((b - last) * 8f / 1_000_000f / ((now - lastT) / 1000f))
        last = b
        lastT = now
    }
    val transferFailure = failure.get()
    jobs.forEach { it.cancel() }
    if (transferFailure != null) throw IOException("Tes unggah gagal: ${transferFailure.message ?: transferFailure.javaClass.simpleName}", transferFailure)
    if (total.get() == 0L) throw IOException("Tes unggah tidak mengirim data ke server")
    val dt = max(0.2f, (SystemClock.elapsedRealtime() - t0) / 1000f)
    total.get() * 8f / 1_000_000f / dt
}
