package com.mailphonemanager.app.ui.phone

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.PhoneUtils
import com.mailphonemanager.app.data.database.PhoneNumberEntity
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import com.mailphonemanager.app.ui.components.SectionTitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NumberEditUiState(
    val loading: Boolean = true,
    val id: Long = 0,
    val rawInput: String = "",
    val countryIso: String = "BR",
    val preview: String? = null,
    val previewError: Boolean = false,
    val category: String = "Pessoal",
    val description: String = "",
    val notes: String = "",
    val verified: Boolean = false,
    val source: String = PhoneNumberEntity.SOURCE_MANUAL,
    val lineStatus: String? = null,
    val existingCategories: List<String> = emptyList(),
    val saving: Boolean = false,
    val saved: Boolean = false,
    val deleted: Boolean = false,
    val error: String? = null
)

class NumberEditViewModel(private val container: AppContainer, private val id: Long) : ViewModel() {
    private val _state = MutableStateFlow(NumberEditUiState(id = if (id > 0) id else 0))
    val state: StateFlow<NumberEditUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val categories = container.phoneRepository.all().map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
            val existing = if (id > 0) container.phoneRepository.get(id) else null
            _state.update { s ->
                if (existing != null) s.copy(
                    loading = false,
                    id = existing.id,
                    rawInput = existing.e164,
                    countryIso = existing.countryIso.ifBlank { "BR" },
                    preview = existing.internationalFormat,
                    category = existing.category,
                    description = existing.description,
                    notes = existing.notes,
                    verified = existing.verified,
                    source = existing.source,
                    lineStatus = existing.lineStatus,
                    existingCategories = categories
                ) else s.copy(loading = false, existingCategories = categories)
            }
            if (existing != null && existing.countryIso.isBlank()) updatePreview()
        }
    }

    fun setRaw(value: String) {
        _state.update { it.copy(rawInput = value) }
        updatePreview()
    }

    fun setCountry(iso: String) {
        _state.update { it.copy(countryIso = iso) }
        updatePreview()
    }

    private fun updatePreview() {
        val s = _state.value
        val parsed = PhoneUtils.parse(s.rawInput, s.countryIso)
        _state.update {
            it.copy(
                preview = parsed?.internationalFormat,
                previewError = s.rawInput.isNotBlank() && parsed == null
            )
        }
    }

    fun setCategory(v: String) = _state.update { it.copy(category = v) }
    fun setDescription(v: String) = _state.update { it.copy(description = v) }
    fun setNotes(v: String) = _state.update { it.copy(notes = v) }
    fun setVerified(v: Boolean) = _state.update { it.copy(verified = v) }

    fun save() {
        val s = _state.value
        if (s.saving) return
        val parsed = PhoneUtils.parse(s.rawInput, s.countryIso)
        if (parsed == null) {
            _state.update { it.copy(error = "Número inválido para ${PhoneUtils.countryName(s.countryIso)}.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            val original = if (s.id > 0) container.phoneRepository.get(s.id) else null
            val now = System.currentTimeMillis()
            val entity = PhoneNumberEntity(
                id = s.id,
                e164 = parsed.e164,
                rawInput = s.rawInput.trim(),
                countryIso = parsed.countryIso,
                callingCode = parsed.callingCode,
                nationalNumber = parsed.nationalNumber,
                internationalFormat = parsed.internationalFormat,
                category = s.category.trim().ifBlank { "Pessoal" },
                description = s.description.trim(),
                notes = s.notes.trim(),
                verified = s.verified,
                source = original?.source ?: PhoneNumberEntity.SOURCE_MANUAL,
                providerSid = original?.providerSid,
                lineStatus = original?.lineStatus,
                createdAt = original?.createdAt ?: now,
                updatedAt = now
            )
            container.phoneRepository.save(entity)
                .onSuccess { _state.update { st -> st.copy(saving = false, saved = true) } }
                .onFailure { e -> _state.update { st -> st.copy(saving = false, error = e.message ?: "Falha ao salvar.") } }
        }
    }

    fun delete() {
        val s = _state.value
        if (s.id <= 0) return
        viewModelScope.launch {
            container.phoneRepository.delete(s.id)
            _state.update { it.copy(deleted = true) }
        }
    }
}

@Composable
fun NumberEditScreen(container: AppContainer, navController: NavHostController, id: Long) {
    val viewModel: NumberEditViewModel = viewModel(
        key = "number_$id",
        factory = viewModelFactory { initializer { NumberEditViewModel(container, id) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var countryMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val categories = remember(state.existingCategories) {
        (state.existingCategories + listOf("Pessoal", "Trabalho", "Serviço", "Virtual", "Emergência")).distinct()
    }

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
                title = stringResource(if (state.id > 0) R.string.number_edit_title else R.string.number_new_title),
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
                SectionTitle(stringResource(R.string.number_section_country))
                OutlinedButton(onClick = { countryMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("${PhoneUtils.countryName(state.countryIso)} (${state.countryIso})")
                }
                DropdownMenu(expanded = countryMenu, onDismissRequest = { countryMenu = false }) {
                    PhoneUtils.supportedRegions().forEach { (iso, name) ->
                        DropdownMenuItem(
                            text = { Text("$name ($iso)") },
                            onClick = { viewModel.setCountry(iso); countryMenu = false }
                        )
                    }
                }
                OutlinedTextField(
                    value = state.rawInput,
                    onValueChange = viewModel::setRaw,
                    label = { Text(stringResource(R.string.number_field_number)) },
                    placeholder = { Text(stringResource(R.string.number_field_hint)) },
                    singleLine = true,
                    isError = state.previewError,
                    supportingText = {
                        when {
                            state.preview != null -> Text(state.preview.orEmpty())
                            state.previewError -> Text(stringResource(R.string.number_invalid), color = MaterialTheme.colorScheme.error)
                            else -> Text(stringResource(R.string.number_hint_help))
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.lineStatus != null) {
                    Text(
                        stringResource(R.string.phone_line_status) + ": " + state.lineStatus.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                SectionTitle(stringResource(R.string.number_section_details))
                OutlinedTextField(
                    value = state.category,
                    onValueChange = viewModel::setCategory,
                    label = { Text(stringResource(R.string.number_field_category)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.take(5).forEach { category ->
                        TextButton(onClick = { viewModel.setCategory(category) }) { Text(category) }
                    }
                }
                OutlinedTextField(
                    value = state.description,
                    onValueChange = viewModel::setDescription,
                    label = { Text(stringResource(R.string.number_field_description)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.notes,
                    onValueChange = viewModel::setNotes,
                    label = { Text(stringResource(R.string.number_field_notes)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = state.verified, onCheckedChange = viewModel::setVerified)
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text(stringResource(R.string.number_verified_label), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.number_verified_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving && state.rawInput.isNotBlank(),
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
            title = stringResource(R.string.number_delete_title),
            text = stringResource(R.string.number_delete_text),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { viewModel.delete() },
            onDismiss = { confirmDelete = false }
        )
    }
}
