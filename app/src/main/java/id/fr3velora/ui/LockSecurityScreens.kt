package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun PadKey(label: String?, icon: ImageVector?, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(70.dp)
            .clip(CircleShape)
            .background(Bg2.copy(alpha = 0.85f))
            .border(1.dp, Line, CircleShape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) {
            Text(label, fontFamily = Mono, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = Text1)
        } else if (icon != null) {
            AppIcon(icon, contentDescription = description, tint = Text2, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun PinPad(
    title: String,
    subtitle: String,
    error: Boolean,
    shakeKey: Int,
    resetKey: Int,
    onComplete: (String) -> Unit,
    modifier: Modifier = Modifier,
    onBiometric: (() -> Unit)? = null,
) {
    var pin by remember(resetKey) { mutableStateOf("") }
    LaunchedEffect(pin) { if (pin.length == PIN_LEN) onComplete(pin) }

    val shake = remember { Animatable(0f) }
    LaunchedEffect(shakeKey) {
        if (shakeKey > 0) for (v in listOf(-14f, 12f, -9f, 6f, 0f)) shake.animateTo(v, tween(50))
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Text1)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, fontSize = 12.sp, color = if (error) Danger else Text2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(22.dp))
        Row(
            Modifier.graphicsLayer { translationX = shake.value.dp.toPx() },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            repeat(PIN_LEN) { i ->
                val on = i < pin.length
                val c = if (error) Danger else Accent
                Box(
                    Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (on) c else Bg3)
                        .border(1.dp, if (on) c else LineStrong, CircleShape),
                )
            }
        }
        Spacer(Modifier.height(30.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            for (r in 0..2) {
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    for (c in 1..3) {
                        val d = (r * 3 + c).toString()
                        PadKey(d, null, d) { if (pin.length < PIN_LEN) pin += d }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                if (onBiometric != null) PadKey(null, Ic.Fingerprint, "Sidik jari", onBiometric) else Spacer(Modifier.size(70.dp))
                PadKey("0", null, "0") { if (pin.length < PIN_LEN) pin += "0" }
                PadKey(null, Ic.ArrowLeft, "Hapus") { pin = pin.dropLast(1) }
            }
        }
    }
}

@Composable
private fun ResetPinPad(onDone: (String) -> Unit, onCancel: () -> Unit) {
    var step by remember { mutableStateOf(PinStep.NEW) }
    var first by remember { mutableStateOf("") }
    var reset by remember { mutableIntStateOf(0) }
    var shake by remember { mutableIntStateOf(0) }
    var err by remember { mutableStateOf<String?>(null) }
    PinPad(
        title = if (step == PinStep.NEW) "Buat PIN baru" else "Ulangi PIN baru",
        subtitle = err ?: "Wajah terverifikasi. Pilih PIN baru.",
        error = err != null,
        shakeKey = shake,
        resetKey = reset,
        onComplete = { pin ->
            if (step == PinStep.NEW) {
                first = pin; err = null; step = PinStep.CONFIRM; reset++
            } else if (pin == first) {
                onDone(pin)
            } else {
                err = "PIN tidak sama, ulangi dari awal"; shake++; step = PinStep.NEW; reset++
            }
        },
    )
    Text(
        "Batal",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = Text2,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onCancel).padding(16.dp),
    )
}

@Composable
internal fun LockScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var reset by remember { mutableIntStateOf(0) }
    var shake by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }

    val activity = remember { ctx.findFragmentActivity() }
    val bioAvail = remember { biometricAvailable(ctx) }
    val faceAvail = remember { faceAvailable(ctx) }
    val bioOn = s.pinBio && activity != null && bioAvail
    val canRecover = s.faceRecovery && activity != null && faceAvail
    var prompting by remember { mutableStateOf(false) }
    val prompt: () -> Unit = {
        if (!prompting && !resetting && activity != null) {
            prompting = true
            showBiometric(activity, onSuccess = { AppLock.locked.value = false }, onEnd = { prompting = false })
        }
    }
    val recover: () -> Unit = {
        if (!prompting && activity != null) {
            prompting = true
            showBiometric(
                activity,
                onSuccess = { resetting = true },
                onEnd = { prompting = false },
                title = "Lupa PIN",
                subtitle = "Verifikasi wajah yang tersimpan di HP",
                negative = "Batal",
                strong = false,
            )
        }
    }

    val owner = LocalLifecycleOwner.current
    LaunchedEffect(bioOn) {
        if (bioOn) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { prompt() }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = "Logo Fr3velora",
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, LineStrong, RoundedCornerShape(16.dp)),
        )
        Spacer(Modifier.height(14.dp))
        Kicker(if (resetting) "Pemulihan PIN" else "Terkunci")
        Spacer(Modifier.height(22.dp))
        if (resetting) {
            ResetPinPad(
                onDone = { pin -> vm.setPin(pin); AppLock.locked.value = false },
                onCancel = { resetting = false },
            )
        } else {
            PinPad(
                title = "Masukkan PIN",
                subtitle = if (wrong) "PIN salah, coba lagi" else if (bioOn) "Atau pindai sidik jari — tunnel/terminal bisa tetap jalan di belakang" else "UI terkunci; layanan background tetap bisa berjalan",
                error = wrong,
                shakeKey = shake,
                resetKey = reset,
                onComplete = { pin ->
                    scope.launch {
                        val ok = withContext(Dispatchers.Default) { checkPin(pin, s.pinHash) }
                        if (ok) {
                            AppLock.locked.value = false
                        } else {
                            wrong = true; shake++; reset++
                        }
                    }
                },
                onBiometric = if (bioOn) prompt else null,
            )
            if (canRecover) {
                Row(
                    Modifier
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = recover)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppIcon(Ic.ScanFace, contentDescription = null, tint = Accent, modifier = Modifier.size(16.dp))
                    Text("Lupa PIN? Verifikasi wajah", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Accent)
                }
            }
        }
    }
}

