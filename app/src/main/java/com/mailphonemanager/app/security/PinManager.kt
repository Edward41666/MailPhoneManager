package com.mailphonemanager.app.security

import android.content.Context
import com.mailphonemanager.app.core.PinHasher

/** PIN de 4 a 6 dígitos armazenado somente como hash PBKDF2 dentro de prefs cifradas pelo Keystore. */
class PinManager(context: Context, crypto: KeystoreCrypto) {
    private val prefs = EncryptedPrefs(context, "mpm_pin", crypto)

    fun hasPin(): Boolean = prefs.getString(KEY) != null

    fun setPin(pin: String) {
        require(PIN_REGEX.matches(pin)) { "O PIN deve ter de 4 a 6 dígitos." }
        prefs.putString(KEY, PinHasher.encode(pin.toCharArray()))
    }

    fun verify(pin: String): Boolean {
        if (!PIN_REGEX.matches(pin)) return false
        val record = prefs.getString(KEY) ?: return false
        return PinHasher.verify(pin.toCharArray(), record)
    }

    fun clear() = prefs.remove(KEY)

    companion object {
        private const val KEY = "pin_record"
        private val PIN_REGEX = Regex("^\\d{4,6}$")
    }
}
