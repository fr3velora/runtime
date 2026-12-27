package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "webhost")

data class AppSettings(
    val port: Int = 8080,
    val token: String = "",
    val domain: String = "",
    val startupCommand: String = "",
    val startupDirectory: String = "",
    val autoStart: Boolean = false,
    val readErrors: Boolean = true,
    val bgType: BgType = BgType.GRID,

    val bgFile: String = "",

    val bgDim: Float = 0.35f,

    val pinHash: String = "",
    val pinBio: Boolean = true,

    val faceRecovery: Boolean = false,


    val brandTitle: String = "FR3VELORA",
    val brandTagline: String = "Host · Tunnel · Terminal",
    val welcomeText: String = "Selamat datang,",
    val roleLabel: String = "OPERATOR",
    val creditLine: String = "",
    val liveLabel: String = "LIVE",
) {
    val pinEnabled: Boolean get() = pinHash.isNotEmpty()
}

class SettingsRepo(context: Context) {
    private val ctx = context.applicationContext

    private object K {
        val PORT = intPreferencesKey("port")
        val TOKEN = stringPreferencesKey("token")
        val DOMAIN = stringPreferencesKey("domain")
        val STARTUP_COMMAND = stringPreferencesKey("startup_command")
        val STARTUP_DIRECTORY = stringPreferencesKey("startup_directory")
        val AUTO = booleanPreferencesKey("auto_start")
        val READ_ERRORS = booleanPreferencesKey("read_errors")
        val BG_TYPE = stringPreferencesKey("bg_type")
        val BG_FILE = stringPreferencesKey("bg_file")
        val BG_DIM = floatPreferencesKey("bg_dim")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_BIO = booleanPreferencesKey("pin_bio")
        val FACE_RECOVERY = booleanPreferencesKey("face_recovery")
        val BRAND_TITLE = stringPreferencesKey("brand_title")
        val BRAND_TAGLINE = stringPreferencesKey("brand_tagline")
        val WELCOME_TEXT = stringPreferencesKey("welcome_text")
        val ROLE_LABEL = stringPreferencesKey("role_label")
        val CREDIT_LINE = stringPreferencesKey("credit_line")
        val LIVE_LABEL = stringPreferencesKey("live_label")
    }

    val flow: Flow<AppSettings> = ctx.dataStore.data.map { p ->
        AppSettings(
            port = p[K.PORT] ?: 8080,
            token = p[K.TOKEN] ?: "",
            domain = p[K.DOMAIN] ?: "",
            startupCommand = p[K.STARTUP_COMMAND] ?: "",
            startupDirectory = p[K.STARTUP_DIRECTORY] ?: "",
            autoStart = p[K.AUTO] ?: false,
            readErrors = p[K.READ_ERRORS] ?: true,
            bgType = BgType.fromKey(p[K.BG_TYPE]),
            bgFile = p[K.BG_FILE] ?: "",
            bgDim = p[K.BG_DIM] ?: 0.35f,
            pinHash = p[K.PIN_HASH] ?: "",
            pinBio = p[K.PIN_BIO] ?: true,
            faceRecovery = p[K.FACE_RECOVERY] ?: false,
            brandTitle = p[K.BRAND_TITLE] ?: "FR3VELORA",
            brandTagline = p[K.BRAND_TAGLINE] ?: "Host · Tunnel · Terminal",
            welcomeText = p[K.WELCOME_TEXT] ?: "Selamat datang,",
            roleLabel = p[K.ROLE_LABEL] ?: "OPERATOR",
            creditLine = p[K.CREDIT_LINE] ?: "",
            liveLabel = p[K.LIVE_LABEL] ?: "LIVE",
        )
    }

    suspend fun save(s: AppSettings) {
        ctx.dataStore.edit { p ->
            p[K.PORT] = s.port
            p[K.TOKEN] = s.token
            p[K.DOMAIN] = s.domain
            p[K.STARTUP_COMMAND] = s.startupCommand
            p[K.STARTUP_DIRECTORY] = s.startupDirectory
            p[K.AUTO] = s.autoStart
            p[K.READ_ERRORS] = s.readErrors
            p[K.BG_TYPE] = s.bgType.key
            p[K.BG_FILE] = s.bgFile
            p[K.BG_DIM] = s.bgDim
            p[K.PIN_HASH] = s.pinHash
            p[K.PIN_BIO] = s.pinBio
            p[K.FACE_RECOVERY] = s.faceRecovery
            p[K.BRAND_TITLE] = s.brandTitle
            p[K.BRAND_TAGLINE] = s.brandTagline
            p[K.WELCOME_TEXT] = s.welcomeText
            p[K.ROLE_LABEL] = s.roleLabel
            p[K.CREDIT_LINE] = s.creditLine
            p[K.LIVE_LABEL] = s.liveLabel
        }
    }
}
