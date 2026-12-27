package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

internal const val FVX_PROMPT_FN = """NL=@(printf '\nx'); NL=@{NL%x}
__fvx() {
  d=@PWD
  while [ -n "@d" ]; do
    if [ -f "@d/.git/HEAD" ]; then
      read -r h < "@d/.git/HEAD"
      case "@h" in
        "ref: refs/heads/"*) b=@{h#ref: refs/heads/} ;;
        *) b=@{h%@{h#???????}} ;;
      esac
      printf ' \033[38;5;240mgit:\033[38;5;141m%s' "@b"
      break
    fi
    d=@{d%/*}
  done
  if [ "@1" -gt 0 ] 2>/dev/null; then printf ' \033[38;5;196m✘ %s' "@1"; fi
}
"""

internal fun fvxPs1(open: String, close: String, path: String): String {
    fun c(code: String) = "$open\u001b[${code}m$close"
    return c("@((0*(S=@?)))") +
        c("38;5;240") + "╭─ " + c("1;38;5;252") + path + c("0") +
        "@(__fvx @S)" + "@{NL}" +
        c("38;5;240") + "╰─" + c("1;38;5;@((252-56*(S>0)))") + "❯" + c("0") + " "
}

internal object TermEnv {

    fun home(ctx: Context): File = File(ctx.filesDir, "home").apply { mkdirs() }
    fun stateDir(ctx: Context): File = File(ctx.filesDir, "term").apply { mkdirs() }
    fun siteDir(ctx: Context): File = File(ctx.filesDir, "site")

    fun busybox(ctx: Context): File = File(ctx.applicationInfo.nativeLibraryDir, "libbusybox.so")


    fun muslLoader(ctx: Context): File = File(ctx.applicationInfo.nativeLibraryDir, "libmusl.so")

    private fun rcText(): String = """
        S=0
        export PS1='${fvxPs1("\u0001", "\u0001", "@{PWD/#@HOME/~}")}'
        alias ll='ls -la'
        alias la='ls -A'
        alias root='cd "@SITE"'
        if [ -x "@FVX_BB" ] && [ -x "@FVX_LD" ]; then
          for a in @("@FVX_LD" --argv0 busybox "@FVX_BB" --list); do
            case "@a" in
              sh|ash|bash|su|login|getty|init|reboot|poweroff|halt) ;;
              *[!a-zA-Z0-9_-]*) ;;
              *) command -v "@a" >/dev/null 2>&1 || alias "@a='@FVX_LD' --argv0 busybox '@FVX_BB' @a" ;;
            esac
          done
        fi
    """.trimIndent().plus("\n$FVX_PROMPT_FN").replace('@', '$') + "\n"

