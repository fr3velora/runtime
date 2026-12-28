package id.fr3velora
import androidx.compose.ui.graphics.RectangleShape
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

internal enum class AppMode {
    HOST,
    STUDIO,
    LISTENER,
}

@Composable
fun Fr3veloraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = AppTypography, content = content)
}

@Composable
internal fun AppIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Text1,
) {
    val transition = rememberInfiniteTransition(label = "appIcon_${imageVector.name}")
    val motion by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1750 + imageVector.name.length * 31), RepeatMode.Reverse),
        label = "appIconMotion_${imageVector.name}",
    )
    MaterialIcon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.graphicsLayer {
            rotationZ = motion * 1.2f
            translationY = motion * 0.35f.dp.toPx()
            scaleX = 1f + motion * 0.008f
            scaleY = 1f - motion * 0.008f
        },
    )
}

@Composable
fun App(
    onRetryStartup: () -> Unit = {},
    initialTab: Int = 0,
    recoveryRequest: Int = 0,
    homeRequest: Int = 0,
) {
    val account by CloudSync.state.collectAsStateWithLifecycle()
    val errorPopup by ErrorBus.popupError.collectAsStateWithLifecycle()
    val startupReady by AppLock.ready.collectAsStateWithLifecycle()
    val startupError by AppLock.initializationError.collectAsStateWithLifecycle()
    if (!startupReady) {
        Box(Modifier.fillMaxSize()) {
            StartupGate(startupError, onRetryStartup)
            errorPopup?.let { error -> ErrorFloatingDialog(error) { ErrorBus.dismissPopup(error.id) } }
        }
        return
    }
    val ctx = LocalContext.current
    val vm: MainViewModel = viewModel()
    var mode by rememberSaveable { mutableStateOf(AppMode.HOST) }
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var studioTab by rememberSaveable { mutableIntStateOf(0) }
    var listenerTab by rememberSaveable { mutableIntStateOf(0) }
    var settingsPage by rememberSaveable { mutableStateOf(false) }

    fun switchToHost(targetTab: Int = 0, openSettings: Boolean = false) {
        mode = AppMode.HOST
        tab = targetTab
        settingsPage = openSettings
    }

    fun switchToStudio(targetTab: Int = 0) {
        mode = AppMode.STUDIO
        studioTab = targetTab
        settingsPage = false
    }

    fun switchToListener(targetTab: Int = 0) {
        mode = AppMode.LISTENER
        listenerTab = targetTab
        settingsPage = false
    }

    LaunchedEffect(recoveryRequest) {
        if (recoveryRequest > 0) {
            switchToHost(targetTab = 3)
        }
    }
    LaunchedEffect(homeRequest) {
        if (homeRequest > 0) {
            switchToHost(targetTab = 0)
        }
    }
    var popupFeedback by remember { mutableStateOf<PopupFeedbackMessage?>(null) }
    var notificationPermissionGranted by remember(ctx) {
        mutableStateOf(PopupNotification.isAllowed(ctx))
    }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val locked by AppLock.locked.collectAsStateWithLifecycle()

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationPermissionGranted = granted && PopupNotification.isAllowed(ctx)
        ErrorBus.retryPendingNotifications()
        NetworkConnectionNotifier.retryIfOffline()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationPermissionGranted = PopupNotification.isAllowed(ctx)
        NetworkConnectionNotifier.retryIfOffline()
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(Unit) {
        PopupFeedbackBus.events.collect { message ->
            popupFeedback = message
            launch {
                delay(if (message.isError) 4200L else 2600L)
                if (popupFeedback?.id == message.id) popupFeedback = null
            }
        }
    }

    val navKey = when (mode) {
        AppMode.HOST -> when { settingsPage -> "host_settings"; tab == 4 -> "host_profile"; else -> "host_$tab" }
        AppMode.STUDIO -> "studio_$studioTab"
        AppMode.LISTENER -> "listener_$listenerTab"
    }
    val activeBiome = biomeForNavKey(navKey)
    val isWide = rememberIsLandscapeLayout()

    Surface(color = Color.Transparent, contentColor = Text1) {
      Box {
        AppBackground(settings, biome = activeBiome) {
            if (locked) {
                LockScreen(vm)
                return@AppBackground
            }
            if (mode == AppMode.STUDIO && studioTab == 1) {
                Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    PreviewStudioScreen(vm) { studioTab = 0 }
                    PopupFeedbackOverlay(popupFeedback) { id ->
                        if (popupFeedback?.id == id) popupFeedback = null
                    }
                    errorPopup?.let { error ->
                        ErrorFloatingDialog(error) { ErrorBus.dismissPopup(error.id) }
                    }
                }
                return@AppBackground
            }
            val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val noTopPad = when (mode) {
                AppMode.HOST -> tab == 0 || tab == 2 || tab == 3 || tab == 4
                AppMode.STUDIO -> true
                AppMode.LISTENER -> true
            }
            val bottomPad = if (imeOpen) 0.dp else if (isWide) {
                when (mode) {
                    AppMode.HOST -> if (tab == 3) 82.dp else 78.dp
                    AppMode.STUDIO, AppMode.LISTENER -> 78.dp
                }
            } else {
                when (mode) {
                    AppMode.HOST -> when (tab) { 2 -> 98.dp; 3 -> 92.dp; else -> 88.dp }
                    AppMode.STUDIO, AppMode.LISTENER -> 88.dp
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (mode == AppMode.HOST && tab == 3) Modifier else Modifier.statusBarsPadding())
                    .then(if (imeOpen) Modifier else Modifier.navigationBarsPadding()),
            ) {
                AnimatedContent(
                    targetState = navKey,
                    transitionSpec = {
                        val ease = androidx.compose.animation.core.FastOutSlowInEasing
                        val fromIdx = navOrderIndex(initialState)
                        val toIdx = navOrderIndex(targetState)
                        val isModeSwitch = (fromIdx / 10) != (toIdx / 10)
                        when {
                            targetState == "host_3" || initialState == "host_3" -> {
                                androidx.compose.animation.fadeIn(tween(220, easing = ease)) togetherWith
                                    androidx.compose.animation.fadeOut(tween(150, easing = ease))
                            }
                            isModeSwitch -> {
                                (androidx.compose.animation.fadeIn(tween(320, easing = ease)) +
                                    androidx.compose.animation.scaleIn(tween(340, easing = ease), initialScale = 0.94f)) togetherWith
                                    (androidx.compose.animation.fadeOut(tween(200, easing = ease)) +
                                        androidx.compose.animation.scaleOut(tween(220, easing = ease), targetScale = 1.03f))
                            }
                            toIdx >= fromIdx -> {
                                (androidx.compose.animation.slideInHorizontally(tween(300, easing = ease)) { it / 5 } +
                                    androidx.compose.animation.fadeIn(tween(260, easing = ease)) +
                                    androidx.compose.animation.scaleIn(tween(300, easing = ease), initialScale = 0.97f)) togetherWith
                                    (androidx.compose.animation.slideOutHorizontally(tween(240, easing = ease)) { -it / 10 } +
                                        androidx.compose.animation.fadeOut(tween(170, easing = ease)))
                            }
                            else -> {
                                (androidx.compose.animation.slideInHorizontally(tween(300, easing = ease)) { -it / 5 } +
                                    androidx.compose.animation.fadeIn(tween(260, easing = ease)) +
                                    androidx.compose.animation.scaleIn(tween(300, easing = ease), initialScale = 0.97f)) togetherWith
                                    (androidx.compose.animation.slideOutHorizontally(tween(240, easing = ease)) { it / 10 } +
                                        androidx.compose.animation.fadeOut(tween(170, easing = ease)))
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = if (noTopPad) 0.dp else 20.dp)
                        .padding(bottom = bottomPad),
                    label = "tab",
                ) { key ->
                    when (key) {
                        "host_settings" -> SettingsScreen(vm)
                        "host_profile" -> ProfileScreen(
                            vm = vm,
                            currentMode = AppMode.HOST,
                            onSelectHost = { switchToHost(targetTab = 0) },
                            onSelectStudio = { switchToStudio(targetTab = 0) },
                            onSelectListener = { switchToListener(targetTab = 0) },
                            onOpenSettings = { settingsPage = true },
                        )
                        "host_0" -> Dashboard(vm, onOpenSettings = { settingsPage = true }, onOpenTerminal = { tab = 3 }, onOpenProfile = { tab = 4 })
                        "host_1" -> SiteScreen(vm)
                        "host_2" -> NetworkScreen()
                        "host_3" -> Terminal()

                        "studio_0" -> StudioHomeScreen(
                            onOpenEditor = { studioTab = 1 },
                            onOpenSettings = { studioTab = 2 },
                        )
                        "studio_2" -> StudioSettingsScreen(
                            onOpenEditor = { studioTab = 1 },
                        )
                        "studio_3" -> ProfileScreen(
                            vm = vm,
                            currentMode = AppMode.STUDIO,
                            onSelectHost = { switchToHost(targetTab = 0) },
                            onSelectStudio = { switchToStudio(targetTab = 0) },
                            onSelectListener = { switchToListener(targetTab = 0) },
                            onOpenSettings = { studioTab = 2 },
                        )

                        "listener_0" -> ListenerHomeScreen(
                            vm = vm,
                            onOpenSettings = { listenerTab = 1 },
                            onOpenProfile = { listenerTab = 2 },
                        )
                        "listener_1" -> ListenerSettingsScreen()
                        "listener_2" -> ProfileScreen(
                            vm = vm,
                            currentMode = AppMode.LISTENER,
                            onSelectHost = { switchToHost(targetTab = 0) },
                            onSelectStudio = { switchToStudio(targetTab = 0) },
                            onSelectListener = { switchToListener(targetTab = 0) },
                            onOpenSettings = { listenerTab = 1 },
                        )
                    }
                }
            }
            BackHandler(enabled = mode != AppMode.HOST || settingsPage) {
                when (mode) {
                    AppMode.HOST -> settingsPage = false
                    AppMode.STUDIO -> if (studioTab != 0) studioTab = 0 else switchToHost(targetTab = 4)
                    AppMode.LISTENER -> if (listenerTab != 0) listenerTab = 0 else switchToHost(targetTab = 4)
                }
            }
            if (!imeOpen) {
                val powered by HostState.serviceActive.collectAsStateWithLifecycle()
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .then(if (isWide) Modifier.widthIn(max = 580.dp) else Modifier)
                        .fillMaxWidth()
                        .padding(horizontal = if (isWide) 18.dp else 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PixelAnimeWalkerBar(powered = powered, spriteSize = if (isWide) 22.dp else 26.dp)
                    when (mode) {
                        AppMode.HOST -> Dock(
                            selected = if (settingsPage) -1 else tab,
                            account = account,
                            onSelect = { tab = it; settingsPage = false },
                        )
                        AppMode.STUDIO -> StudioDock(
                            selected = studioTab,
                            account = account,
                            onSelect = { studioTab = it },
                        )
                        AppMode.LISTENER -> ListenerDock(
                            selected = listenerTab,
                            account = account,
                            onSelect = { listenerTab = it },
                        )
                    }
                }
            }
            // Subtle biome transition shimmer bar sweeping across top when switching pages
            val shimmerProgress = remember { androidx.compose.animation.core.Animatable(1f) }
            LaunchedEffect(activeBiome) {
                shimmerProgress.snapTo(0f)
                shimmerProgress.animateTo(
                    1f,
                    animationSpec = tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                )
            }
            if (shimmerProgress.value < 0.99f) {
                val p = shimmerProgress.value
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .height(3.dp)
                        .graphicsLayer { alpha = (1f - p) * 0.95f },
                ) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val barW = size.width * 0.42f
                        val startX = (size.width + barW) * p - barW
                        drawRect(
                            color = activeBiome.spec.accent,
                            topLeft = androidx.compose.ui.geometry.Offset(startX, 0f),
                            size = androidx.compose.ui.geometry.Size(barW, size.height),
                        )
                    }
                }
            }
            PopupFeedbackOverlay(popupFeedback) { id ->
                if (popupFeedback?.id == id) popupFeedback = null
            }
            errorPopup?.let { error ->
                ErrorFloatingDialog(error) { ErrorBus.dismissPopup(error.id) }
            }
            if (account.syncChoiceRequired) {
                AccountSyncChoiceDialog(
                    account = account,
                    onUseAccount = { CloudSync.resolveSyncChoice(ctx, true) },
                    onKeepDevice = { CloudSync.resolveSyncChoice(ctx, false) },
                )
            }
        }
        if (!locked) DownloadOverlay()
      }
    }
}

