package id.fr3velora.service

import android.content.Context

internal object PaymentListenerPrefs {
    private const val PREFS = "payment_listener_presentation"
    private const val POPUP = "popup_enabled"
    private const val SPEECH = "payment_speech_enabled"
    private const val SOURCES = "wallet_sources"
    private const val SKIPPED_NO_LOGIN = "skipped_no_login_count"
    private const val SKIPPED_LAST_AMOUNT = "skipped_last_amount"
    private const val SKIPPED_LAST_AT = "skipped_last_at"

    val knownWallets: Map<String, String> = linkedMapOf(
        "id.dana" to "DANA",
        "ovo.id" to "OVO",
        "com.gojek.app" to "GoPay / Gojek",
        "com.gojek.gopay" to "GoPay (Aplikasi)",
        "com.shopee.id" to "ShopeePay / Shopee",
        "com.shopeepay.id" to "ShopeePay (Aplikasi)",
        "com.telkom.mwallet" to "LinkAja",
        "com.doku.wallet" to "DOKU",
        "com.astrapay" to "AstraPay",
    )

    @Volatile
    private var cachedWallets: Set<String>? = null

    fun popupEnabled(context: Context): Boolean = prefs(context).getBoolean(POPUP, true)
    fun setPopupEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(POPUP, enabled).apply()
    fun speechEnabled(context: Context): Boolean = prefs(context).getBoolean(SPEECH, true)
    fun setSpeechEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(SPEECH, enabled).apply()

    fun selectedWallets(context: Context): Set<String> {
        cachedWallets?.let { return it }
        val raw = prefs(context).getString(SOURCES, null)
        val parsed = if (raw == null) setOf("id.dana") else raw.split(',').filter { it in knownWallets }.toSet()
        cachedWallets = parsed
        return parsed
    }

    fun isWalletEnabled(context: Context, packageName: String): Boolean =
        packageName in knownWallets && packageName in selectedWallets(context)

    fun updateWalletSelection(context: Context, packageName: String, enabled: Boolean): Set<String> {
        if (packageName !in knownWallets) return selectedWallets(context)
        val next = selectedWallets(context).toMutableSet()
        if (enabled) next.add(packageName) else next.remove(packageName)
        val immutable = next.toSet()
        cachedWallets = immutable
        prefs(context).edit().putString(SOURCES, immutable.sorted().joinToString(",")).apply()
        return immutable
    }

    fun recordSkippedNoLogin(context: Context, amount: Long) {
        val p = prefs(context)
        p.edit()
            .putInt(SKIPPED_NO_LOGIN, p.getInt(SKIPPED_NO_LOGIN, 0) + 1)
            .putLong(SKIPPED_LAST_AMOUNT, amount)
            .putLong(SKIPPED_LAST_AT, System.currentTimeMillis())
            .apply()
    }

    fun clearSkippedNoLogin(context: Context) {
        prefs(context).edit()
            .remove(SKIPPED_NO_LOGIN)
            .remove(SKIPPED_LAST_AMOUNT)
            .remove(SKIPPED_LAST_AT)
            .apply()
    }

    fun skippedNoLoginCount(context: Context): Int = prefs(context).getInt(SKIPPED_NO_LOGIN, 0)
    fun skippedLastAmount(context: Context): Long = prefs(context).getLong(SKIPPED_LAST_AMOUNT, 0L)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
