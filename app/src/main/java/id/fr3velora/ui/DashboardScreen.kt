package id.fr3velora

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI

@Composable
private fun BracketPanel(
    title: String,
    modifier: Modifier = Modifier,
    glow: Color? = null,
    showAxolotl: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val accent = glow ?: LandscapePalette.GrassBright
    LandscapePanel(
        title = title,
        modifier = modifier,
        accent = accent,
        showAxolotlPond = showAxolotl,
        content = content,
    )
}

@Composable
private fun GamePipeNode(kind: PixelGameIconKind, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RectangleShape)
                .background(LandscapePalette.StoneDark.copy(alpha = 0.92f))
                .landscapeBorder(color),
            contentAlignment = Alignment.Center,
        ) {
            PixelGameIcon(kind = kind, tint = color, modifier = Modifier.size(32.dp))
        }
        Text(label, style = Type.micro, color = Text2, maxLines = 1)
    }
}

@Composable
private fun GameSectionHead(kind: PixelGameIconKind, title: String, subtitle: String, tint: Color) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RectangleShape)
                .background(LandscapePalette.StoneDark)
                .landscapeBorder(tint),
            contentAlignment = Alignment.Center,
        ) {
            PixelGameIcon(kind = kind, tint = tint, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Type.section, color = Text1)
            Text(subtitle, style = Type.caption, color = Text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Dashboard(vm: MainViewModel, onOpenSettings: () -> Unit = {}, onOpenTerminal: () -> Unit = {}, onOpenProfile: () -> Unit = {}, onOpenStudio: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val active by HostState.serviceActive.collectAsStateWithLifecycle()
    val tun by HostState.tunnel.collectAsStateWithLifecycle()
    val setup by RuntimePayloads.setup.collectAsStateWithLifecycle()
    val port = s.port

    var battOk by remember { mutableStateOf(isIgnoringBattery(ctx)) }
    var resumed by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        battOk = isIgnoringBattery(ctx); resumed = true
        RuntimePayloads.refresh(ctx)
        Distro.refresh(ctx)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { resumed = false }

    var srv by remember { mutableStateOf(false) }
    LaunchedEffect(port, resumed) {
        if (!resumed) return@LaunchedEffect
        while (true) {
            srv = withContext(Dispatchers.IO) {
                try {
                    Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 400); true }
                } catch (_: Exception) {
                    false
                }
            }
            delay(3000)
        }
    }

    val tunColor = tunnelColor(tun)
    val serverColor = if (srv) Success else Text3
    val isWide = rememberIsLandscapeLayout()

    val pipelineCard: @Composable () -> Unit = {
        BracketPanel(
            "Pipeline Host",
            glow = if (active) LandscapePalette.GrassBright else LandscapePalette.WaterTop,
            showAxolotl = true,
        ) {
            GameSectionHead(
                kind = PixelGameIconKind.DUNGEON_SERVER,
                title = "Pipeline host",
                subtitle = "Host aktif → app di terminal → tunnel Cloudflare",
                tint = if (active) LandscapePalette.GrassBright else LandscapePalette.WaterTop,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                GamePipeNode(PixelGameIconKind.DEVICE, "PERANGKAT", if (active) Success else Text3)
                PipeWire(live = srv, color = serverColor, modifier = Modifier.weight(1f))
                GamePipeNode(PixelGameIconKind.APP_CORE, "APLIKASI", serverColor)
                PipeWire(live = tun == TunnelStatus.CONNECTED, color = tunColor, modifier = Modifier.weight(1f))
                GamePipeNode(PixelGameIconKind.CLOUD_PORTAL, "CLOUDFLARE", tunColor)
            }

            BiomeTwigDivider()

            AquaticPortBanner(port = port, serverRunning = srv, tint = serverColor)
        }
    }

    val endpointCard: @Composable () -> Unit = {
        BiomePanel(biome = PixelBiome.WOODLAND, title = "Endpoint") {
            GameSectionHead(
                kind = PixelGameIconKind.COMPASS_MAP,
                title = "Endpoint",
                subtitle = "Lokal dan domain publik",
                tint = PixelBiome.WOODLAND.spec.accentAlt,
            )
            AquaticLinkRow("Lokal", "http://localhost:$port")
            if (s.domain.isNotBlank()) {
                AquaticLinkRow("Publik", "https://${s.domain}")
            }
        }
    }

    val connectBtn: @Composable () -> Unit = {
        AquaticConnectButton(tun, active) {
            when {
                active -> HostService.stop(ctx)
                s.token.isBlank() ->
                    ErrorBus.report(Src.SYSTEM, "Token tunnel belum diisi. Isi dulu di Setelan.", force = true)
                else -> HostService.start(ctx)
            }
        }
    }

    val batteryBanner: @Composable () -> Unit = {
        if (!battOk) {
            Banner(
                icon = Ic.Battery,
                text = "Optimasi baterai aktif — ketuk untuk izinkan jalan di background",
                color = Warning,
            )
            GhostButton(
                text = "Izinkan di background",
                icon = Ic.Power,
                onClick = { requestIgnoreBattery(ctx) },
                modifier = Modifier.fillMaxWidth(),
                tint = Warning,
                compact = true,
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (isWide) 20.dp else 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Reveal(0) {
            HostHeaderCard(
                active = active,
                tunnelConnected = tun == TunnelStatus.CONNECTED,
                brandTitle = s.brandTitle,
                brandTagline = s.brandTagline,
                liveLabel = s.liveLabel,
            )
        }

        if (setup !is RuntimePayloads.SetupState.Ready) {
            Reveal(0) {
                RuntimeSetupCard(setup = setup, onInstall = { RuntimePayloads.installAll(ctx) })
            }
        }

        if (isWide) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1.15f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Reveal(1) { pipelineCard() }
                }
                Column(Modifier.weight(0.85f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Reveal(2) { endpointCard() }
                    Reveal(3) { connectBtn() }
                    batteryBanner()
                }
            }
        } else {
            Reveal(1) { pipelineCard() }
            Reveal(2) { endpointCard() }
            Reveal(3) { connectBtn() }
            batteryBanner()
        }
    }
}

