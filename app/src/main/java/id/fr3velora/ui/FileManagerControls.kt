package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun BarButton(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, tint: Color = Text1, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AppIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (tint == Text1) Text2 else tint, maxLines = 1)
    }
}

@Composable
internal fun SelectionBar(
    busy: Boolean,
    canRename: Boolean,
    onCopy: () -> Unit,
    onCopyPaths: () -> Unit,
    onCut: () -> Unit,
    onZip: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onBackup: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(shape)
            .background(Bg1)
            .border(1.dp, LineStrong, shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BarButton(Ic.Copy, "Salin", Modifier.weight(1f), enabled = !busy, onClick = onCopy)
        BarButton(Ic.Scissors, "Potong", Modifier.weight(1f), enabled = !busy, onClick = onCut)
        BarButton(Ic.Archive, "ZIP", Modifier.weight(1f), enabled = !busy, onClick = onZip)
        BarButton(Ic.Trash, "Hapus", Modifier.weight(1f), enabled = !busy, tint = Danger, onClick = onDelete)
        Box(Modifier.weight(1f)) {
            BarButton(Ic.More, "Lainnya", Modifier.fillMaxWidth(), enabled = !busy) { more = true }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }, modifier = Modifier.background(Bg2)) {
                if (canRename) MenuAction("Ganti nama", Ic.PenLine) { more = false; onRename() }
                MenuAction("Salin jalur", Ic.Clipboard) { more = false; onCopyPaths() }
                MenuAction("Backup ZIP ke folder…", Ic.Archive) { more = false; onBackup() }
                MenuAction("Pindahkan ke…", Ic.ArrowRight) { more = false; onMove() }
            }
        }
    }
}

@Composable
internal fun MenuAction(label: String, icon: ImageVector, danger: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, fontSize = 13.sp) },
        leadingIcon = { AppIcon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
        colors = MenuDefaults.itemColors(
            textColor = if (danger) Danger else Text1,
            leadingIconColor = if (danger) Danger else Text2,
        ),
        onClick = onClick,
    )
}

@Composable
internal fun PasteBar(clip: Clip, busy: Boolean, onPaste: () -> Unit, onCancel: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(shape)
            .background(Bg1)
            .border(1.dp, Accent.copy(alpha = 0.5f), shape)
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconBadge(if (clip.cut) Ic.Scissors else Ic.Copy, Accent, size = 34.dp)
        Column(Modifier.weight(1f)) {
            Text("${clip.paths.size} item", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Text1, maxLines = 1)
            Text(if (clip.cut) "Dipotong" else "Disalin", fontSize = 11.sp, color = Text2, maxLines = 1)
        }
        ToolButton("Batal", Ic.Close, enabled = !busy, onClick = onCancel)
        ToolButton("Tempel", Ic.Clipboard, primary = true, enabled = !busy, onClick = onPaste)
    }
}

@Composable
internal fun ProgressCard(p: OpProgress?, onCancel: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val f = p?.fraction
    val animated by animateFloatAsState(f ?: 0f, label = "progress")
    val current = p?.current.orEmpty()
    val detail = when {
        p == null -> ""
        p.bytes && p.total > 0 -> "${humanSize(p.done)} / ${humanSize(p.total)}"
        p.total > 0 -> "${p.done} / ${p.total} item"
        p.done > 0 -> "${p.done} item"
        else -> ""
    }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Bg2).border(1.dp, LineStrong, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(p?.title ?: "Memproses…", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Text1, maxLines = 1)
                if (current.isNotEmpty()) {
                    Text(current, fontFamily = Mono, fontSize = 11.sp, color = Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (f != null) Text("${(f * 100).toInt()}%", fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Accent)
            val pill = RoundedCornerShape(8.dp)
            Row(
                Modifier
                    .clip(pill)
                    .border(1.dp, Danger.copy(alpha = 0.5f), pill)
                    .clickable(role = Role.Button, onClickLabel = "Batalkan", onClick = onCancel)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                AppIcon(Ic.Close, contentDescription = null, tint = Danger, modifier = Modifier.size(13.dp))
                Text("Batal", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Danger)
            }
        }
        if (f != null) {
            LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth().clip(CircleShape), color = Accent, trackColor = Bg3)
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape), color = Accent, trackColor = Bg3)
        }
        if (detail.isNotEmpty()) Text(detail, fontFamily = Mono, fontSize = 10.sp, color = Text3, maxLines = 1)
    }
}