    fun env(ctx: Context): List<String> {
        val home = home(ctx)
        val rc = File(stateDir(ctx), "rc.sh")
        runCatching { rc.writeText(rcText()) }
        val basePath = System.getenv("PATH") ?: "/system/bin:/system/xbin"
        return listOf(
            "HOME=${home.absolutePath}",
            "PATH=${File(home, "bin").absolutePath}:$basePath",
            "TERM=xterm-256color",
            "COLORTERM=truecolor",
            "LANG=en_US.UTF-8",
            "TMPDIR=${ctx.cacheDir.absolutePath}",
            "ENV=${rc.absolutePath}",
            "SITE=${siteDir(ctx).absolutePath}",
            "FVX_BB=${busybox(ctx).absolutePath}",
            "FVX_LD=${muslLoader(ctx).absolutePath}",
        )
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> proxyOf(cls: Class<T>, handler: (Method, Array<out Any?>) -> Any?): T {
    val h = InvocationHandler { proxy, m, a ->
        val args = a ?: emptyArray()
        if (m.declaringClass == Any::class.java) {
            when (m.name) {
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args.firstOrNull()
                else -> "Proxy(${cls.simpleName})"
            }
        } else {
            handler(m, args) ?: defaultFor(m.returnType)
        }
    }
    return Proxy.newProxyInstance(cls.classLoader, arrayOf(cls), h) as T
}

private fun defaultFor(rt: Class<*>): Any? = when (rt) {
    Boolean::class.javaPrimitiveType -> false
    Int::class.javaPrimitiveType -> 0
    Long::class.javaPrimitiveType -> 0L
    Float::class.javaPrimitiveType -> 1f
    Double::class.javaPrimitiveType -> 0.0
    else -> null
}

class TermSession internal constructor(
    val id: Int,
    val name: String,
    private val ctx: Context,
) {
    private companion object {
        const val TRANSCRIPT_ROWS = 2000
        const val TAG = "FvxTerm"
    }

    private val ui = Handler(Looper.getMainLooper())
    private var viewRef: WeakReference<TerminalView>? = null
    private var suppressFinishedRemoval = false
    private var pendingRestart = false

    private val _session = MutableStateFlow<TerminalSession?>(null)

    val session: StateFlow<TerminalSession?> = _session.asStateFlow()

    private val _alive = MutableStateFlow(false)
    val alive: StateFlow<Boolean> = _alive.asStateFlow()

    private val _linux = MutableStateFlow(false)

    val linux: StateFlow<Boolean> = _linux.asStateFlow()

    private val _output = MutableStateFlow(false)

    val hasOutput: StateFlow<Boolean> = _output.asStateFlow()

    val ctrl = MutableStateFlow(false)
    val alt = MutableStateFlow(false)
    val fontSp = MutableStateFlow(12)

    private val sessionClient: TerminalSessionClient = proxyOf(TerminalSessionClient::class.java) { m, a ->
        when (m.name) {
            "onTextChanged", "onColorsChanged", "onTerminalCursorStateChange" -> {
                if (m.name == "onTextChanged" && a.getOrNull(0) === _session.value) _output.value = true
                viewRef?.get()?.onScreenUpdated()
                null
            }
            "onSessionFinished" -> {

                if (a.getOrNull(0) === _session.value) {
                    _alive.value = false
                    if (pendingRestart) {

                        pendingRestart = false
                        _session.value = null
                        startNow()
                    } else if (!suppressFinishedRemoval) {
                        TerminalManager.onSessionFinished(this@TermSession)
                    }
                }
                null
            }
            "onCopyTextToClipboard" -> {
                (a.getOrNull(1) as? String)?.let { copy(it) }
                null
            }
            "onPasteTextFromClipboard" -> {
                paste()
                null
            }
            "logError", "logWarn" -> {
                Log.w(TAG, a.joinToString(" "))
                null
            }
            else -> null
        }
    }

    private val viewClient: TerminalViewClient = proxyOf(TerminalViewClient::class.java) { m, a ->
        when (m.name) {
            "onScale" -> {
                val scale = a[0] as Float
                when {
                    scale > 1.1f -> { zoom(+1); 1f }
                    scale < 0.9f -> { zoom(-1); 1f }
                    else -> scale
                }
            }
            "onSingleTapUp" -> {
                showKeyboard()
                null
            }
            "readControlKey" -> ctrl.value
            "readAltKey" -> alt.value
            "onCodePoint" -> {
                ctrl.value = false
                alt.value = false
                false
            }
            "onKeyUp" -> {
                if (!KeyEvent.isModifierKey(a[0] as Int)) {
                    ctrl.value = false
                    alt.value = false
                }
                false
            }
            "isTerminalViewSelected" -> true
            "logError", "logWarn" -> {
                Log.w(TAG, a.joinToString(" "))
                null
            }
            else -> null
        }
    }

    fun start() = onMain { startNow() }

    private fun startNow() {
        if (_alive.value) return
        suppressFinishedRemoval = false
        _output.value = false
        val spec = Distro.launchSpec(ctx)
        val s = if (spec != null) {
            _linux.value = true
            TerminalSession(
                spec.exe, spec.cwd, spec.args.toTypedArray(), spec.env.toTypedArray(),
                TRANSCRIPT_ROWS, sessionClient,
            )
        } else {
            _linux.value = false
            TerminalSession(
                "/system/bin/sh", TermEnv.home(ctx).absolutePath, arrayOf("sh", "-i"),
                TermEnv.env(ctx).toTypedArray(), TRANSCRIPT_ROWS, sessionClient,
            )
        }
        _session.value = s
        _alive.value = true
    }

    fun restart() = onMain {
        if (!_alive.value) startNow()
    }


    fun restartInPlace() = onMain {
        if (pendingRestart) return@onMain
        val old = _session.value
        if (old != null && old.pid > 0) {
            pendingRestart = true
            suppressFinishedRemoval = true
            old.finishIfRunning()
        } else {

            _session.value = null
            _alive.value = false
            startNow()
        }
    }


    fun startHeadless() = onMain {
        val s = _session.value
        if (s != null && s.pid == 0) s.updateSize(80, 24)
    }

    fun close() = onMain {
        pendingRestart = false
        suppressFinishedRemoval = true


        _session.value?.takeIf { it.pid > 0 }?.finishIfRunning()
        _alive.value = false
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else ui.post(block)
    }

    fun attach(view: TerminalView) {
        viewRef = WeakReference(view)
        view.setTerminalViewClient(viewClient)
    }

    private fun zoom(step: Int) {
        fontSp.value = (fontSp.value + step).coerceIn(8, 24)
    }

    private fun showKeyboard() {
        val v = viewRef?.get() ?: return
        v.requestFocus()
        ctx.getSystemService(InputMethodManager::class.java)?.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
    }

    fun write(text: String) {
        _session.value?.write(text)
    }

    internal fun shellPid(): Int = _session.value?.pid ?: -1

    fun sendKey(keyCode: Int) {
        val v = viewRef?.get() ?: return
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    fun paste() {
        val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return
        val clip = cm.primaryClip?.takeIf { it.itemCount > 0 } ?: return
        val text = clip.getItemAt(0).coerceToText(ctx)?.toString().orEmpty()
        if (text.isNotEmpty()) _session.value?.emulator?.paste(text)
    }

    private fun copy(text: String) {
        ctx.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("terminal", text))
    }
}

object TerminalManager {
    private val _sessions = MutableStateFlow<List<TermSession>>(emptyList())
    val sessions: StateFlow<List<TermSession>> = _sessions.asStateFlow()

    private var app: Context? = null
    private var nextId = 1

    @Synchronized
    fun init(ctx: Context, restoreSavedSessions: Boolean = true) {
        if (app != null) return
        app = ctx.applicationContext
        Distro.refresh(ctx.applicationContext)
        if (restoreSavedSessions) restore(ctx.applicationContext)
    }

    @Synchronized
    fun create(name: String? = null, ensureService: Boolean = true): TermSession? {
        val c = app ?: return null
        val s = TermSession(nextId, name?.takeIf { it.isNotBlank() } ?: "Sesi $nextId", c)
        nextId++
        s.start()
        _sessions.value = _sessions.value + s
        saveIndex()
        if (ensureService) TermService.ensure(c)
        return s
    }

    @Synchronized
    fun close(id: Int) {
        val s = _sessions.value.firstOrNull { it.id == id } ?: return
        s.close()
        _sessions.value = _sessions.value - s
        saveIndex()
    }

    fun interruptAll() {
        _sessions.value.forEach { session ->
            if (session.alive.value) session.write("\u0003")
        }
    }

    @Synchronized
    internal fun onSessionFinished(session: TermSession) {
        if (_sessions.value.none { it === session }) return
        _sessions.value = _sessions.value.filterNot { it === session }
        saveIndex()
    }

    @Synchronized
    fun closeAll() {
        _sessions.value.forEach { it.close() }
        _sessions.value = emptyList()
        saveIndex()
    }

    private fun saveIndex() {
        val c = app ?: return
        val text = _sessions.value.joinToString("\n") { "${it.id}\t${it.name}" }
        runCatching { File(TermEnv.stateDir(c), "index.txt").writeText(text) }
    }

    private fun restore(c: Context) {
        val index = File(TermEnv.stateDir(c), "index.txt")
        if (!index.isFile) return
        val restored = ArrayList<TermSession>()
        index.readLines().forEach { row ->
            val p = row.split('\t')
            val id = p.getOrNull(0)?.toIntOrNull() ?: return@forEach
            val name = p.getOrNull(1)?.ifBlank { null } ?: "Sesi $id"
            val s = TermSession(id, name, c)
            s.start()
            restored.add(s)
            if (id >= nextId) nextId = id + 1
        }
        if (restored.isNotEmpty()) {
            _sessions.value = restored
            TermService.ensure(c)
        }
    }
}
