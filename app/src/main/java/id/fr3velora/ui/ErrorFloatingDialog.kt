package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ErrorFloatingDialog(error: ErrorPopup, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copyText = remember(error.id) { error.copyText() }
    val hasDistinctDetails = error.details.isNotBlank() && error.details.trim() != error.message.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Danger.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(Ic.Alert, contentDescription = null, tint = Danger, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(28.dp)
                        .background(Bg2, CircleShape),
                ) {
                    AppIcon(Ic.Close, contentDescription = "Tutup dialog error", tint = Text2, modifier = Modifier.size(12.dp))
                }
            }
        },
        title = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Error terdeteksi", color = Text1, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("${error.source}  ·  ${error.timestamp}", color = Text3, fontSize = 10.sp, fontFamily = Mono)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 350.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("PESAN", color = Danger, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = Mono)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Bg2)
                            .clickable {
                                clipboard.setText(AnnotatedString(copyText))
                                Toast.makeText(context, "Detail error disalin", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AppIcon(Ic.Copy, contentDescription = null, tint = Text2, modifier = Modifier.size(14.dp))
                        Text("Salin", color = Text1, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(error.message, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)

                if (hasDistinctDetails) {
                    Text(
                        "DETAIL / STACK TRACE",
                        color = Text2,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = Mono,
                    )
                    Surface(color = Bg2, shape = RoundedCornerShape(12.dp)) {
                        SelectionContainer {
                            Text(
                                error.details,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp)
                                    .padding(12.dp),
                                color = Text2,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                fontFamily = Mono,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        containerColor = Bg1,
        titleContentColor = Text1,
        textContentColor = Text2,
        shape = RoundedCornerShape(24.dp),
    )
}
