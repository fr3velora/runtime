package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import kotlin.math.abs

@Composable
private fun TerminalOverlayAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition,
    exit: ExitTransition,
    content: @Composable () -> Unit,
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter,
        exit = exit,
    ) { content() }
}

private const val TERM_ALPHA = 0.78f

@Composable
fun Terminal() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        TerminalManager.init(ctx.applicationContext)
        if (TerminalManager.sessions.value.isEmpty()) TerminalManager.create()
    }
    val sessions by TerminalManager.sessions.collectAsStateWithLifecycle()
    val distro by Distro.state.collectAsStateWithLifecycle()
    var activeId by rememberSaveable { mutableIntStateOf(-1) }
    val active = sessions.firstOrNull { it.id == activeId } ?: sessions.firstOrNull()

    if (active == null) {
        Box(Modifier.fillMaxSize().background(TerminalBg))
    } else {
        key(active.id) { TermScreen(active, distro) }
    }
}

@Composable
private fun TermScreen(s: TermSession, distro: DistroState) {
    val session by s.session.collectAsStateWithLifecycle()
    val alive by s.alive.collectAsStateWithLifecycle()
    val linux by s.linux.collectAsStateWithLifecycle()
    val hasOutput by s.hasOutput.collectAsStateWithLifecycle()
    val ctrl by s.ctrl.collectAsStateWithLifecycle()
    val alt by s.alt.collectAsStateWithLifecycle()
    val fontSp by s.fontSp.collectAsStateWithLifecycle()
    var logOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(distro, linux) {
        if (distro == DistroState.Ready && !linux) {
            s.restartInPlace()
        }
    }

    var bootTimeout by remember(session) { mutableStateOf(false) }
    val booting = distro == DistroState.Ready && alive && !bootTimeout && (!linux || !hasOutput)
    LaunchedEffect(session, booting) {
        if (booting) {
            delay(60_000)
            bootTimeout = true
        }
    }

    BackHandler(enabled = logOpen) { logOpen = false }

    Box(Modifier.fillMaxSize()) {
      Column(Modifier.fillMaxSize().background(TerminalBg.copy(alpha = TERM_ALPHA)).statusBarsPadding().imePadding()) {

        Box(Modifier.weight(1f).fillMaxWidth().swipeHorizontal(toRight = true) { logOpen = true }) {
            Column(Modifier.fillMaxSize()) {
                if (!alive) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) { SessionNotice(s) }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val sess = session

                    if (sess != null) key(sess) { TermViewHost(s, sess, fontSp) }
                }
            }

            if (logOpen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { logOpen = false },
                )
            }

            TerminalOverlayAnimatedVisibility(
                visible = logOpen,
                modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(0.88f),
                enter = slideInHorizontally(tween(320)) { -it } + fadeIn(tween(320)),
                exit = slideOutHorizontally(tween(260)) { -it } + fadeOut(tween(260)),
            ) {
                val panelShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = 8.dp, bottom = 8.dp, end = 0.dp)
                        .clip(panelShape)
                        .background(TerminalBg.copy(alpha = 0.72f))
                        .border(1.dp, LineStrong, panelShape)
                        .swipeHorizontal(toRight = false) { logOpen = false },
                ) {
                    LogPane(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), translucent = true) {

                        StatusDot(if (linux) Accent else Text2, if (linux) "Fr3velora Linux" else "Android")
                        Spacer(Modifier.width(8.dp))
                        StatusDot(if (alive) Success else Danger, if (alive) "Aktif" else "Berakhir", pulse = alive)
                        Spacer(Modifier.width(8.dp))
                        StatusDot(if (ctrl || alt) Accent else LineStrong, if (ctrl || alt) "CTRL atau ALT aktif" else "CTRL dan ALT mati")
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "fr3velora://${s.name.lowercase().replace(' ', '-')}",
                            fontFamily = Mono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = Text3,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        ExtraKeys(s, ctrl, alt)
      }

      TerminalOverlayAnimatedVisibility(
          visible = distro != DistroState.Ready || booting,
          modifier = Modifier.fillMaxSize(),
          enter = fadeIn(tween(150)),
          exit = fadeOut(tween(250)),
      ) {
          DistroOverlay(distro, Modifier.fillMaxSize())
      }

      TerminalOverlayAnimatedVisibility(
          visible = distro != DistroState.Ready || booting,
          modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars),
          enter = fadeIn(tween(150)),
          exit = fadeOut(tween(250)),
      ) {
          Box(Modifier.fillMaxSize().background(TerminalBg.copy(alpha = 0.92f)))
      }
    }
}

@Composable
private fun StatusDot(color: Color, desc: String, pulse: Boolean = false) {
    Box(
        Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.5f), CircleShape)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { PulseDot(color, pulse) }
}

private fun Modifier.swipeHorizontal(toRight: Boolean, onSwipe: () -> Unit): Modifier =
    pointerInput(toRight) {
        val threshold = 96.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var fired = false
            do {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val c = ev.changes.firstOrNull() ?: break
                val dx = (c.position.x - down.position.x) * (if (toRight) 1f else -1f)
                val dy = abs(c.position.y - down.position.y)
                if (!fired && c.uptimeMillis - down.uptimeMillis < 450 && dx > threshold && dy < dx / 2) {
                    fired = true
                    onSwipe()
                }
            } while (ev.changes.any { it.pressed })
        }
    }

