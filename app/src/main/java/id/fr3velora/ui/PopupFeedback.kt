package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal data class PopupFeedbackMessage(
    val id: Long,
    val text: String,
    val isError: Boolean,
)

internal object PopupFeedbackBus {
    private val mutableEvents = MutableSharedFlow<PopupFeedbackMessage>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events = mutableEvents.asSharedFlow()
    private var nextId = 0L

    @Synchronized
    fun show(text: String, isError: Boolean = false) {
        if (text.isBlank()) return
        mutableEvents.tryEmit(PopupFeedbackMessage(++nextId, text.take(180), isError))
    }
}
