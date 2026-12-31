package com.mailphonemanager.app.data.repository

import android.content.Context
import com.mailphonemanager.app.core.PhoneUtils
import com.mailphonemanager.app.core.safeIo
import com.mailphonemanager.app.data.database.PhoneNumberDao
import com.mailphonemanager.app.data.database.PhoneNumberEntity
import com.mailphonemanager.app.data.database.ProviderSmsDao
import com.mailphonemanager.app.data.database.ProviderSmsEntity
import com.mailphonemanager.app.data.prefs.SettingsStore
import com.mailphonemanager.app.network.TwilioApi
import com.mailphonemanager.app.network.TwilioPhoneNumber
import com.mailphonemanager.app.notifications.NotificationHelper
import com.mailphonemanager.app.security.EncryptedPrefs
import com.mailphonemanager.app.security.KeystoreCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Locale
import java.util.TimeZone

/**
 * Integração opcional com a API oficial da Twilio (somente leitura): números virtuais
 * contratados pelo usuário, situação da linha e mensagens SMS recebidas.
 * As credenciais são informadas pelo próprio usuário e guardadas cifradas no Android Keystore.
 */
class TwilioRepository(
    context: Context,
    crypto: KeystoreCrypto,
    private val api: TwilioApi,
    private val phoneDao: PhoneNumberDao,
    private val smsDao: ProviderSmsDao,
    private val notifier: NotificationHelper,
    private val settingsStore: SettingsStore
) {
    private val prefs = EncryptedPrefs(context, "mpm_integrations", crypto)

    fun isConfigured(): Boolean = credentials() != null

    private fun credentials(): Pair<String, String>? {
        val sid = prefs.getString(KEY_SID)?.takeIf { it.isNotBlank() } ?: return null
        val token = prefs.getString(KEY_TOKEN)?.takeIf { it.isNotBlank() } ?: return null
        return sid to token
    }

    private fun basicAuth(sid: String, token: String): String =
        "Basic " + Base64.getEncoder().encodeToString("$sid:$token".toByteArray(Charsets.UTF_8))

    /** Valida as credenciais na Twilio, guarda cifradas e sincroniza os números virtuais. */
    suspend fun connect(sidInput: String, tokenInput: String): Result<Int> = safeIo {
        val sid = sidInput.trim()
        val token = tokenInput.trim()
        if (!sid.startsWith("AC") || sid.length < 30) throw IllegalArgumentException("Account SID inválido (deve começar com AC e ter 34 caracteres).")
        if (token.isBlank()) throw IllegalArgumentException("Informe o Auth Token da conta Twilio.")
        val response = api.incomingNumbers(sid, basicAuth(sid, token))
        prefs.putString(KEY_SID, sid)
        prefs.putString(KEY_TOKEN, token)
        val count = syncNumberList(sid, token, response.incoming_phone_numbers.orEmpty())
        count
    }

    suspend fun disconnect() {
        prefs.remove(KEY_SID)
        prefs.remove(KEY_TOKEN)
        runCatching {
            phoneDao.deleteBySource(PhoneNumberEntity.SOURCE_TWILIO)
            smsDao.clear()
        }
    }

    private suspend fun syncNumberList(sid: String, token: String, list: List<TwilioPhoneNumber>): Int {
        var count = 0
        for (item in list) {
            val raw = item.phoneNumber ?: continue
            val e164 = raw.trim()
            if (!PhoneUtils.isValidE164(e164)) continue
            val parsed = PhoneUtils.parse(e164, "US")
            val status = item.status?.takeIf { it.isNotBlank() } ?: "unknown"
            val existing = phoneDao.getByE164(e164)
            if (existing != null) {
                val merged = existing.copy(
                    providerSid = item.sid ?: existing.providerSid,
                    lineStatus = status,
                    updatedAt = System.currentTimeMillis()
                )
                phoneDao.upsert(merged)
            } else {
                val now = System.currentTimeMillis()
                phoneDao.upsert(
                    PhoneNumberEntity(
                        e164 = e164,
                        rawInput = raw,
                        countryIso = parsed?.countryIso.orEmpty(),
                        callingCode = parsed?.callingCode.orEmpty(),
                        nationalNumber = parsed?.nationalNumber.orEmpty(),
                        internationalFormat = parsed?.internationalFormat ?: PhoneUtils.formatInternational(e164),
                        category = "Virtual",
                        description = item.friendlyName?.takeIf { it.isNotBlank() } ?: "Número virtual Twilio",
                        notes = "Número contratado na sua conta Twilio. Situação atual: $status.",
                        verified = true,
                        source = PhoneNumberEntity.SOURCE_TWILIO,
                        providerSid = item.sid,
                        lineStatus = status
                    )
                )
            }
            count++
        }
        return count
    }

    suspend fun syncNumbers(): Result<Int> = safeIo {
        val (sid, token) = credentials() ?: throw IllegalStateException("Twilio não configurado.")
        val response = api.incomingNumbers(sid, basicAuth(sid, token))
        syncNumberList(sid, token, response.incoming_phone_numbers.orEmpty())
    }

    suspend fun syncMessages(notify: Boolean): Result<Int> = safeIo {
        val (sid, token) = credentials() ?: throw IllegalStateException("Twilio não configurado.")
        val virtualNumbers = phoneDao.getAll().filter { it.source == PhoneNumberEntity.SOURCE_TWILIO }.map { it.e164 }
        if (virtualNumbers.isEmpty()) return@safeIo 0
        val existingIds = smsDao.getAll().map { it.id }.toSet()
        val fetched = LinkedHashMap<String, ProviderSmsEntity>()
        for (number in virtualNumbers) {
            val response = api.messages(sid, basicAuth(sid, token), to = number, pageSize = 100)
            for (msg in response.messages.orEmpty()) {
                val id = msg.sid?.takeIf { it.isNotBlank() } ?: continue
                val from = msg.from?.takeIf { it.isNotBlank() } ?: continue
                if (msg.direction != "inbound") continue
                val body = msg.body.orEmpty()
                fetched[id] = ProviderSmsEntity(
                    id = id,
                    phoneNumber = number,
                    remoteNumber = from,
                    body = body,
                    direction = msg.direction,
                    date = parseTwilioDate(msg.dateSent),
                    provider = "twilio"
                )
            }
        }
        if (fetched.isEmpty()) return@safeIo 0
        smsDao.upsertAll(fetched.values.toList())
        val newOnes = fetched.values.filter { it.id !in existingIds }
        if (notify && newOnes.isNotEmpty() && settingsStore.settings.value.notificationsEnabled) {
            val latest = newOnes.maxByOrNull { it.date } ?: newOnes.first()
            notifier.notifyProviderSms(latest.phoneNumber, latest.remoteNumber, latest.body, newOnes.size)
        }
        newOnes.size
    }

    private fun parseTwilioDate(value: String?): Long {
        if (value.isNullOrBlank()) return System.currentTimeMillis()
        return runCatching {
            val format = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)
            format.timeZone = TimeZone.getTimeZone("UTC")
            format.parse(value)?.time ?: System.currentTimeMillis()
        }.getOrDefault(System.currentTimeMillis())
    }

    companion object {
        private const val KEY_SID = "twilio_account_sid"
        private const val KEY_TOKEN = "twilio_auth_token"
    }
}