@Composable
internal fun SortMenu(key: SortKey, asc: Boolean, onPick: (SortKey) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SmallAction(Ic.Sort, "Urutkan") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(Bg2)) {
            SortKey.values().forEach { k ->
                val on = k == key
                DropdownMenuItem(
                    text = { Text(k.label, fontSize = 13.sp) },
                    leadingIcon = {
                        if (on) AppIcon(if (asc) Ic.ChevronUp else Ic.ChevronDown, contentDescription = null, modifier = Modifier.size(16.dp))
                        else Spacer(Modifier.size(16.dp))
                    },
                    colors = MenuDefaults.itemColors(
                        textColor = if (on) Accent else Text1,
                        leadingIconColor = if (on) Accent else Text2,
                    ),
                    onClick = { open = false; onPick(k) },
                )
            }
        }
    }
}

@Composable
internal fun SearchBar(value: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(Bg2)
            .border(1.dp, LineStrong, shape)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppIcon(Ic.Search, contentDescription = null, tint = Text3, modifier = Modifier.size(16.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text("Cari di folder ini…", fontFamily = Mono, fontSize = 13.sp, color = Text3, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = Mono, fontSize = 13.sp, color = Text1),
                cursorBrush = SolidColor(Accent),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Box(
            Modifier.size(32.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Tutup pencarian", onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(Ic.Close, contentDescription = "Tutup pencarian", tint = Text2, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun StaggerIn(index: Int, firstTime: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val p = remember { Animatable(if (firstTime && index < 14) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay(index * 40L)
            p.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
    }
    Box(modifier.graphicsLayer { alpha = p.value; translationY = (1f - p.value) * -28.dp.toPx() }) { content() }
}

@Composable
internal fun SkeletonRow(phase: State<Float>) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer { alpha = 0.45f + 0.3f * ((sin(phase.value * 2f * PI.toFloat()) + 1f) / 2f) }
            .clip(shape)
            .background(Bg1)
            .border(1.dp, Line, shape)
            .padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Bg3))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth(0.55f).height(10.dp).clip(CircleShape).background(Bg3))
            Box(Modifier.fillMaxWidth(0.3f).height(8.dp).clip(CircleShape).background(Bg2))
        }
    }
}

@Composable
internal fun Breadcrumb(dir: String, onGo: (String) -> Unit) {
    val parts = if (dir.isEmpty()) emptyList() else dir.split('/')
    val shape = RoundedCornerShape(11.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Bg1)
            .border(1.dp, Line, shape)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(Ic.Folder, contentDescription = null, tint = Accent, modifier = Modifier.padding(start = 3.dp, end = 2.dp).size(14.dp))
        Crumb("~", parts.isEmpty()) { onGo("") }
        parts.forEachIndexed { i, p ->
            AppIcon(Ic.ChevronRight, contentDescription = null, tint = Text3, modifier = Modifier.size(12.dp))
            Crumb(p, i == parts.lastIndex) { onGo(parts.take(i + 1).joinToString("/")) }
        }
    }
}

@Composable
internal fun Crumb(label: String, current: Boolean, onClick: () -> Unit) {
    Text(
        label,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = !current, onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
        fontFamily = Mono,
        fontSize = 12.sp,
        fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
        color = if (current) Text1 else Text2,
        maxLines = 1,
    )
}

@Composable
internal fun EmptyFolder(
    text: String,
    onCreateFolder: (() -> Unit)? = null,
    onImport: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(Ic.Folder, contentDescription = null, tint = Text3, modifier = Modifier.size(42.dp))
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Text1)
        Text(
            "Buat folder baru atau impor berkas untuk mulai.",
            fontSize = 13.sp,
            color = Text2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onCreateFolder != null) {
                ToolButton(text = "Buat folder", icon = Ic.FolderPlus, primary = true, onClick = onCreateFolder)
            }
            if (onImport != null) {
                ToolButton(text = "Impor", icon = Ic.CloudUpload, onClick = onImport)
            }
        }
    }
}

@Composable
internal fun ToolButton(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val fg = tint ?: if (primary) Ink else Text1
    Row(
        modifier
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .background(if (primary) Accent else Bg2)
            .then(if (primary) Modifier else Modifier.border(1.dp, LineStrong, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        AppIcon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
}

@Composable
internal fun FileManagerActionButton(
    text: String,
    iconRes: Int,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val foreground = if (primary) Ink else Text1
    Row(
        modifier
            .height(44.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(if (primary) Accent else Bg1)
            .then(if (primary) Modifier else Modifier.border(1.dp, LineStrong, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = foreground, maxLines = 1)
    }
}

@Composable
internal fun CheckDot(checked: Boolean) {
    val shape = RoundedCornerShape(7.dp)
    val scale by animateFloatAsState(
        if (checked) 1f else 0.9f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "check",
    )
    Box(
        Modifier
            .size(24.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (checked) Accent else Bg2)
            .border(1.dp, if (checked) Accent else LineStrong, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) AppIcon(Ic.Check, contentDescription = null, tint = Ink, modifier = Modifier.size(14.dp))
    }
}
