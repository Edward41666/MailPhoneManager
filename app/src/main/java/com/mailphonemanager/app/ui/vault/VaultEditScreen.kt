package com.mailphonemanager.app.ui.vault

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.data.database.VaultItemEntity
import com.mailphonemanager.app.data.database.VaultType
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VaultEditUiState(
    val loading: Boolean = true,
    val id: Long = 0,
    val type: String = VaultType.NOTE,
    val title: String = "",
    val content: String = "",
    val category: String = "Geral",
    val favorite: Boolean = false,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val deleted: Boolean = false,
    val error: String? = null,
    val existingCategories: List<String> = emptyList()
)

class VaultEditViewModel(private val container: AppContainer, private val id: Long, initialType: String) : ViewModel() {
    private val _state = MutableStateFlow(VaultEditUiState(id = if (id > 0) id else 0, type = if (initialType in VaultType.all) initialType else VaultType.NOTE))
    val state: StateFlow<VaultEditUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val categories = container.vaultRepository.all().map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
            val existing = if (id > 0) container.vaultRepository.get(id) else null
            _state.update { s ->
                if (existing != null) s.copy(
                    loading = false, id = existing.id, type = existing.type, title = existing.title,
                    content = existing.content, category = existing.category, favorite = existing.favorite,
                    existingCategories = categories
                ) else s.copy(loading = false, existingCategories = categories)
            }
        }
    }

    fun setType(v: String) = _state.update { it.copy(type = v) }
    fun setTitle(v: String) = _state.update { it.copy(title = v) }
    fun setContent(v: String) = _state.update { it.copy(content = v) }
    fun setCategory(v: String) = _state.update { it.copy(category = v) }
    fun setFavorite(v: Boolean) = _state.update { it.copy(favorite = v) }

    fun save() {
        val s = _state.value
        if (s.saving) return
        if (s.title.isBlank() && s.content.isBlank()) {
            _state.update { it.copy(error = "Informe ao menos um título ou conteúdo.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            val original = if (s.id > 0) container.vaultRepository.get(s.id) else null
            val entity = VaultItemEntity(
                id = s.id,
                type = s.type,
                title = s.title.ifBlank { s.content.take(40) },
                content = s.content,
                category = s.category,
                favorite = s.favorite,
                createdAt = original?.createdAt ?: System.currentTimeMillis()
            )
            container.vaultRepository.save(entity)
            _state.update { it.copy(saving = false, saved = true) }
        }
    }

    fun delete() {
        val s = _state.value
        if (s.id <= 0) return
        viewModelScope.launch {
            container.vaultRepository.delete(s.id)
            _state.update { it.copy(deleted = true) }
        }
    }
}

@Composable
fun VaultEditScreen(container: AppContainer, navController: NavHostController, itemId: Long, initialType: String) {
    val viewModel: VaultEditViewModel = viewModel(
        key = "vault_${itemId}_$initialType",
        factory = viewModelFactory { initializer { VaultEditViewModel(container, itemId, initialType) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(state.saved, state.deleted) {
        if (state.saved || state.deleted) navController.popBackStack()
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(it)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = stringResource(if (state.id > 0) R.string.vault_edit_title else R.string.vault_new_title),
                onBack = { navController.popBackStack() },
                actions = {
                    if (state.id > 0) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.vault_field_type), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VaultType.all.forEach { type ->
                        FilterChip(
                            selected = state.type == type,
                            onClick = { viewModel.setType(type) },
                            label = { Text(stringResource(vaultTypeLabel(type))) },
                            leadingIcon = {
                                Icon(vaultTypeIcon(type), contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = state.title,
                    onValueChange = viewModel::setTitle,
                    label = { Text(stringResource(R.string.vault_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.content,
                    onValueChange = viewModel::setContent,
                    label = { Text(stringResource(R.string.vault_field_content)) },
                    minLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.category,
                    onValueChange = viewModel::setCategory,
                    label = { Text(stringResource(R.string.vault_field_category)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.existingCategories.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.existingCategories.take(4).forEach { category ->
                            Text(
                                category,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .clickable { viewModel.setCategory(category) }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = state.favorite, onCheckedChange = viewModel::setFavorite)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.vault_field_favorite), style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(if (state.saving) R.string.saving else R.string.save))
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.vault_delete_title),
            text = stringResource(R.string.vault_delete_text, state.title),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { viewModel.delete() },
            onDismiss = { confirmDelete = false }
        )
    }
}