internal enum class PinTask { ENABLE, DISABLE, CHANGE }
private enum class PinStep { VERIFY, NEW, CONFIRM }

@Composable
private fun PinDialog(task: PinTask, vm: MainViewModel, currentHash: String, onPinSet: () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(if (task == PinTask.ENABLE) PinStep.NEW else PinStep.VERIFY) }
    var first by remember { mutableStateOf("") }
    var reset by remember { mutableIntStateOf(0) }
    var shake by remember { mutableIntStateOf(0) }
    var err by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Bg0).padding(top = 36.dp, bottom = 24.dp, start = 24.dp, end = 24.dp)) {
            PopupBannerHeader(
                title = "Keamanan PIN",
                subtitle = when (task) {
                    PinTask.ENABLE -> "Aktifkan perlindungan aplikasi"
                    PinTask.DISABLE -> "Nonaktifkan perlindungan aplikasi"
                    PinTask.CHANGE -> "Ubah PIN aplikasi"
                },
                kicker = "FR3VELORA • KEAMANAN",
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(0.72f).padding(top = 10.dp),
            )
            Box(Modifier.align(Alignment.TopEnd)) { SmallAction(Ic.Close, "Tutup", onClose) }
            PinPad(
                title = when (step) {
                    PinStep.VERIFY -> "PIN saat ini"
                    PinStep.NEW -> if (task == PinTask.CHANGE) "PIN baru" else "Buat PIN"
                    PinStep.CONFIRM -> "Ulangi PIN"
                },
                subtitle = err ?: when (step) {
                    PinStep.VERIFY -> "Masukkan PIN untuk melanjutkan"
                    PinStep.NEW -> "Pilih $PIN_LEN angka yang mudah kamu ingat"
                    PinStep.CONFIRM -> "Masukkan PIN yang sama sekali lagi"
                },
                error = err != null,
                shakeKey = shake,
                resetKey = reset,
                modifier = Modifier.align(Alignment.Center),
                onComplete = { pin ->
                    when (step) {
                        PinStep.VERIFY -> scope.launch {
                            val ok = withContext(Dispatchers.Default) { checkPin(pin, currentHash) }
                            if (!ok) {
                                err = "PIN salah"; shake++
                            } else if (task == PinTask.DISABLE) {
                                vm.disablePin(); onClose()
                                return@launch
                            } else {
                                err = null; step = PinStep.NEW
                            }
                            reset++
                        }
                        PinStep.NEW -> { first = pin; err = null; step = PinStep.CONFIRM; reset++ }
                        PinStep.CONFIRM -> {
                            if (pin == first) {
                                vm.setPin(pin); onClose()
                                if (task == PinTask.ENABLE) onPinSet()
                            } else {
                                err = "PIN tidak sama, ulangi dari awal"; shake++; step = PinStep.NEW; reset++
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun lockSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Ink,
    checkedTrackColor = Accent,
    checkedBorderColor = Accent,
    uncheckedThumbColor = Text2,
    uncheckedTrackColor = Bg3,
    uncheckedBorderColor = LineStrong,
)

@Composable
internal fun LockPanel(s: AppSettings, vm: MainViewModel) {
    val ctx = LocalContext.current
    var task by remember { mutableStateOf<PinTask?>(null) }
    val bioAvail = remember { biometricAvailable(ctx) }
    val faceAvail = remember { faceAvailable(ctx) }
    val activity = remember { ctx.findFragmentActivity() }

    val enrollFace: () -> Unit = {
        if (activity != null && faceAvail) {
            showBiometric(
                activity,
                onSuccess = { vm.setFaceRecovery(true) },
                onEnd = {},
                title = "Daftarkan pemulihan wajah",
                subtitle = "Verifikasi wajah supaya bisa dipakai kalau lupa PIN",
                negative = "Lewati",
                strong = false,
            )
        }
    }

    Panel(compact = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            IconBadge(Ic.Lock, if (s.pinEnabled) Accent else Text3, size = 32.dp)
            Column(Modifier.weight(1f)) {
                Text("Kunci aplikasi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Text1)
                Text(
                    if (s.pinEnabled) "PIN diminta setiap kali app dibuka, sebentar maupun lama" else "Lindungi app dengan PIN dan sidik jari",
                    fontSize = 10.sp,
                    color = Text2,
                )
            }
            Switch(
                checked = s.pinEnabled,
                onCheckedChange = { task = if (it) PinTask.ENABLE else PinTask.DISABLE },
                colors = lockSwitchColors(),
            )
        }
        AnimatedVisibility(visible = s.pinEnabled) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    IconBadge(Ic.Fingerprint, if (s.pinBio && bioAvail) Accent else Text3, size = 30.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Sidik jari", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Text1)
                        Text(
                            if (bioAvail) "Buka dengan sidik jari, PIN tetap bisa dipakai" else "Belum ada sidik jari terdaftar di HP ini",
                            fontSize = 10.sp,
                            color = Text2,
                        )
                    }
                    Switch(
                        checked = s.pinBio && bioAvail,
                        onCheckedChange = { vm.setPinBio(it) },
                        enabled = bioAvail,
                        colors = lockSwitchColors(),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    IconBadge(Ic.ScanFace, if (s.faceRecovery && faceAvail) Accent else Text3, size = 30.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Pemulihan lupa PIN", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Text1)
                        Text(
                            if (faceAvail) "Lupa PIN? Verifikasi wajah yang tersimpan di HP, lalu buat PIN baru" else "Belum ada wajah atau sidik jari terdaftar di HP ini",
                            fontSize = 10.sp,
                            color = Text2,
                        )
                    }
                    Switch(
                        checked = s.faceRecovery && faceAvail,
                        onCheckedChange = { if (it) enrollFace() else vm.setFaceRecovery(false) },
                        enabled = faceAvail,
                        colors = lockSwitchColors(),
                    )
                }
                GhostButton("Ubah PIN", Ic.Key, { task = PinTask.CHANGE }, Modifier.fillMaxWidth(), compact = true)
            }
        }
    }
    task?.let { PinDialog(it, vm, s.pinHash, onPinSet = enrollFace) { task = null } }
}
