package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

sealed interface DistroState {
    data object NotInstalled : DistroState
    data class Installing(val step: String, val fraction: Float?) : DistroState
    data object Ready : DistroState
    data class Failed(val message: String) : DistroState
}

class LaunchSpec(val exe: String, val args: List<String>, val env: List<String>, val cwd: String)
