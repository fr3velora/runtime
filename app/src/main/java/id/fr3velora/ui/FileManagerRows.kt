package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FileRow(
    e: SiteEntry,
    selected: Boolean,
    selecting: Boolean,
    compact: Boolean,
    dimmed: Boolean,
    actions: List<RowAction>,
    onTap: () -> Unit,
    onLong: () -> Unit,
    onToggle: () -> Unit,
    onExtract: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    var menu by remember { mutableStateOf(false) }
    val archive = !e.isDir && isArchiveName(e.name)
    val date = fmtDate(e.modified)
    val meta = (if (e.isDir) "${e.children} item" else humanSize(e.size)) + if (date.isEmpty()) "" else " · $date"
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 50.dp else 58.dp)
            .alpha(if (dimmed) 0.5f else 1f)
            .clip(shape)
            .background(if (selected) Accent.copy(alpha = 0.08f) else Bg1)
            .border(1.dp, if (selected) Accent.copy(alpha = 0.6f) else Line, shape)
            .combinedClickable(role = Role.Button, onClick = onTap, onLongClick = onLong)
            .padding(start = 9.dp, end = 5.dp, top = if (compact) 5.dp else 7.dp, bottom = if (compact) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Checkbox, onClickLabel = "Pilih", onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            when {
                selected || selecting -> CheckDot(selected)
                e.isDir -> FolderTypeIcon()
                else -> FileTypeIcon(e.name)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(e.name, fontFamily = Mono, fontSize = if (compact) 11.sp else 12.sp, color = Text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta, fontFamily = Mono, fontSize = if (compact) 9.sp else 10.sp, color = Text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (archive && !selecting) {
            val pill = RoundedCornerShape(8.dp)
            Row(
                Modifier
                    .clip(pill)
                    .background(Accent.copy(alpha = 0.12f))
                    .border(1.dp, Accent.copy(alpha = 0.4f), pill)
                    .clickable(role = Role.Button, onClickLabel = "Ekstrak", onClick = onExtract)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                AppIcon(Ic.Package, contentDescription = null, tint = Accent, modifier = Modifier.size(13.dp))
                Text("Ekstrak", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Accent)
            }
        }
        if (!selecting) {
            Box {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Menu", onClick = { menu = true }),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(Ic.More, contentDescription = "Menu", tint = Text2, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(Bg2)) {
                    actions.forEach { a ->
                        DropdownMenuItem(
                            text = { Text(a.label, fontSize = 13.sp) },
                            leadingIcon = { AppIcon(a.icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            colors = MenuDefaults.itemColors(
                                textColor = if (a.danger) Danger else Text1,
                                leadingIconColor = if (a.danger) Danger else Text2,
                            ),
                            onClick = { menu = false; a.run() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EntryRow(
    leading: @Composable () -> Unit,
    name: String,
    meta: String,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(shape)
            .background(Bg1)
            .border(1.dp, Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        leading()
        Text(name, modifier = Modifier.weight(1f), fontFamily = Mono, fontSize = 12.sp, color = Text1, maxLines = 1)
        Text(meta, fontFamily = Mono, fontSize = 11.sp, color = Text2, maxLines = 1)
    }
}

@Composable
internal fun MenuCard(icon: ImageVector, title: String, sub: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .background(Bg1)
            .border(1.dp, LineStrong, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBadge(icon, Text2, size = 34.dp)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Text1)
            Text(sub, fontSize = 11.sp, color = Text2, maxLines = 1)
        }
        AppIcon(Ic.ChevronRight, contentDescription = null, tint = Text3, modifier = Modifier.size(14.dp))
    }
}
