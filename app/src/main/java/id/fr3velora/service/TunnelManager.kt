package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.coroutines.coroutineContext
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class TunnelManager(private val ctx: Context, private val scope: CoroutineScope) {

    private var job: Job? = null
    @Volatile private var proc: Process? = null
    private val activeConns = ConcurrentHashMap.newKeySet<Int>()
    private var everConnected = false
    private var lastPopupError = ""
    private var lastPopupErrorAt = 0L
    private val procLock = Any()

    fun start(token: String) {
        stop()
        job = scope.launch(Dispatchers.IO) { runLoop(token) }
    }

    fun stop() {
        val old = synchronized(procLock) {
            job?.cancel()
            job = null
            proc.also { proc = null }
        }

        old?.let { thread(name = "tunnel-kill") { terminate(it) } }
        HostState.tunnel.value = TunnelStatus.STOPPED
    }

    private fun terminate(p: Process) {
        p.destroy()
        if (!p.waitFor(3, TimeUnit.SECONDS)) p.destroyForcibly()
    }

    private suspend fun runLoop(token: String) {
        val bin = RuntimePayloads.resolveCloudflared(ctx)
        if (bin == null || !bin.isFile) {
            HostState.tunnel.value = TunnelStatus.NO_BINARY
            LogBus.log(
                Src.TUNNEL,
                "cloudflared belum terpasang. Buka Dashboard → Pasang semua data (atau set RuntimePayloads.CLOUDFLARED_URL).",
                true,
            )
            return
        }
        var attempt = 0
        while (coroutineContext.isActive) {
            HostState.tunnel.value = if (attempt == 0) TunnelStatus.STARTING else TunnelStatus.RECONNECTING
            activeConns.clear()
            everConnected = false

            val cmd = buildList {
                add(bin.absolutePath)
                add("tunnel")
                add("--no-autoupdate")

                add("--protocol"); add("http2")
                resolveEdge().forEach { add("--edge"); add(it) }
                add("run")
            }
            val pb = ProcessBuilder(cmd).redirectErrorStream(true).directory(ctx.filesDir)
            pb.environment().apply {
                put("TUNNEL_TOKEN", token)
                put("HOME", ctx.filesDir.absolutePath)
                put("TMPDIR", ctx.cacheDir.absolutePath)
            }

            val startedAt = System.currentTimeMillis()
            try {
                val p = pb.start()
                val context = coroutineContext
                val accepted = synchronized(procLock) {
                    context.isActive.also { if (it) proc = p }
                }
                if (!accepted) {
                    terminate(p)
                    break
                }
                LogBus.log(Src.TUNNEL, "cloudflared dimulai")
                try {
                    p.inputStream.bufferedReader().forEachLine { handleLine(it) }
                    val code = p.waitFor()
                    if (coroutineContext.isActive) logTunnelFailure("cloudflared berhenti (exit $code)")
                } finally {


                    if (p.isAlive) terminate(p)
                }
            } catch (e: IOException) {
                if (coroutineContext.isActive) logTunnelFailure("Proses gagal/terputus: ${e.message}")
            }

            if (!coroutineContext.isActive) break
            if (System.currentTimeMillis() - startedAt > 60_000) attempt = 0
            attempt++
            HostState.tunnel.value = TunnelStatus.RECONNECTING
            val waitMs = minOf(5_000L shl minOf(attempt - 1, 4), 60_000L)
            LogBus.log(Src.TUNNEL, "Restart otomatis dalam ${waitMs / 1000} detik…")
            delay(waitMs)
        }
    }

    private fun resolveEdge(): List<String> {
        val out = linkedSetOf<String>()
        for (host in listOf("region1.v2.argotunnel.com", "region2.v2.argotunnel.com")) {
            try {
                InetAddress.getAllByName(host)
                    .filterIsInstance<Inet4Address>()
                    .forEach { out.add("${it.hostAddress}:7844") }
            } catch (e: Exception) {
                LogBus.log(Src.TUNNEL, "DNS $host gagal: ${e.message}")
            }
        }
        if (out.isEmpty()) {
            LogBus.log(Src.TUNNEL, "IP edge tidak berhasil di-resolve; cloudflared memakai DNS bawaannya")
        } else {
            LogBus.log(Src.TUNNEL, "Edge Cloudflare: ${out.size} alamat")
        }
        return out.toList()
    }

    private fun handleLine(raw: String) {
        val line = raw.replace(TS, "")


        if (isActionableTunnelError(line)) logTunnelFailure(line)
        else LogBus.log(Src.TUNNEL, line)
        val idx = CONN_INDEX.find(line)?.groupValues?.get(1)?.toIntOrNull()
        when {
            "Registered tunnel connection" in line && idx != null -> {
                activeConns.add(idx)
                everConnected = true
                HostState.tunnel.value = TunnelStatus.CONNECTED
            }
            "Unregistered tunnel connection" in line && idx != null -> {
                activeConns.remove(idx)
                if (everConnected && activeConns.isEmpty()) HostState.tunnel.value = TunnelStatus.RECONNECTING
            }
        }
    }

    private fun isActionableTunnelError(line: String): Boolean {
        val normalized = line.lowercase()
        if (line.startsWith("FTL")) return true
        return listOf(
            "authentication failed",
            "invalid tunnel credentials",
            "tunnel credentials are invalid",
            "tunnel not found",
            "failed to connect to edge",
            "unable to establish connection",
            "unable to reach the origin service",
        ).any(normalized::contains)
    }

    @Synchronized
    private fun logTunnelFailure(message: String) {
        val now = System.currentTimeMillis()


        if (message == lastPopupError && now - lastPopupErrorAt < 60_000L) {
            LogBus.log(Src.TUNNEL, message)
            return
        }
        lastPopupError = message
        lastPopupErrorAt = now
        LogBus.log(Src.TUNNEL, message, true)
    }

    private companion object {
        val TS = Regex("^\\d{4}-\\d{2}-\\d{2}T\\S+\\s+")
        val CONN_INDEX = Regex("connIndex=(\\d+)")
    }
}