@Composable
private fun AccountSyncChoiceDialog(
    account: CloudAccountUiState,
    onUseAccount: () -> Unit,
    onKeepDevice: () -> Unit,
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).widthIn(max = 390.dp),
            shape = RectangleShape,
            color = Bg1,
            border = BorderStroke(2.dp, LineStrong),
        ) {
            Column(
                Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Text("Pilih sumber preferensi", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Login berhasil. Gunakan pengaturan umum yang tersimpan di akun, atau pertahankan pengaturan perangkat ini.",
                    color = Text2,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
                Text(
                    "Tersinkron: port, domain, mulai otomatis, bacakan error, dan mode/redup latar.",
                    color = Text2,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                Text(
                    "Token, PIN/biometrik, perintah startup, folder, dan file tetap lokal. Media latar khusus tidak ikut disalin.",
                    color = Text2,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                account.error?.let { Text(it, color = Danger, fontSize = 10.sp, lineHeight = 14.sp) }
                if (account.syncing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Accent)
                Button(
                    onClick = onUseAccount,
                    enabled = !account.syncing,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Ink),
                ) { Text(if (account.syncing) "Memproses…" else "Gunakan data akun", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                Button(
                    onClick = onKeepDevice,
                    enabled = !account.syncing,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Bg3, contentColor = Text1),
                ) { Text("Tetap gunakan data perangkat", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}