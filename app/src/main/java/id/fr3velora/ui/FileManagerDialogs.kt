package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun NameDialog(
    title: String,
    label: String,
    initial: String,
    confirm: String,
    supporting: String? = null,
    selectStem: Boolean = false,
    allowEmpty: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val stemEnd = if (selectStem && initial.lastIndexOf('.') > 0) initial.lastIndexOf('.') else initial.length
    var v by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, stemEnd))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val ok = allowEmpty || v.text.isNotBlank()
    val sup: (@Composable () -> Unit)? = if (supporting == null) null else ({ Text(supporting, fontSize = 11.sp) })
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Bg2,
        titleContentColor = Text1,
        textContentColor = Text2,
        title = { PopupBannerHeader(title, label, "FR3VELORA • FILES") },
        text = {
            OutlinedTextField(
                value = v,
                onValueChange = { v = it },
                label = { Text(label) },
                supportingText = sup,
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                textStyle = TextStyle(fontFamily = Mono, fontSize = 13.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = LineStrong,
                    focusedLabelColor = Accent,
                    unfocusedLabelColor = Text2,
                    cursorColor = Accent,
                    focusedContainerColor = Bg1,
                    unfocusedContainerColor = Bg1,
                    focusedTextColor = Text1,
                    unfocusedTextColor = Text1,
                    focusedSupportingTextColor = Text3,
                    unfocusedSupportingTextColor = Text3,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(v.text.trim()) },
                enabled = ok,
                modifier = Modifier.height(42.dp),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = Ink,
                    disabledContainerColor = Bg3,
                    disabledContentColor = Text3,
                ),
            ) { Text(confirm, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = Text1) } },
    )
}

@Composable
internal fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Bg2,
        titleContentColor = Text1,
        textContentColor = Text2,
        title = { PopupBannerHeader(title, kicker = "FR3VELORA • KONFIRMASI") },
        text = { Text(text) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.height(42.dp),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Danger, contentColor = Color.White),
            ) { Text(confirm, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = Text1) } },
    )
}

@Composable
internal fun UploadFrame(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    busy: Boolean,
    msg: String?,
    progress: OpProgress?,
    onCancel: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SmallAction(Ic.ArrowLeft, "Kembali", onBack)
            Column {
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Text1)
                Text(subtitle, fontFamily = Mono, fontSize = 11.sp, color = Text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        content()
        if (busy) ProgressCard(progress, onCancel)
        msg?.let {
            val (icon, color) = msgStyle(it)
            Banner(icon, it, color)
        }
    }
}

@Composable
internal fun DropZone(label: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val line = LineStrong
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 190.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .background(Bg1)
            .drawBehind {
                drawRoundRect(
                    color = line,
                    cornerRadius = CornerRadius(24.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 16f))),
                )
            }
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        AppIcon(Ic.CloudUpload, contentDescription = label, tint = Text1, modifier = Modifier.size(56.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Text1)
    }
}
