package com.mailphonemanager.app.storage

import com.mailphonemanager.app.BuildConfig
import com.google.gson.Gson
import com.mailphonemanager.app.core.BackupCipher
import com.mailphonemanager.app.data.database.AppDatabase
import com.mailphonemanager.app.data.database.MailAccountEntity
import com.mailphonemanager.app.data.database.PhoneNumberEntity
import com.mailphonemanager.app.data.database.VaultItemEntity
import java.security.GeneralSecurityException

data class BackupAccount(
    val email: String,
    val displayName: String,
    val addedAt: Long
)

data class BackupPhoneNumber(
    val e164: String,
    val rawInput: String = "",
    val countryIso: String = "",
    val callingCode: String = "",
    val nationalNumber: String = "",
    val internationalFormat: String = "",
    val category: String = "Pessoal",
    val description: String = "",
    val notes: String = "",
    val verified: Boolean = false,
    val source: String = PhoneNumberEntity.SOURCE_MANUAL,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class BackupVaultItem(
    val type: String,
    val title: String,
    val content: String,
    val category: String = "Geral",
    val favorite: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class BackupPayload(
    val schemaVersion: Int = SCHEMA_VERSION,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val createdAt: Long = System.currentTimeMillis(),
    val accounts: List<BackupAccount> = emptyList(),
    val phoneNumbers: List<BackupPhoneNumber> = emptyList(),
    val vaultItems: List<BackupVaultItem> = emptyList()
) {
    companion object { const val SCHEMA_VERSION = 1 }
}

data class ImportReport(
    val accountsAdded: Int = 0,
    val numbersAdded: Int = 0,
    val numbersUpdated: Int = 0,
    val vaultAdded: Int = 0,
    val vaultSkipped: Int = 0
)

/**
 * Backup local criptografado. O arquivo exportado contém somente dados do usuário
 * (contas sem tokens, números, cofre). Tokens nunca são exportados.
 */
class BackupManager(private val db: AppDatabase, private val gson: Gson) {
    suspend fun buildPayload(): BackupPayload {
        val accounts = db.mailAccountDao().getAll().map { BackupAccount(it.email, it.displayName, it.addedAt) }
        val numbers = db.phoneNumberDao().getAll().map {
            BackupPhoneNumber(
                e164 = it.e164, rawInput = it.rawInput, countryIso = it.countryIso, callingCode = it.callingCode,
                nationalNumber = it.nationalNumber, internationalFormat = it.internationalFormat,
                category = it.category, description = it.description, notes = it.notes,
                verified = it.verified, source = it.source, createdAt = it.createdAt, updatedAt = it.updatedAt
            )
        }
        val vault = db.vaultDao().getAll().map {
            BackupVaultItem(it.type, it.title, it.content, it.category, it.favorite, it.createdAt, it.updatedAt)
        }
        return BackupPayload(accounts = accounts, phoneNumbers = numbers, vaultItems = vault)
    }

    fun encode(payload: BackupPayload): ByteArray = gson.toJson(payload).toByteArray(Charsets.UTF_8)

    fun encrypt(payload: BackupPayload, passphrase: CharArray): ByteArray =
        BackupCipher.encrypt(encode(payload), passphrase)

    fun decrypt(data: ByteArray, passphrase: CharArray): BackupPayload {
        val plain = try {
            BackupCipher.decrypt(data, passphrase)
        } catch (e: GeneralSecurityException) {
            throw IllegalArgumentException("Senha incorreta ou arquivo de backup corrompido.")
        }
        val text = String(plain, Charsets.UTF_8)
        val payload = runCatching { gson.fromJson(text, BackupPayload::class.java) }.getOrNull()
            ?: throw IllegalArgumentException("Conteúdo do backup inválido.")
        require(payload.schemaVersion in 1..BackupPayload.SCHEMA_VERSION) {
            "Backup criado por uma versão mais nova do app (schema ${payload.schemaVersion})."
        }
        return payload
    }

    suspend fun import(payload: BackupPayload): ImportReport {
        var accountsAdded = 0
        var numbersAdded = 0
        var numbersUpdated = 0
        var vaultAdded = 0
        var vaultSkipped = 0

        for (acc in payload.accounts) {
            if (acc.email.isBlank()) continue
            if (db.mailAccountDao().get(acc.email) == null) {
                db.mailAccountDao().upsert(
                    MailAccountEntity(
                        email = acc.email,
                        displayName = acc.displayName.ifBlank { acc.email },
                        addedAt = if (acc.addedAt > 0) acc.addedAt else System.currentTimeMillis(),
                        scopes = ""
                    )
                )
                accountsAdded++
            }
        }

        for (num in payload.phoneNumbers) {
            if (num.e164.isBlank()) continue
            val existing = db.phoneNumberDao().getByE164(num.e164)
            if (existing == null) {
                db.phoneNumberDao().insertIgnore(
                    PhoneNumberEntity(
                        e164 = num.e164, rawInput = num.rawInput, countryIso = num.countryIso,
                        callingCode = num.callingCode, nationalNumber = num.nationalNumber,
                        internationalFormat = num.internationalFormat, category = num.category,
                        description = num.description, notes = num.notes, verified = num.verified,
                        source = if (num.source == PhoneNumberEntity.SOURCE_TWILIO) PhoneNumberEntity.SOURCE_MANUAL else num.source,
                        createdAt = if (num.createdAt > 0) num.createdAt else System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                numbersAdded++
            } else {
                db.phoneNumberDao().upsert(
                    existing.copy(
                        category = num.category,
                        description = num.description,
                        notes = num.notes,
                        verified = existing.verified || num.verified,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                numbersUpdated++
            }
        }

        val existingVault = db.vaultDao().getAll()
        for (item in payload.vaultItems) {
            val duplicate = existingVault.any {
                it.type == item.type && it.title == item.title && it.content == item.content && it.category == item.category
            }
            if (duplicate) {
                vaultSkipped++
                continue
            }
            db.vaultDao().upsert(
                VaultItemEntity(
                    type = item.type, title = item.title, content = item.content, category = item.category,
                    favorite = item.favorite,
                    createdAt = if (item.createdAt > 0) item.createdAt else System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
            vaultAdded++
        }

        return ImportReport(accountsAdded, numbersAdded, numbersUpdated, vaultAdded, vaultSkipped)
    }
}
