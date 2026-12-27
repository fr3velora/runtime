package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import id.fr3velora.data.ServerEventStream
import id.fr3velora.service.PaymentListenerPrefs
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class CloudSettings(val port: Int, val domain: String, val readErrors: Boolean, val bgDim: Float, val bgType: BgType = BgType.GRID, val autoStart: Boolean = false)
internal data class CloudAccountUiState(
    val serverUrl: String = "https://fr3velora.xyz", val userName: String? = null, val profileUrl: String? = null,
    val email: String? = null, val accountCode: String? = null, val joinedAt: String? = null,
    val vipActive: Boolean? = null, val vipPlan: String? = null, val vipExpiresAt: String? = null,
    val webhookEnabled: Boolean? = null, val isAdmin: Boolean = false,
    val profileBannerUrl: String? = null, val profileBannerType: String? = null,
    val accountKey: String? = null, val busy: Boolean = false, val initializing: Boolean = true,
    val syncing: Boolean = false, val offline: Boolean = false, val syncChoiceRequired: Boolean = false,
    val message: String? = null, val error: String? = null,
) { val loggedIn: Boolean get() = userName != null && accountKey != null }

internal object CloudSync {
    private const val ALIAS = "fr3velora_device_key_aes_v1"
    private const val PREFS = "cloud_account"
    private const val SESSION = "device_key_enc"
    private const val PENDING = "pending_google_pkce_enc"
    private const val USER = "user_name"
    private const val PHOTO = "profile_photo_url"
    private const val ACCOUNT = "account_id"
    private const val PROFILE_EMAIL = "profile_email"
    private const val PROFILE_CODE = "profile_account_code"
    private const val PROFILE_JOINED = "profile_joined_at"
    private const val PROFILE_VIP_ACTIVE = "profile_vip_active"
    private const val PROFILE_VIP_PLAN = "profile_vip_plan"
    private const val PROFILE_VIP_EXPIRES = "profile_vip_expires"
    private const val PROFILE_WEBHOOK = "profile_webhook_enabled"
    private const val SYNC_CHOICE_REQUIRED = "settings_sync_choice_required"
    private const val SYNC_CHOICE_DONE_ID = "settings_sync_choice_done_account"
    private const val SYNC_UPLOAD_LOCAL_FOR_ID = "settings_sync_force_local_account"
    private const val BASE = "https://fr3velora.xyz"
    private val rng = SecureRandom()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(CloudAccountUiState())
    val state = _state.asStateFlow()
    @Volatile private var appContext: Context? = null
    @Volatile private var eventsJob: Job? = null
    @Volatile private var presenceJob: Job? = null
    @Volatile private var profileRefreshJob: Job? = null