@Composable
private fun HostHeaderCard(
    active: Boolean,
    tunnelConnected: Boolean,
    brandTitle: String,
    brandTagline: String,
    liveLabel: String,
) {
    val powered = tunnelConnected || active
    val accent = if (powered) LandscapePalette.GrassBright else LandscapePalette.WaterTop

    Box(
        Modifier
            .fillMaxWidth()
            .height(128.dp)
            .padding(end = 4.dp, bottom = 4.dp)
            .drawBehind {
                val d = 4.dp.toPx()
                drawRect(Shadow.copy(alpha = 0.9f), topLeft = Offset(d, d), size = size)
            }
            .clip(RectangleShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        LandscapePalette.SkyTop,
                        LandscapePalette.SkyMid,
                        LandscapePalette.SkyBottom,
                    ),
                ),
            ),
    ) {
        LandscapeAtlasBackdrop(accent = accent, modifier = Modifier.matchParentSize())

        Row(
            Modifier.fillMaxSize().padding(start = 14.dp, end = 12.dp, top = 22.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiveStatusBadge(
                    label = liveLabel.ifBlank { "SYSTEM ONLINE" },
                    live = powered,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(RectangleShape)
                            .background(LandscapePalette.StoneDark.copy(alpha = 0.92f))
                            .landscapeBorder(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.app_icon),
                            contentDescription = "Logo host",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        BrandTitleText(brandTitle.ifBlank { "FR3VELORA" }, size = 17.sp)
                        Text(
                            brandTagline.ifBlank { "SECURE · STABIL · TERHUBUNG" }.uppercase(),
                            color = Text2,
                            fontFamily = TechFont,
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RectangleShape)
                        .background(LandscapePalette.WaterDeep.copy(alpha = 0.65f))
                        .landscapeBorder(LandscapePalette.WaterTop),
                    contentAlignment = Alignment.Center,
                ) {
                    PixelAxolotl(size = 38.dp)
                }
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RectangleShape)
                        .background(LandscapePalette.StoneDark.copy(alpha = 0.7f))
                        .landscapeBorder(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    PixelAnimeMascot(powered = powered, size = 54.dp)
                }
            }
        }
    }
}

