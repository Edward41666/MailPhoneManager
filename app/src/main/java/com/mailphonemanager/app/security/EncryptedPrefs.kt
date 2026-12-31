package com.mailphonemanager.app.security

import android.content.Context

/** SharedPreferences com todos os valores cifrados pelo Keystore. */
class EncryptedPrefs(context: Context, name: String, private val crypto: KeystoreCrypto) {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun putString(key: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(key) else putString(key, crypto.encryptString(value))
        }.apply()
    }

    fun getString(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return crypto.decryptString(stored)
    }

    fun remove(key: String) = prefs.edit().remove(key).apply()
    fun clear() = prefs.edit().clear().apply()
    fun keys(): Set<String> = prefs.all.keys.toSet()
}
