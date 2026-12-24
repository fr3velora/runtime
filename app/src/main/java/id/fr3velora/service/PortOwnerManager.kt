package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.os.Process
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.file.Files

internal sealed interface PortReleaseResult {
    data object Free : PortReleaseResult
    data class Released(val processCount: Int) : PortReleaseResult
    data object InUseByOther : PortReleaseResult
    data class Failed(val detail: String) : PortReleaseResult
}

internal object PortOwnerManager {
    suspend fun releaseIfOwned(port: Int, sessions: List<TermSession>): PortReleaseResult =
        withContext(Dispatchers.IO) {
            runCatching { releaseBlocking(port, sessions) }
                .getOrElse { PortReleaseResult.Failed(it.message ?: it.javaClass.simpleName) }
        }

    private fun releaseBlocking(port: Int, sessions: List<TermSession>): PortReleaseResult {
        val initialInodes = listenerInodes(port)
        if (initialInodes.isEmpty()) {
            return if (canBind(port)) PortReleaseResult.Free else PortReleaseResult.InUseByOther
        }

        val roots = sessions.mapNotNull { it.shellPid().takeIf { pid -> pid > 0 } }.toSet()
        if (roots.isEmpty()) return PortReleaseResult.InUseByOther

        val initialOwners = ownersOf(initialInodes)
        if (!allOwnedByTerminal(initialInodes, initialOwners, roots)) return PortReleaseResult.InUseByOther
        val owners = initialOwners.values.flatten().toSet()
        owners.forEach { Os.kill(it, OsConstants.SIGTERM) }
        Thread.sleep(1_000)

        val remaining = listenerInodes(port)
        if (remaining.isNotEmpty()) {
            val remainingOwners = ownersOf(remaining)
            if (!allOwnedByTerminal(remaining, remainingOwners, roots)) return PortReleaseResult.InUseByOther
            remainingOwners.values.flatten().toSet().forEach { Os.kill(it, OsConstants.SIGKILL) }
            Thread.sleep(250)
        }

        return if (listenerInodes(port).isEmpty() && canBind(port)) {
            PortReleaseResult.Released(owners.size)
        } else {
            PortReleaseResult.Failed("Proses Fr3velora sudah dihentikan, tetapi port $port belum bebas")
        }
    }

    private fun allOwnedByTerminal(
        inodes: Set<String>,
        ownersByInode: Map<String, Set<Int>>,
        roots: Set<Int>,
    ): Boolean {
        if (inodes.any { ownersByInode[it].isNullOrEmpty() }) return false
        val owners = ownersByInode.values.flatten().toSet()
        return owners.isNotEmpty() && owners.all { pid ->
            processUid(pid) == Process.myUid() && isSessionDescendant(pid, roots)
        }
    }

    private fun listenerInodes(port: Int): Set<String> {
        val found = LinkedHashSet<String>()
        listOf("/proc/net/tcp", "/proc/net/tcp6").forEach { path ->
            val file = File(path)
            if (!file.canRead()) return@forEach
            runCatching {
                file.useLines { lines ->
                    lines.drop(1).forEach lineLoop@{ line ->
                        val fields = line.trim().split(Regex("\\s+"))
                        if (fields.size < 10 || fields[3] != "0A") return@lineLoop
                        val localPort = fields[1].substringAfterLast(':').toIntOrNull(16)
                        if (localPort == port && fields[9] != "0") found += fields[9]
                    }
                }
            }
        }
        return found
    }

    private fun ownersOf(inodes: Set<String>): Map<String, Set<Int>> {
        val found = inodes.associateWith { LinkedHashSet<Int>() }.toMutableMap()
        if (inodes.isEmpty()) return found
        for (entry in File("/proc").listFiles().orEmpty()) {
            val pid = entry.name.toIntOrNull() ?: continue
            for (fd in File(entry, "fd").listFiles().orEmpty()) {
                val target = runCatching { Files.readSymbolicLink(fd.toPath()).toString() }.getOrNull() ?: continue
                val inode = SOCKET_LINK.matchEntire(target)?.groupValues?.getOrNull(1) ?: continue
                found[inode]?.add(pid)
            }
        }
        return found
    }

    private fun processUid(pid: Int): Int? = runCatching {
        File("/proc/$pid/status").useLines { lines ->
            lines.firstOrNull { it.startsWith("Uid:") }
                ?.trim()?.split(Regex("\\s+"))?.getOrNull(1)?.toIntOrNull()
        }
    }.getOrNull()

    private fun isSessionDescendant(pid: Int, shellRoots: Set<Int>): Boolean {
        var current = pid
        repeat(64) {
            if (current in shellRoots) return true
            val parent = runCatching {
                File("/proc/$current/status").useLines { lines ->
                    lines.firstOrNull { it.startsWith("PPid:") }
                        ?.substringAfter(':')?.trim()?.toIntOrNull()
                }
            }.getOrNull() ?: return false
            if (parent <= 1 || parent == current) return false
            current = parent
        }
        return false
    }

    private fun canBind(port: Int): Boolean = runCatching {
        ServerSocket().use { socket ->
            socket.reuseAddress = false
            socket.bind(InetSocketAddress("0.0.0.0", port))
        }
        true
    }.getOrDefault(false)

    private val SOCKET_LINK = Regex("socket:\\[(\\d+)]")
}