internal fun tagColor(s: Src): Color = when (s) {
    Src.SERVER -> Success
    Src.TUNNEL -> Warning
    Src.SYSTEM -> Accent
}

internal fun styled(l: LogLine): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(color = Text3)) { append(l.time + " ") }
    withStyle(SpanStyle(color = tagColor(l.src), fontWeight = FontWeight.Bold)) { append(l.src.tag + " ") }
    withStyle(SpanStyle(color = if (l.isError) Danger else Text1)) { append(l.text) }
}

@Composable
internal fun FilterPill(label: String, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RectangleShape)
            .background(if (selected) Accent.copy(alpha = 0.14f) else Bg2)
            .pixelBorder(if (selected) Accent.copy(alpha = 0.55f) else Line)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            AppIcon(icon, contentDescription = null, tint = if (selected) Accent else Text2, modifier = Modifier.size(13.dp))
        }
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Accent else Text2,
        )
    }
}

@Composable
internal fun LogPane(modifier: Modifier = Modifier, translucent: Boolean = false, lead: (@Composable RowScope.() -> Unit)? = null) {
    val all by LogBus.lines.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var follow by rememberSaveable { mutableStateOf(true) }
    val shown = remember(all, filter) {
        when (filter) {
            1 -> all.filter { it.src == Src.TUNNEL }
            2 -> all.filter { it.src == Src.SYSTEM }
            else -> all
        }
    }
    val state = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current

    LaunchedEffect(shown.lastOrNull()?.id, follow) {
        if (follow && shown.isNotEmpty()) state.scrollToItem(shown.lastIndex)
    }

    Column(
        modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Semua", "Tunnel", "Sistem").forEachIndexed { i, label ->
                FilterPill(label, filter == i) { filter = i }
            }
            FilterPill("Ikuti", follow, Ic.ArrowDown) { follow = !follow }
        }

        val termShape = RectangleShape
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(termShape)
                .background(if (translucent) TerminalBg.copy(alpha = 0.3f) else TerminalBg)
                .pixelBorder(LineStrong),
        ) {
            Row(
                Modifier.fillMaxWidth().background(if (translucent) Bg1.copy(alpha = 0.55f) else Bg1).padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (lead != null) {
                    lead()
                } else {
                    TermDot(Danger); Spacer(Modifier.width(6.dp))
                    TermDot(Warning); Spacer(Modifier.width(6.dp))
                    TermDot(Success); Spacer(Modifier.width(12.dp))
                    Text(
                        "fr3velora://log",
                        fontFamily = Mono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = Text3,
                        modifier = Modifier.weight(1f),
                    )
                }
                Pill("${shown.size} BARIS", Accent)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            if (shown.isEmpty()) {
                Text(
                    "$ menunggu log",
                    modifier = Modifier.padding(14.dp),
                    fontFamily = Mono,
                    fontSize = 12.sp,
                    color = Success,
                )
            } else {
                LazyColumn(state = state, contentPadding = PaddingValues(12.dp)) {
                    items(shown, key = { it.id }) { l ->
                        Text(styled(l), fontFamily = Mono, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(
                text = "Salin",
                icon = Ic.Copy,
                onClick = {
                    clipboard.setText(
                        AnnotatedString(shown.joinToString("\n") { "${it.time} [${it.src.tag}] ${it.text}" }),
                    )
                    PopupFeedbackBus.show("Log disalin")
                },
                modifier = Modifier.weight(1f),
            )
            GhostButton(
                text = "Bersihkan",
                icon = Ic.Trash,
                onClick = { LogBus.clear() },
                modifier = Modifier.weight(1f),
                tint = Danger,
            )
        }
    }
}

@Composable
internal fun TermDot(color: Color) {
    Box(Modifier.size(9.dp).clip(RectangleShape).background(color))
}

@Composable
internal fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    placeholder: String = "",
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    visual: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    compact: Boolean = false,
) {
    val ph: (@Composable () -> Unit)? = if (placeholder.isEmpty()) null else ({ Text(placeholder, fontSize = if (compact) 11.sp else 13.sp) })
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = if (compact) 11.sp else 13.sp) },
        placeholder = ph,
        leadingIcon = { AppIcon(icon, contentDescription = null, modifier = Modifier.size(if (compact) 16.dp else 18.dp)) },
        trailingIcon = trailing,
        singleLine = true,
        keyboardOptions = keyboard,
        visualTransformation = visual,
        shape = RectangleShape,
        textStyle = TextStyle(fontFamily = Mono, fontSize = if (compact) 12.sp else 13.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Accent,
            unfocusedBorderColor = LineStrong,
            focusedLabelColor = Accent,
            unfocusedLabelColor = Text2,
            cursorColor = Accent,
            focusedContainerColor = Bg2,
            unfocusedContainerColor = Bg2,
            focusedLeadingIconColor = Accent,
            unfocusedLeadingIconColor = Text3,
            focusedTrailingIconColor = Accent,
            unfocusedTrailingIconColor = Text2,
            focusedTextColor = Text1,
            unfocusedTextColor = Text1,
            focusedPlaceholderColor = Text3,
            unfocusedPlaceholderColor = Text3,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun StepRow(no: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(26.dp)
                .clip(RectangleShape)
                .background(Accent.copy(alpha = 0.12f))
                .pixelBorder(Accent.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center,
        ) {
            Text("0$no", fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Accent)
        }
        Text(text, fontSize = 12.sp, color = Text2, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun RuntimeSetupCard(setup: RuntimePayloads.SetupState, onInstall: () -> Unit) {
    val shape = RectangleShape
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Bg1)
            .pixelBorder(when (setup) {
                is RuntimePayloads.SetupState.Failed -> Danger.copy(alpha = 0.5f)
                is RuntimePayloads.SetupState.Progress -> Accent.copy(alpha = 0.35f)
                else -> LineStrong
            })
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RectangleShape)
                    .background(Accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    when (setup) {
                        is RuntimePayloads.SetupState.Failed -> Ic.Close
                        is RuntimePayloads.SetupState.Progress -> Ic.Download
                        else -> Ic.Package
                    },
                    null,
                    tint = Accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    when (setup) {
                        is RuntimePayloads.SetupState.Progress -> "Memasang data runtime"
                        is RuntimePayloads.SetupState.Failed -> "Setup gagal"
                        is RuntimePayloads.SetupState.NeedInstall -> "Data runtime belum lengkap"
                        else -> "Menyiapkan…"
                    },
                    color = Text1,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                Text(
                    "APK ramping — rootfs & cloudflared diunduh saat pertama kali",
                    color = Text3,
                    fontSize = 11.sp,
                )
            }
        }

        when (setup) {
            is RuntimePayloads.SetupState.NeedInstall -> {
                setup.missing.forEach { item ->
                    Text("• $item", color = Text2, fontSize = 12.sp)
                }
                GhostButton(
                    text = "Pasang semua data",
                    icon = Ic.Download,
                    onClick = onInstall,
                    modifier = Modifier.fillMaxWidth(),
                    tint = Accent,
                )
            }
            is RuntimePayloads.SetupState.Progress -> {
                LinearProgressIndicator(
                    progress = { setup.fraction?.coerceIn(0f, 1f) ?: 0f },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RectangleShape),
                    color = Accent,
                    trackColor = Line,
                )
                Text(setup.step, color = Text2, fontSize = 12.sp, maxLines = 2)
            }
            is RuntimePayloads.SetupState.Failed -> {
                Text(setup.message, color = Danger, fontSize = 12.sp, maxLines = 4)
                GhostButton(
                    text = "Coba lagi",
                    icon = Ic.Refresh,
                    onClick = onInstall,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            else -> Unit
        }
    }
}
