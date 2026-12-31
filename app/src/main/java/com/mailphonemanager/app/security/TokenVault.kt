package com.mailphonemanager.app.security

import android.content.Context
import com.google.gson.Gson
import java.security.MessageDigest

data class TokenInfo(
    val accessToken: String,
    val expiresAt: Long,
    val scopes: String = ""
) {
    fun isExpired(now: Long = System.currentTimeMillis()): Boolean = now >= expiresAt - 60_000L
}

/** Guarda tokens OAuth cifrados por conta (email). O token nunca toca o banco Room nem logs. */
class TokenVault(context: Context, crypto: KeystoreCrypto, private val gson: Gson) {
    private val prefs = EncryptedPrefs(context, "mpm_token_vault", crypto)

    private fun key(email: String): String = "tok_" + sha256(email.trim().lowercase())

    fun put(email: String, info: TokenInfo) {
        prefs.putString(key(email), gson.toJson(info))
    }

    fun get(email: String): TokenInfo? =
        prefs.getString(key(email))?.let { runCatching { gson.fromJson(it, TokenInfo::class.java) }.getOrNull() }

    fun remove(email: String) = prefs.remove(key(email))
    fun clear() = prefs.clear()
    fun hasValid(email: String): Boolean = get(email)?.isExpired() == false

    companion object {
        fun sha256(value: String): String =
            MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
