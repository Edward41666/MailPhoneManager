package com.mailphonemanager.app.data.temp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mailphonemanager.app.network.TempMailApi
import com.mailphonemanager.app.network.TempMailMessage
import com.mailphonemanager.app.network.TempMailNewRequest
import com.mailphonemanager.app.security.EncryptedPrefs
import com.mailphonemanager.app.security.KeystoreCrypto

data class TempMailSession(
    val address: String = "",
    val token: String = "",
    val createdAt: Long = 0L
)

/**
 * Caixas de e-mail temporárias via backend público do temp-mail.io (sem chave, sem conta).
 * Vários endereços ficam salvos e cifrados pelo Android Keystore no aparelho; a caixa vive
 * no provedor, as mensagens gratuitas duram cerca de 1 dia e o endereço para de receber
 * depois de horas sem uso.
 */
class TempMailRepository(
    context: Context,
    crypto: KeystoreCrypto,
    private val gson: Gson,
    private val api: TempMailApi
) {
    private val prefs = EncryptedPrefs(context, "mpm_temp_mail", crypto)

    fun sessions(): List<TempMailSession> {
        val raw = prefs.getString(KEY_SESSIONS) ?: return emptyList()
        val type = object : TypeToken<List<TempMailSession>>() {}.type
        val list: List<TempMailSession> = runCatching<List<TempMailSession>> {
            gson.fromJson<List<TempMailSession>>(raw, type)
        }.getOrNull().orEmpty()
        return list.filter { it.address.isNotBlank() }.sortedByDescending { it.createdAt }
    }

    fun current(): TempMailSession? {
        val list = sessions()
        val selected = prefs.getString(KEY_CURRENT)
        return list.firstOrNull { it.address == selected } ?: list.firstOrNull()
    }

    fun select(address: String) {
        prefs.putString(KEY_CURRENT, address)
    }

    suspend fun generateAddress(): Result<TempMailSession> = runCatching {
        val account = api.createEmail(TempMailNewRequest())
        if (account.email.isBlank()) error("O provedor não devolveu um endereço.")
        val session = TempMailSession(
            address = account.email,
            token = account.token,
            createdAt = System.currentTimeMillis()
        )
        val updated = (listOf(session) + sessions().filterNot { it.address == session.address }).take(MAX_SAVED)
        saveSessions(updated)
        prefs.putString(KEY_CURRENT, session.address)
        session
    }

    suspend fun messages(address: String? = current()?.address): Result<List<TempMailMessage>> = runCatching {
        val target = address?.takeIf { it.isNotBlank() } ?: error("Nenhum endereço temporário ativo.")
        api.messages(target)
    }

    /** Tira um endereço da lista local; as caixas no provedor expiram sozinhas. */
    fun removeLocal(address: String) {
        val remaining = sessions().filterNot { it.address == address }
        saveSessions(remaining)
        if (prefs.getString(KEY_CURRENT) == address) {
            prefs.putString(KEY_CURRENT, remaining.firstOrNull()?.address)
        }
    }

    private fun saveSessions(list: List<TempMailSession>) {
        prefs.putString(KEY_SESSIONS, gson.toJson(list))
    }

    companion object {
        private const val KEY_SESSIONS = "sessions"
        private const val KEY_CURRENT = "current_address"
        private const val MAX_SAVED = 30
    }
}
