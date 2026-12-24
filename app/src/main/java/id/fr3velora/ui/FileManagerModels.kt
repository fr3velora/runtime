package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun OverlayAnimatedVisibility(
    visible: Boolean,
    enter: EnterTransition,
    exit: ExitTransition,
    content: @Composable () -> Unit,
) {
    androidx.compose.animation.AnimatedVisibility(visible = visible, enter = enter, exit = exit) {
        content()
    }
}

internal sealed interface Dlg {
    data object NewFile : Dlg
    data object NewFolder : Dlg
    data object Reset : Dlg
    data class Rename(val e: SiteEntry) : Dlg
    data class Move(val paths: List<String>) : Dlg
    data class Delete(val paths: List<String>, val label: String) : Dlg
    data class Extract(val e: SiteEntry) : Dlg
}

internal class RowAction(val label: String, val icon: ImageVector, val danger: Boolean = false, val run: () -> Unit)

internal val DATE_FMT = SimpleDateFormat("d MMM yyyy HH:mm", Locale.forLanguageTag("id-ID"))

internal fun fmtDate(ms: Long) = if (ms <= 0) "" else DATE_FMT.format(Date(ms))

internal fun msgStyle(m: String): Pair<ImageVector, Color> = when {
    m.startsWith("Gagal") -> Ic.Alert to Danger
    m == "Dibatalkan" -> Ic.Alert to Warning
    else -> Ic.CircleCheck to Success
}