    fun initialize(context: Context) {
        val app = context.applicationContext; appContext = app
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val obsolete = p.all.keys.filter { it in setOf("session_enc", "pending_login_enc", "session_expires_at") || it.startsWith("files_base_") || it.startsWith("settings_base_") }
        if (obsolete.isNotEmpty()) {
            val editor = p.edit()
            obsolete.forEach(editor::remove)
            editor.apply()
            runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("fr3velora_cloud_session_v1") }
        }
        val key = runCatching { decrypt(p.getString(SESSION, null)) }.getOrNull()
        val name = p.getString(USER, null)
        val accountId = p.getString(ACCOUNT, null)
        val pendingChoice = !key.isNullOrBlank() && (p.getBoolean(SYNC_CHOICE_REQUIRED, false) || p.getString(SYNC_CHOICE_DONE_ID, null) != accountId)
        if (pendingChoice) p.edit().putBoolean(SYNC_CHOICE_REQUIRED, true).apply()
        _state.value = CloudAccountUiState(
            userName = name.takeIf { !key.isNullOrBlank() },
            profileUrl = p.getString(PHOTO, null).takeIf { !key.isNullOrBlank() },
            email = p.getString(PROFILE_EMAIL, null).takeIf { !key.isNullOrBlank() },
            accountCode = p.getString(PROFILE_CODE, null).takeIf { !key.isNullOrBlank() },
            joinedAt = p.getString(PROFILE_JOINED, null).takeIf { !key.isNullOrBlank() },
            vipActive = if (!key.isNullOrBlank() && p.contains(PROFILE_VIP_ACTIVE)) p.getBoolean(PROFILE_VIP_ACTIVE, false) else null,
            vipPlan = p.getString(PROFILE_VIP_PLAN, null).takeIf { !key.isNullOrBlank() },
            vipExpiresAt = p.getString(PROFILE_VIP_EXPIRES, null).takeIf { !key.isNullOrBlank() },
            webhookEnabled = if (!key.isNullOrBlank() && p.contains(PROFILE_WEBHOOK)) p.getBoolean(PROFILE_WEBHOOK, false) else null,
            accountKey = accountId.takeIf { !key.isNullOrBlank() }, initializing = false, offline = !key.isNullOrBlank() && !pendingChoice,
            syncChoiceRequired = pendingChoice,
            message = if (!key.isNullOrBlank() && !pendingChoice) "Memeriksa sesi akun…" else null,
        )
        if (!key.isNullOrBlank()) {
            startEvents(app, key)
            startPresence(app, key)
            scope.launch { refreshProfile(app, key); syncNow(app) }
        }
    }

    fun beginLogin(context: Context) {
        if (_state.value.busy) return
        appContext = context.applicationContext
        _state.value = _state.value.copy(busy = true, error = null, message = null)
        scope.launch {
            try {
                val verifier = randomSafe(48)
                val challenge = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(StandardCharsets.US_ASCII)), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(PENDING, encrypt(verifier)).apply()
                val uri = Uri.parse("$BASE/api/auth/google").buildUpon().appendQueryParameter("app", "1").appendQueryParameter("app_scheme", "fr3velora").appendQueryParameter("app_code_challenge", challenge).appendQueryParameter("app_code_challenge_method", "S256").build()
                withContext(Dispatchers.Main) {
                    CustomTabsIntent.Builder().build().launchUrl(context, uri)
                    _state.value = _state.value.copy(busy = false, message = "Selesaikan login Google di browser.")
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Login Google tidak dapat dimulai.", message = null)
            }
        }
    }

    fun handleCallback(uri: Uri?): Boolean {
        if (uri?.scheme != "fr3velora" || uri.host != "auth" || uri.path !in listOf(null, "", "/", "/callback")) return false
        val code = uri.getQueryParameter("code")
        val app = appContext ?: return true
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val verifier = runCatching { decrypt(prefs.getString(PENDING, null)) }.getOrNull()
        prefs.edit().remove(PENDING).apply()
        if (code == null || !Regex("^[a-fA-F0-9]{48}$").matches(code) || verifier.isNullOrBlank()) {
            _state.value = _state.value.copy(error = "Callback login tidak valid atau kedaluwarsa. Coba lagi.", message = null)
            return true
        }
        scope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                val result = JSONObject(request("/api/auth/app-login/exchange", "POST", JSONObject().put("code", code).put("code_verifier", verifier).toString()))
                val user = result.getJSONObject("user")
                val deviceKey = result.getString("device_key")
                val accountId = user.getString("id")
                val email = user.optString("email").takeIf { it.isNotBlank() }
                val name = user.optString("username").ifBlank { email ?: "Akun Google" }
                val photo = user.optString("avatar_url").takeIf { it.startsWith("https://") }
                prefs.edit()
                    .putString(SESSION, encrypt(deviceKey))
                    .putString(USER, name)
                    .putString(PHOTO, photo)
                    .putString(ACCOUNT, accountId)
                    .putString(PROFILE_EMAIL, email)
                    .putBoolean(SYNC_CHOICE_REQUIRED, true)
                    .apply()
                _state.value = _state.value.copy(
                    userName = name,
                    profileUrl = photo,
                    email = email,
                    accountKey = accountId,
                    busy = false,
                    offline = false,
                    error = null,
                    syncChoiceRequired = true,
                    message = "Pilih sumber preferensi untuk perangkat ini.",
                )
                PaymentListenerPrefs.clearSkippedNoLogin(app)
                if (id.fr3velora.service.PaymentNotificationListener.hasPending(app)) {
                    BackgroundWorkScheduler.enqueuePaymentFlush(app)
                }
                startEvents(app, deviceKey)
                startPresence(app, deviceKey)
                refreshProfile(app, deviceKey)
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Login Google gagal.", message = null)
            }
        }
        return true
    }

    fun logout() {
        val app = appContext ?: return
        eventsJob?.cancel()
        eventsJob = null
        presenceJob?.cancel()
        presenceJob = null
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(SESSION).remove(USER).remove(PHOTO).remove(ACCOUNT).remove(PENDING)
            .remove(PROFILE_EMAIL).remove(PROFILE_CODE).remove(PROFILE_JOINED).remove(PROFILE_VIP_ACTIVE)
            .remove(PROFILE_VIP_PLAN).remove(PROFILE_VIP_EXPIRES).remove(PROFILE_WEBHOOK).remove(SYNC_CHOICE_REQUIRED)
            .apply()
        _state.value = _state.value.copy(
            userName = null, profileUrl = null, email = null, accountCode = null, joinedAt = null,
            vipActive = null, vipPlan = null, vipExpiresAt = null, webhookEnabled = null,
            accountKey = null, busy = false, syncing = false, offline = false,
            syncChoiceRequired = false,
            message = "Logout berhasil. Pengaturan dan berkas lokal tetap hanya di perangkat.",
            error = null,
        )
    }

    fun reportError(message: String) { _state.value = _state.value.copy(error = message, message = null) }
    fun clearAuthFeedback() { _state.value = _state.value.copy(error = null, message = null) }
    fun welcomeSkipped(context: Context) = false
    fun skipWelcome(context: Context) = Unit

    fun upload(settings: AppSettings) {
        appContext?.let { app ->
            scope.launch {
                deviceKey(app)?.let { refreshProfile(app, it) }
                syncNow(app)
            }
        }
    }

    @Synchronized
    fun refreshProfile(context: Context) {
        val app = context.applicationContext
        val key = deviceKey(app) ?: return
        if (profileRefreshJob?.isActive == true) return
        profileRefreshJob = scope.launch { refreshProfile(app, key) }
    }

    fun download(onReceived: (CloudSettings) -> Unit) {
        appContext?.let { app ->
            scope.launch {
                syncNow(app)
                val s = SettingsRepo(app).flow.first()
                withContext(Dispatchers.Main) {
                    onReceived(CloudSettings(s.port, s.domain, s.readErrors, s.bgDim, s.bgType, s.autoStart))
                }
            }
        }
    }

    fun resolveSyncChoice(context: Context, useAccountData: Boolean) {
        if (!_state.value.loggedIn || !_state.value.syncChoiceRequired || _state.value.syncing) return
        val app = context.applicationContext
        appContext = app
        scope.launch {
            if (!mutex.tryLock()) return@launch
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val accountId = _state.value.accountKey ?: run { mutex.unlock(); return@launch }
            if (!useAccountData) prefs.edit().putString(SYNC_UPLOAD_LOCAL_FOR_ID, accountId).apply()
            _state.value = _state.value.copy(syncing = true, error = null, message = null)
            try {
                val key = decrypt(prefs.getString(SESSION, null)) ?: throw IOException("Sesi perangkat tidak tersedia. Login kembali.")
                val remote = JSONObject(request("/api/device/terminal-settings", "GET", deviceKey = key)).optJSONObject("settings")
                val baselineKey = "settings_baseline_$accountId"
                if (useAccountData && remote != null && remote != JSONObject.NULL) {
                    applyRemote(app, remote)
                    val applied = SettingsRepo(app).flow.first()
                    val mergedHash = settingsHash(applied)
                    if (!remote.has("autoStart") || !remote.has("bgType") || settingsHash(remote) != mergedHash) {
                        request("/api/device/terminal-settings", "PUT", settingsPayload(applied).toString(), key)
                    }
                    prefs.edit()
                        .putString(baselineKey, encrypt(mergedHash))
                        .remove(SYNC_UPLOAD_LOCAL_FOR_ID)
                        .putBoolean(SYNC_CHOICE_REQUIRED, false)
                        .putString(SYNC_CHOICE_DONE_ID, accountId)
                        .apply()
                    _state.value = _state.value.copy(
                        syncing = false, offline = false, syncChoiceRequired = false,
                        error = null, message = "Preferensi akun diterapkan ke perangkat.",
                    )
                } else {
                    val local = SettingsRepo(app).flow.first()
                    request("/api/device/terminal-settings", "PUT", settingsPayload(local).toString(), key)
                    val localHash = settingsHash(local)
                    prefs.edit()
                        .putString(baselineKey, encrypt(localHash))
                        .remove(SYNC_UPLOAD_LOCAL_FOR_ID)
                        .putBoolean(SYNC_CHOICE_REQUIRED, false)
                        .putString(SYNC_CHOICE_DONE_ID, accountId)
                        .apply()
                    _state.value = _state.value.copy(
                        syncing = false, offline = false, syncChoiceRequired = false, error = null,
                        message = if (useAccountData) "Akun belum punya preferensi tersimpan; preferensi perangkat disimpan sebagai data awal." else "Preferensi perangkat dipertahankan dan disimpan ke akun.",
                    )
                }
            } catch (e: Exception) {
                if (useAccountData) {
                    _state.value = _state.value.copy(
                        syncing = false, offline = true,
                        error = e.message ?: "Data akun belum dapat diambil. Coba lagi atau pilih data perangkat.",
                        message = null,
                    )
                } else {
                    prefs.edit()
                        .putBoolean(SYNC_CHOICE_REQUIRED, false)
                        .putString(SYNC_CHOICE_DONE_ID, accountId)
                        .apply()
                    _state.value = _state.value.copy(
                        syncing = false, offline = true, syncChoiceRequired = false, error = null,
                        message = "Preferensi perangkat tetap digunakan; penyimpanan ke akun akan dicoba saat tersambung.",
                    )
                }
                DiagnosticsLog.error("CloudSync", "Pilihan sumber preferensi akun gagal diproses", e)
            } finally {
                mutex.unlock()
            }
        }
    }

    suspend fun syncNow(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        appContext = app
        if (!_state.value.loggedIn || _state.value.syncChoiceRequired || !mutex.tryLock()) return@withContext
        _state.value = _state.value.copy(syncing = true)
        try {
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val key = decrypt(prefs.getString(SESSION, null)) ?: throw IOException("Sesi perangkat tidak tersedia. Login kembali.")
            val raw = JSONObject(request("/api/device/terminal-settings", "GET", deviceKey = key))
            val remote = raw.optJSONObject("settings")
            val accountId = _state.value.accountKey ?: throw IOException("Identitas akun tidak tersedia")
            val baselineKey = "settings_baseline_$accountId"
            val baseline = decrypt(prefs.getString(baselineKey, null))
            val local = SettingsRepo(app).flow.first()
            val forceLocal = prefs.getString(SYNC_UPLOAD_LOCAL_FOR_ID, null) == accountId
            if (forceLocal) {
                request("/api/device/terminal-settings", "PUT", settingsPayload(local).toString(), key)
                prefs.edit().putString(baselineKey, encrypt(settingsHash(local))).remove(SYNC_UPLOAD_LOCAL_FOR_ID).apply()
            } else if (remote == null || remote == JSONObject.NULL) {
                request("/api/device/terminal-settings", "PUT", settingsPayload(local).toString(), key)
                prefs.edit().putString(baselineKey, encrypt(settingsHash(local))).apply()
            } else {
                val remoteHash = settingsHash(remote)
                val localHash = settingsHash(local)
                if (baseline != null && localHash != baseline && remoteHash == baseline) {
                    request("/api/device/terminal-settings", "PUT", settingsPayload(local).toString(), key)
                    prefs.edit().putString(baselineKey, encrypt(localHash)).apply()
                } else {
                    applyRemote(app, remote)
                    val applied = SettingsRepo(app).flow.first()
                    val appliedHash = settingsHash(applied)
                    if (!remote.has("autoStart") || !remote.has("bgType") || settingsHash(remote) != appliedHash) {
                        request("/api/device/terminal-settings", "PUT", settingsPayload(applied).toString(), key)
                    }
                    prefs.edit().putString(baselineKey, encrypt(appliedHash)).apply()
                }
            }
            _state.value = _state.value.copy(
                syncing = false, offline = false, error = null,
                message = "Preferensi umum akun disinkronkan; rahasia dan file tetap di perangkat.",
            )
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                syncing = false, offline = true,
                message = "Sinkronisasi pengaturan menunggu koneksi.", error = null,
            )
            DiagnosticsLog.error("CloudSync", "Sinkronisasi pengaturan akun gagal", e)
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun refreshProfile(context: Context, key: String) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        try {
            val raw = JSONObject(request("/api/device/profile", "GET", deviceKey = key))
            if (deviceKey(app) != key) return@withContext
            val username = raw.optString("username").takeIf { it.isNotBlank() && it != "null" }
            val email = raw.optString("email").takeIf { it.isNotBlank() && it != "null" }
            val avatarRaw = raw.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" }

            val avatarBase = avatarRaw?.let { value ->
                when {
                    value.startsWith("https://") -> value
                    value.startsWith("/") -> BASE + value
                    else -> null
                }
            }

            val avatar = avatarBase?.let {
                Uri.parse(it).buildUpon().appendQueryParameter("profile_refresh", System.currentTimeMillis().toString()).build().toString()
            }
            val code = raw.optString("account_code").takeIf { it.isNotBlank() && it != "null" }
            val joined = raw.optString("created_at").takeIf { it.isNotBlank() && it != "null" }
            val plan = raw.optString("vip_plan").takeIf { it.isNotBlank() && it != "null" }
            val expires = raw.optString("vip_expires_at").takeIf { it.isNotBlank() && it != "null" }
            val bannerPath = raw.optString("profile_banner_url").takeIf { it == "/api/device/profile/banner" }
            val bannerType = raw.optString("profile_banner_type").takeIf { it.startsWith("image/") || it.startsWith("video/") }
            val bannerUrl = bannerPath?.let {
                Uri.parse(BASE + it).buildUpon()
                    .appendQueryParameter("profile_refresh", System.currentTimeMillis().toString())
                    .build().toString()
            }
            val webhook = raw.optBoolean("webhook_enabled", false)

            val isAdmin = runCatching {
                JSONObject(request("/api/device/role", "GET", deviceKey = key)).optBoolean("primary_admin", false)
            }.getOrDefault(false)
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            if (username == null) editor.remove(USER) else editor.putString(USER, username)
            if (avatar == null) editor.remove(PHOTO) else editor.putString(PHOTO, avatar)
            if (email == null) editor.remove(PROFILE_EMAIL) else editor.putString(PROFILE_EMAIL, email)
            if (code == null) editor.remove(PROFILE_CODE) else editor.putString(PROFILE_CODE, code)
            if (joined == null) editor.remove(PROFILE_JOINED) else editor.putString(PROFILE_JOINED, joined)
            if (plan == null) editor.remove(PROFILE_VIP_PLAN) else editor.putString(PROFILE_VIP_PLAN, plan)
            if (expires == null) editor.remove(PROFILE_VIP_EXPIRES) else editor.putString(PROFILE_VIP_EXPIRES, expires)
            editor.putBoolean(PROFILE_VIP_ACTIVE, raw.optBoolean("vip_active", false))
                .putBoolean(PROFILE_WEBHOOK, webhook).apply()
            _state.value = _state.value.copy(
                userName = username ?: _state.value.userName,
                profileUrl = avatar,
                email = email, accountCode = code, joinedAt = joined,
                vipActive = raw.optBoolean("vip_active", false), vipPlan = plan,
                vipExpiresAt = expires, webhookEnabled = webhook, isAdmin = isAdmin,
                profileBannerUrl = bannerUrl, profileBannerType = bannerType,
            )
        } catch (e: Exception) {
            DiagnosticsLog.error("CloudSync", "Gagal mengambil profil akun dari server", e)
        }
    }

    @Synchronized
    private fun startEvents(context: Context, key: String) {
        eventsJob?.cancel()
        eventsJob = ServerEventStream.start(scope, context.applicationContext, key)
    }

    @Synchronized
    private fun startPresence(context: Context, key: String) {
        presenceJob?.cancel()
        val app = context.applicationContext
        presenceJob = scope.launch {
            while (isActive && deviceKey(app) == key) {
                try {
                    val battery = (app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
                        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
                    val model = listOf(Build.MANUFACTURER, Build.MODEL)
                        .filter { it.isNotBlank() }.distinct().joinToString(" ").take(100).ifBlank { "Android" }
                    @Suppress("DEPRECATION")
                    val version = runCatching {
                        app.packageManager.getPackageInfo(app.packageName, 0).versionName
                    }.getOrNull().orEmpty().ifBlank { "unknown" }
                    val payload = JSONObject()
                        .put("device_name", model)
                        .put("battery_percent", battery)
                        .put("app_version", version)
                        .put("fcm_registered", false)
                    request("/api/device/status", "POST", payload.toString(), key)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    DiagnosticsLog.error("CloudSync", "Heartbeat perangkat gagal", e)
                }
                delay(60_000)
            }
        }
    }

    private suspend fun applyRemote(app: Context, remote: JSONObject) {
        val port = remote.optInt("port", -1)
        if (port !in 1024..65535) throw IOException("Port akun tidak valid")
        val domain = remote.optString("domain", "").take(253)
        val readErrors = remote.optBoolean("readErrors", true)
        val dim = remote.optDouble("bgDim", 0.35).toFloat()
        if (!dim.isFinite() || dim !in 0f..0.85f) throw IOException("Redup latar akun tidak valid")
        val repo = SettingsRepo(app)
        val current = repo.flow.first()
        val autoStart = if (remote.has("autoStart")) {
            if (remote.opt("autoStart") !is Boolean) throw IOException("Pilihan mulai otomatis akun tidak valid")
            remote.optBoolean("autoStart")
        } else current.autoStart
        val bgType = if (remote.has("bgType")) {
            val key = remote.optString("bgType")
            BgType.entries.firstOrNull { it.key == key } ?: throw IOException("Jenis latar akun tidak valid")
        } else current.bgType
        val expectedSuffix = if (bgType == BgType.VIDEO) ".vid" else ".img"
        val hasMatchingLocalMedia = current.bgFile.endsWith(expectedSuffix) && File(app.filesDir, current.bgFile).isFile
        val resolvedBgType = if (bgType != BgType.GRID && !hasMatchingLocalMedia) BgType.GRID else bgType
        if (port != current.port) {
            when (PortOwnerManager.releaseIfOwned(port, TerminalManager.sessions.value)) {
                PortReleaseResult.Free, is PortReleaseResult.Released -> Unit
                else -> throw IOException("Port $port sedang digunakan; pengaturan akun tidak diterapkan")
            }
        }
        repo.save(current.copy(port = port, domain = domain, readErrors = readErrors, bgDim = dim, autoStart = autoStart, bgType = resolvedBgType))
        if (HostState.serviceActive.value) HostService.start(app)
    }

    private fun settingsPayload(s: AppSettings) = JSONObject().put(
        "settings",
        JSONObject()
            .put("port", s.port.coerceIn(1024, 65535))
            .put("domain", s.domain.take(253))
            .put("readErrors", s.readErrors)
            .put("bgDim", s.bgDim.coerceIn(0f, 0.85f))
            .put("autoStart", s.autoStart)
            .put("bgType", s.bgType.key),
    )

    private fun settingsHash(s: AppSettings): String =
        sha256(settingsPayload(s).getJSONObject("settings").toString())

    private fun settingsHash(s: JSONObject): String {
        val safe = JSONObject()
            .put("port", s.optInt("port", -1))
            .put("domain", s.optString("domain", ""))
            .put("readErrors", s.optBoolean("readErrors", true))
            .put("bgDim", s.optDouble("bgDim", 0.35))
            .put("autoStart", s.optBoolean("autoStart", false))
            .put("bgType", s.optString("bgType", "grid"))
        return sha256(safe.toString())
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    internal fun deviceKey(context: Context): String? =
        runCatching { decrypt(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(SESSION, null)) }.getOrNull()

    internal fun encryptLocal(value: String): String = encrypt(value)
    internal fun decryptLocal(value: String?): String? = decrypt(value)

    private fun request(path: String, method: String, body: String? = null, deviceKey: String? = null): String {
        val c = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            if (deviceKey != null) setRequestProperty("X-Device-Key", deviceKey)
        }
        try {
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            }
            val code = c.responseCode
            val response = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("Server membalas HTTP $code")
            return response
        } finally {
            c.disconnect()
        }
    }

    private fun encrypt(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(s.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(s: String?): String? {
        if (s.isNullOrBlank()) return null
        val b = Base64.decode(s, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b.copyOfRange(0, 12)))
        return String(c.doFinal(b.copyOfRange(12, b.size)))
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return g.generateKey()
    }

    private fun randomSafe(n: Int): String =
        Base64.encodeToString(ByteArray(n).also(rng::nextBytes), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}