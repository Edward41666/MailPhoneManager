package com.mailphonemanager.app.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "mail_accounts")
data class MailAccountEntity(
    @PrimaryKey val email: String,
    val displayName: String,
    val pictureUrl: String? = null,
    val scopes: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val lastSyncAt: Long? = null,
    val lastSyncError: String? = null
)

@Entity(
    tableName = "mail_messages",
    indices = [Index("accountEmail"), Index("internalDate")]
)
data class MailMessageEntity(
    @PrimaryKey val id: String,
    val accountEmail: String,
    val threadId: String? = null,
    val draftId: String? = null,
    val labels: List<String> = emptyList(),
    val from: String = "",
    val to: String = "",
    val cc: String? = null,
    val subject: String = "",
    val snippet: String = "",
    val internalDate: Long = 0L,
    val sizeEstimate: Long = 0L,
    val hasAttachments: Boolean = false,
    val attachmentsJson: String? = null,
    val bodyText: String? = null,
    val bodyHtml: String? = null,
    val bodyFetched: Boolean = false,
    val messageIdHeader: String? = null,
    val referencesHeader: String? = null,
    val syncedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "phone_numbers",
    indices = [Index(value = ["e164"], unique = true)]
)
data class PhoneNumberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
    val source: String = SOURCE_MANUAL,
    val providerSid: String? = null,
    val lineStatus: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_TWILIO = "twilio"
    }
}

@Entity(tableName = "provider_sms", indices = [Index("phoneNumber")])
data class ProviderSmsEntity(
    @PrimaryKey val id: String,
    val phoneNumber: String,
    val remoteNumber: String,
    val body: String,
    val direction: String,
    val date: Long,
    val provider: String = "twilio"
)

@Entity(tableName = "vault_items", indices = [Index("type"), Index("category")])
data class VaultItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String = VaultType.NOTE,
    val title: String,
    val content: String,
    val category: String = "Geral",
    val favorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

object VaultType {
    const val EMAIL = "EMAIL"
    const val PHONE = "PHONE"
    const val CONTACT = "CONTACT"
    const val NOTE = "NOTE"
    val all = listOf(EMAIL, PHONE, CONTACT, NOTE)
}