@Composable
private fun ExtraKeys(s: TermSession, ctrl: Boolean, alt: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Bg1.copy(alpha = 0.92f)),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            KeyChip("ESC", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_ESCAPE) }
            KeyChip("TAB", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_TAB) }
            KeyChip("CTRL", active = ctrl, height = 32.dp) { s.ctrl.value = !ctrl }
            KeyChip("ALT", active = alt, height = 32.dp) { s.alt.value = !alt }
            KeyDivider()
            KeyChip("←", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_DPAD_LEFT) }
            KeyChip("↑", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_DPAD_UP) }
            KeyChip("↓", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_DPAD_DOWN) }
            KeyChip("→", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
            KeyDivider()
            KeyChip("HOME", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_MOVE_HOME) }
            KeyChip("END", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_MOVE_END) }
            KeyChip("PGUP", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_PAGE_UP) }
            KeyChip("PGDN", height = 32.dp) { s.sendKey(KeyEvent.KEYCODE_PAGE_DOWN) }
            KeyDivider()
            listOf("/", "-", "|", "~", ".", "$", "&&", ">", "*").forEach { sym ->
                KeyChip(sym, height = 32.dp) { s.write(sym) }
            }
            KeyDivider()
            KeyChip("^C", tint = Danger, height = 32.dp) { s.write("\u0003") }
            KeyChip("^D", height = 32.dp) { s.write("\u0004") }
            KeyChip("^L", height = 32.dp) { s.write("\u000c") }
            KeyChip(label = "Tempel", icon = Ic.Clipboard, height = 32.dp) { s.paste() }
        }
    }
}

@Composable
private fun SessionNotice(s: TermSession) {
    Banner(Ic.Alert, "Sesi berakhir. Mulai ulang untuk memakai shell lagi.", Warning)
    GhostButton(
        text = "Mulai ulang shell",
        icon = Ic.Reset,
        onClick = { s.restart() },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DistroOverlay(state: DistroState, modifier: Modifier) {
    val ctx = LocalContext.current
    Box(
        modifier
            .background(TerminalBg.copy(alpha = 0.92f))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (state) {
                DistroState.Ready -> {
                    ProgressRing(null)
                    OverlayText("Menyiapkan sesi terminal…")
                }
                DistroState.NotInstalled -> {
                    ProgressRing(null)
                    OverlayText("Menyiapkan lingkungan Linux (sekali saja)…")
                }
                is DistroState.Installing -> {
                    ProgressRing(state.fraction)
                    OverlayText(state.step)
                }
                is DistroState.Failed -> {
                    Banner(Ic.Alert, state.message, Danger)
                    GhostButton(
                        text = "Coba lagi",
                        icon = Ic.Reset,
                        onClick = { Distro.install(ctx) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (state !is DistroState.Failed && state != DistroState.Ready) {
                Text("Jangan tutup app — proses install bisa beberapa menit", fontSize = 13.sp, color = Text3)
            }
        }
    }
}

@Composable
internal fun OverlayText(text: String) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Text1, maxLines = 2)
}

@Composable
internal fun ProgressRing(fraction: Float?) {
    val spin = rememberInfiniteTransition(label = "ring")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    val shown by animateFloatAsState(fraction?.coerceIn(0f, 1f) ?: 0f, tween(300), label = "percent")
    Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 9.dp.toPx()
            val topLeft = Offset(sw / 2, sw / 2)
            val arc = Size(size.width - sw, size.height - sw)
            drawArc(LineStrong, 0f, 360f, false, topLeft, arc, style = Stroke(sw))
            if (fraction != null) {
                drawArc(Accent, -90f, 360f * shown, false, topLeft, arc, style = Stroke(sw, cap = StrokeCap.Round))
            } else {
                drawArc(Accent, angle - 90f, 100f, false, topLeft, arc, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        if (fraction != null) {
            Text("${(shown * 100).toInt()}%", fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Text1)
        } else {
            AppIcon(Ic.Package, contentDescription = null, tint = Accent, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun RowScope.KeyDivider() {
    Box(Modifier.padding(vertical = 4.dp).width(1.dp).height(20.dp).background(LineStrong).align(Alignment.CenterVertically))
}

@Composable
private fun SessionTab(name: String, selected: Boolean, onClick: () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (selected) Accent.copy(alpha = 0.14f) else Bg2)
            .border(1.dp, if (selected) Accent.copy(alpha = 0.55f) else Line, CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AppIcon(Ic.Terminal, contentDescription = null, tint = if (selected) Accent else Text2, modifier = Modifier.size(13.dp))
        Text(
            name,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Accent else Text2,
            maxLines = 1,
        )
        Box(
            Modifier.size(22.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Tutup sesi", onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(Ic.Close, contentDescription = "Tutup sesi", tint = Text3, modifier = Modifier.size(12.dp))
        }
    }
}

@Composable
private fun KeyChip(
    label: String? = null,
    icon: ImageVector? = null,
    tint: Color = Text1,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp,
    hPad: Dp = 8.dp,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .defaultMinSize(minWidth = 36.dp)
            .height(height)
            .clip(shape)
            .background(if (active) Accent.copy(alpha = 0.18f) else Bg2)
            .border(1.dp, if (active) Accent.copy(alpha = 0.6f) else Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = hPad),
        contentAlignment = Alignment.Center,
    ) {
        val c = if (active) Accent else tint
        if (icon != null) {
            AppIcon(icon, contentDescription = label, tint = c, modifier = Modifier.size(16.dp))
        } else if (label != null) {
            Text(label, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c)
        }
    }
}

@Composable
private fun TermViewHost(s: TermSession, sess: TerminalSession, fontSp: Int) {
    val density = LocalDensity.current
    val px = with(density) { fontSp.sp.roundToPx() }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            TerminalView(ctx, null).apply {
                isFocusable = true
                isFocusableInTouchMode = true
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                s.attach(this)
                setTextSize(px)
                tag = px
                attachSession(sess)
            }
        },
        update = { v ->
            if (v.tag != px) {
                v.tag = px
                v.setTextSize(px)
            }
        },
    )
}
