package com.mailphonemanager.app.data.repository

import com.mailphonemanager.app.data.database.VaultDao
import com.mailphonemanager.app.data.database.VaultItemEntity
import com.mailphonemanager.app.data.database.VaultType
import kotlinx.coroutines.flow.Flow

class VaultRepository(private val dao: VaultDao) {
    val items: Flow<List<VaultItemEntity>> = dao.observeAll()

    suspend fun get(id: Long): VaultItemEntity? = dao.get(id)
    suspend fun all(): List<VaultItemEntity> = dao.getAll()

    suspend fun save(item: VaultItemEntity): Long {
        val now = System.currentTimeMillis()
        val normalized = item.copy(
            title = item.title.trim().ifBlank { "(sem título)" },
            content = item.content.trim(),
            category = item.category.trim().ifBlank { "Geral" },
            type = if (item.type in VaultType.all) item.type else VaultType.NOTE,
            updatedAt = now,
            createdAt = if (item.id == 0L) now else item.createdAt
        )
        return dao.upsert(normalized)
    }

    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun count(): Int = dao.count()
}
