package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.content.Context
import android.content.ContextWrapper
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.size
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal const val PIN_LEN = 6

object AppLock {

    val locked = MutableStateFlow(false)
    val enabledFlow = MutableStateFlow(false)
    val ready = MutableStateFlow(false)
    val initializationError = MutableStateFlow<String?>(null)

    private var initialized = false
    private var skipNext = false

    fun init(enabled: Boolean) {
        enabledFlow.value = enabled
        if (!initialized) {
            initialized = true
            locked.value = enabled
        }
        initializationError.value = null
        ready.value = true
    }

    fun suspendOnce() { skipNext = true }

    fun onStop(changingConfig: Boolean) {
        if (!enabledFlow.value || changingConfig) return
        if (skipNext) { skipNext = false; return }
        locked.value = true
    }

    fun onResume() { skipNext = false }
}

private fun hashPin(pin: String, salt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }): String {
    val h = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)).encoded
    return Base64.encodeToString(salt, Base64.NO_WRAP) + ":" + Base64.encodeToString(h, Base64.NO_WRAP)
}

internal fun makePinHash(pin: String): String = hashPin(pin)

internal fun checkPin(pin: String, stored: String): Boolean {
    val parts = stored.split(":")
    if (parts.size != 2) return false
    val salt = runCatching { Base64.decode(parts[0], Base64.NO_WRAP) }.getOrNull() ?: return false
    return MessageDigest.isEqual(hashPin(pin, salt).toByteArray(), stored.toByteArray())
}

internal fun biometricAvailable(ctx: Context): Boolean =
    BiometricManager.from(ctx).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

internal tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

internal fun faceAvailable(ctx: Context): Boolean =
    BiometricManager.from(ctx).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

internal fun showBiometric(
    act: FragmentActivity,
    onSuccess: () -> Unit,
    onEnd: () -> Unit,
    title: String = "Buka Fr3velora",
    subtitle: String = "Pindai sidik jari",
    negative: String = "Pakai PIN",
    strong: Boolean = true,
) {
    val cb = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onEnd(); onSuccess() }
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onEnd() }
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButtonText(negative)
        .setAllowedAuthenticators(if (strong) BIOMETRIC_STRONG else BIOMETRIC_WEAK)
        .build()
    BiometricPrompt(act, ContextCompat.getMainExecutor(act), cb).authenticate(info)
}
