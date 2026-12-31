package com.mailphonemanager.app.data.temp

import android.content.Context
import com.google.gson.Gson
import com.mailphonemanager.app.network.TempMailApi
import com.mailphonemanager.app.network.TempMailMessage
import com.mailphonemanager.app.network.TempMailNewRequest
import com.mailphonemanager.app.security.EncryptedPrefs
import com.mailphonemanager.app.security.KeystoreCrypto

data class TempMailSession(
    val address: String = "",
    val token: String = ""
)

/**
 * Caixa de e-mail temporária via backend público do temp-mail.io (sem chave, sem conta).
 * Endereço e token ficam cifrados pelo Android Keystore no aparelho; a caixa vive no provedor
 * e expira por inatividade quando não é usada.
 */
class TempMailRepository(
    context: Context,
    crypto: KeystoreCrypto,
    private val gson: Gson,
    private val api: TempMailApi
) {
    private val prefs = EncryptedPrefs(context, "mpm_temp_mail", crypto)

    fun current(): TempMailSession? =
        prefs.getString(KEY_SESSION)?.let { raw ->
            runCatching { gson.fromJson(raw, TempMailSession::class.java) }.getOrNull()
        }?.takeIf { it.address.isNotBlank() }

    private fun save(session: TempMailSession) = prefs.putString(KEY_SESSION, gson.toJson(session))

    /** Só esquece o endereço neste aparelho; a caixa no provedor expira sozinha. */
    fun clearLocal() = prefs.remove(KEY_SESSION)

    suspend fun generateAddress(): Result<TempMailSession> = runCatching {
        val account = api.createEmail(TempMailNewRequest())
        if (account.email.isBlank()) error("O provedor não devolveu um endereço.")
        val session = TempMailSession(address = account.email, token = account.token)
        save(session)
        session
    }

    suspend fun messages(): Result<List<TempMailMessage>> = runCatching {
        val session = current() ?: error("Nenhum endereço temporário ativo.")
        api.messages(session.address)
    }

    companion object {
        private const val KEY_SESSION = "session"
    }
}
