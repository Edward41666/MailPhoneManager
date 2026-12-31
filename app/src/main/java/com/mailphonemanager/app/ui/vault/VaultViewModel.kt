package com.mailphonemanager.app.ui.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.data.database.VaultItemEntity
import com.mailphonemanager.app.data.database.VaultType
import com.mailphonemanager.app.di.AppContainer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VaultUiState(
    val loading: Boolean = true,
    val items: List<VaultItemEntity> = emptyList(),
    val totalCount: Int = 0,
    val query: String = "",
    val typeFilter: String? = null,
    val categoryFilter: String? = null,
    val favoritesOnly: Boolean = false,
    val categories: List<String> = emptyList()
)

private data class VaultFilters(val query: String, val type: String?, val category: String?, val favoritesOnly: Boolean)

class VaultViewModel(private val container: AppContainer) : ViewModel() {
    private val query = MutableStateFlow("")
    private val typeFilter = MutableStateFlow<String?>(null)
    private val categoryFilter = MutableStateFlow<String?>(null)
    private val favoritesOnly = MutableStateFlow(false)

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    private val filters = combine(query, typeFilter, categoryFilter, favoritesOnly) { q, t, c, fav ->
        VaultFilters(q, t, c, fav)
    }

    val uiState: StateFlow<VaultUiState> = combine(container.vaultRepository.items, filters) { items, f ->
        val categories = items.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
        val q = f.query.trim()
        val filtered = items.asSequence()
            .filter { f.type == null || it.type == f.type }
            .filter { f.category == null || it.category == f.category }
            .filter { !f.favoritesOnly || it.favorite }
            .filter {
                q.isEmpty() || it.title.contains(q, true) || it.content.contains(q, true) ||
                    it.category.contains(q, true)
            }
            .toList()
        VaultUiState(
            loading = false,
            items = filtered,
            totalCount = items.size,
            query = f.query,
            typeFilter = f.type,
            categoryFilter = f.category,
            favoritesOnly = f.favoritesOnly,
            categories = categories
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultUiState())

    fun setQuery(v: String) { query.value = v }
    fun setTypeFilter(v: String?) { typeFilter.value = v }
    fun setCategoryFilter(v: String?) { categoryFilter.value = v }
    fun toggleFavoritesOnly() { favoritesOnly.value = !favoritesOnly.value }

    fun toggleFavorite(item: VaultItemEntity) {
        viewModelScope.launch {
            container.vaultRepository.save(item.copy(favorite = !item.favorite))
        }
    }

    fun delete(item: VaultItemEntity) {
        viewModelScope.launch {
            container.vaultRepository.delete(item.id)
            _events.tryEmit(AppEvent.Message("Item excluído do cofre."))
        }
    }

    fun copy(item: VaultItemEntity) {
        _events.tryEmit(AppEvent.Message("Conteúdo copiado."))
    }
}
