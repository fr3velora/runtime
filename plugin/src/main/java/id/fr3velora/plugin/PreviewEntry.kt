package id.fr3velora.plugin

import androidx.compose.runtime.Composable
import id.fr3velora.PLUGIN_API_VERSION
import id.fr3velora.PluginEntry
import id.fr3velora.PluginHost

/** Nama kelas ini jangan diubah: host mencarinya. */
class PreviewEntry : PluginEntry {
    override val apiVersion = PLUGIN_API_VERSION

    @Composable
    override fun Content(host: PluginHost) {
        DraftScreen(host)
    }
}
