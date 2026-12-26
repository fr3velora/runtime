package id.fr3velora

import androidx.compose.runtime.Composable

/** Naikkan kalau PluginEntry / PluginHost berubah; host lama akan menolak plugin yang tidak cocok. */
const val PLUGIN_API_VERSION = 1

class PluginHost(val vm: MainViewModel)

interface PluginEntry {
    val apiVersion: Int

    @Composable
    fun Content(host: PluginHost)
}
