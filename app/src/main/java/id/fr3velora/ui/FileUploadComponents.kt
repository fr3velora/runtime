package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
internal fun UploadPage(
    dir: String,
    busy: Boolean,
    msg: String?,
    progress: OpProgress?,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
) {
    val target = "Tujuan: " + if (dir.isEmpty()) "~ (/root)" else "~ (/root) / " + dir.replace("/", " / ")
    UploadFrame("Upload", target, onBack, busy, msg, progress, onCancel) {
        DropZone("Pilih file", !busy, onPickFiles)
        GhostButton("Upload folder", Ic.Folder, onPickFolder, Modifier.fillMaxWidth(), enabled = !busy)
    }
}

@Composable
internal fun FileTypeIcon(name: String) {
    val accent = FileIcons.accentForName(name)
    val key = FileIcons.assetKey(name)
    val iconResource = DrawableResources.fileTypeIcon(key)
    val motion by rememberInfiniteTransition(label = "filetype_$key").animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2100, easing = LinearEasing), RepeatMode.Reverse),
        label = "filetypeMotion_$key",
    )
    val shape = RoundedCornerShape(9.dp)
    Box(
        Modifier
            .size(30.dp)
            .clip(shape)
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.24f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconResource),
            contentDescription = null,
            modifier = Modifier.size(22.dp).graphicsLayer {
                rotationZ = motion * 1.5f
                translationY = motion * 0.5f.dp.toPx()
                scaleX = 1f + motion * 0.01f
                scaleY = 1f - motion * 0.01f
            },
        )
    }
}

@Composable
internal fun FolderTypeIcon() {
    val accent = Color(0xFF83A8E8)
    val shape = RoundedCornerShape(9.dp)
    Box(
        Modifier
            .size(30.dp)
            .clip(shape)
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.26f), shape),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(Ic.Folder, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
    }
}

@Composable
internal fun PlainIcon(icon: ImageVector, tint: Color) {
    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
        AppIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

internal class HighlightTransformation(private val ext: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val src = text.text
        val styled = buildAnnotatedString {
            var start = 0
            while (true) {
                val nl = src.indexOf('\n', start)
                val end = if (nl < 0) src.length else nl
                if (end - start > 2000) append(src.substring(start, end)) else append(highlight(src.substring(start, end), ext))
                if (nl < 0) break
                append('\n')
                start = nl + 1
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

internal class Sym(val label: String, val text: String, val back: Int = 0)

internal val SYMBOLS = listOf(
    Sym("Tab", "  "), Sym("{ }", "{}", 1), Sym("( )", "()", 1), Sym("[ ]", "[]", 1), Sym("\" \"", "\"\"", 1), Sym("' '", "''", 1),
    Sym("<", "<"), Sym(">", ">"), Sym("/", "/"), Sym(";", ";"), Sym(":", ":"), Sym("=", "="), Sym("#", "#"),
    Sym("$", "$"), Sym("&", "&"), Sym("|", "|"), Sym("!", "!"), Sym("-", "-"), Sym("_", "_"), Sym("\\", "\\"),
)

@Composable
internal fun EditorAction(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(Bg2)
            .border(1.dp, LineStrong, shape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(icon, contentDescription = description, tint = Text1, modifier = Modifier.size(16.dp))
    }
}
