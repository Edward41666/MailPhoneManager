package com.mailphonemanager.app.data.repository

import com.mailphonemanager.app.data.database.PhoneNumberDao
import com.mailphonemanager.app.data.database.PhoneNumberEntity
import kotlinx.coroutines.flow.Flow

class PhoneRepository(private val dao: PhoneNumberDao) {
    val numbers: Flow<List<PhoneNumberEntity>> = dao.observeAll()

    suspend fun get(id: Long): PhoneNumberEntity? = dao.get(id)
    suspend fun all(): List<PhoneNumberEntity> = dao.getAll()

    suspend fun save(number: PhoneNumberEntity): Result<Long> {
        val existing = dao.getByE164(number.e164)
        if (existing != null && existing.id != number.id) {
            return Result.failure(IllegalStateException("Este número já está cadastrado (${existing.category})."))
        }
        val now = System.currentTimeMillis()
        val normalized = number.copy(
            category = number.category.ifBlank { "Pessoal" },
            updatedAt = now,
            createdAt = if (number.id == 0L) now else number.createdAt
        )
        return runCatching { dao.upsert(normalized) }
    }

    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun count(): Int = dao.count()
}
