package com.mailphonemanager.app.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MailAccountDao {
    @Query("SELECT * FROM mail_accounts ORDER BY addedAt ASC")
    fun observeAll(): Flow<List<MailAccountEntity>>

    @Query("SELECT * FROM mail_accounts ORDER BY addedAt ASC")
    suspend fun getAll(): List<MailAccountEntity>

    @Query("SELECT * FROM mail_accounts WHERE email = :email")
    suspend fun get(email: String): MailAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: MailAccountEntity)

    @Query("DELETE FROM mail_accounts WHERE email = :email")
    suspend fun delete(email: String)

    @Query("UPDATE mail_accounts SET lastSyncAt = :ts, lastSyncError = :error WHERE email = :email")
    suspend fun updateSync(email: String, ts: Long, error: String?)
}

@Dao
interface MailMessageDao {
    @Query("SELECT * FROM mail_messages ORDER BY internalDate DESC")
    fun observeAll(): Flow<List<MailMessageEntity>>

    @Query("SELECT * FROM mail_messages WHERE id = :id")
    fun observeById(id: String): Flow<MailMessageEntity?>

    @Query("SELECT * FROM mail_messages WHERE id = :id")
    suspend fun get(id: String): MailMessageEntity?

    @Query("SELECT * FROM mail_messages WHERE accountEmail = :account ORDER BY internalDate DESC")
    suspend fun getForAccount(account: String): List<MailMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: MailMessageEntity)

    @Query("DELETE FROM mail_messages WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM mail_messages WHERE accountEmail = :account")
    suspend fun deleteForAccount(account: String)

    @Query("DELETE FROM mail_messages WHERE draftId = :draftId")
    suspend fun deleteByDraftId(draftId: String)

    @Query("DELETE FROM mail_messages")
    suspend fun clearAll()

    @Query("UPDATE mail_messages SET labels = :labels WHERE id = :id")
    suspend fun updateLabels(id: String, labels: List<String>)

    @Query("UPDATE mail_messages SET draftId = :draftId WHERE id = :messageId")
    suspend fun updateDraftId(messageId: String, draftId: String?)

    @Query("SELECT COUNT(*) FROM mail_messages")
    suspend fun count(): Int
}

@Dao
interface PhoneNumberDao {
    @Query("SELECT * FROM phone_numbers ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PhoneNumberEntity>>

    @Query("SELECT * FROM phone_numbers ORDER BY createdAt DESC")
    suspend fun getAll(): List<PhoneNumberEntity>

    @Query("SELECT * FROM phone_numbers WHERE id = :id")
    suspend fun get(id: Long): PhoneNumberEntity?

    @Query("SELECT * FROM phone_numbers WHERE e164 = :e164")
    suspend fun getByE164(e164: String): PhoneNumberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(number: PhoneNumberEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(number: PhoneNumberEntity): Long

    @Query("DELETE FROM phone_numbers WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM phone_numbers WHERE source = :source")
    suspend fun deleteBySource(source: String)

    @Query("SELECT COUNT(*) FROM phone_numbers")
    suspend fun count(): Int
}

@Dao
interface ProviderSmsDao {
    @Query("SELECT * FROM provider_sms ORDER BY date DESC")
    fun observeAll(): Flow<List<ProviderSmsEntity>>

    @Query("SELECT * FROM provider_sms ORDER BY date DESC")
    suspend fun getAll(): List<ProviderSmsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(messages: List<ProviderSmsEntity>)

    @Query("DELETE FROM provider_sms")
    suspend fun clear()
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_items ORDER BY favorite DESC, updatedAt DESC")
    fun observeAll(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items ORDER BY updatedAt DESC")
    suspend fun getAll(): List<VaultItemEntity>

    @Query("SELECT * FROM vault_items WHERE id = :id")
    suspend fun get(id: Long): VaultItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: VaultItemEntity): Long

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM vault_items")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM vault_items")
    suspend fun count(): Int
}
