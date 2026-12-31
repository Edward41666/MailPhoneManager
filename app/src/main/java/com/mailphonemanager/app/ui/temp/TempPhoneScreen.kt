package com.mailphonemanager.app.ui.temp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.data.temp.TempPhoneRepository
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.network.TempPhoneCountry
import com.mailphonemanager.app.network.TempPhoneNumber
import com.mailphonemanager.app.network.TempPhoneSmsResponse
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.EmptyState
import com.mailphonemanager.app.ui.components.InfoBanner
import com.mailphonemanager.app.ui.components.LoadingScreen
import com.mailphonemanager.app.ui.components.SectionTitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TempPhoneUiState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val countries: List<TempPhoneCountry> = emptyList(),
    val countryFilter: String? = null,
    val numbers: List<TempPhoneNumber> = emptyList(),
    val selected: String? = null,
    val sms: TempPhoneSmsResponse? = null,
    val error: String? = null,
    val copied: Boolean = false
)

class TempPhoneViewModel(private val repository: TempPhoneRepository) : ViewModel() {
    private val _state = MutableStateFlow(TempPhoneUiState())
    val state: StateFlow<TempPhoneUiState> = _state.asStateFlow()

    init {
        loadCountries()
        loadNumbers(null)
    }

    fun loadCountries() = viewModelScope.launch {
        repository.countries().onSuccess { list ->
            _state.update { it.copy(countries = list) }
        }
    }

    fun selectCountry(slug: String?) = viewModelScope.launch {
        _state.update { it.copy(countryFilter = slug, busy = true, error = null, selected = null, sms = null) }
        repository.numbers(slug)
            .onSuccess { list -> _state.update { it.copy(numbers = list, busy = false, loading = false) } }
            .onFailure { error -> fail(error) }
    }

    private fun loadNumbers(slug: String?) = viewModelScope.launch {
        repository.numbers(slug)
            .onSuccess { list -> _state.update { it.copy(numbers = list, busy = false, loading = false) } }
            .onFailure { error -> fail(error) }
    }

    fun refresh() = viewModelScope.launch {
        val current = _state.value
        _state.update { it.copy(busy = true, error = null, copied = false) }
        repository.numbers(current.countryFilter)
            .onSuccess { list ->
                _state.update { it.copy(numbers = list, busy = false, loading = false) }
                val selected = current.selected
                if (selected != null) loadSms(selected)
            }
            .onFailure { error -> fail(error) }
    }

    fun selectNumber(number: String) {
        _state.update { it.copy(selected = number, sms = null) }
        loadSms(number)
    }

    fun refreshSms() {
        _state.value.selected?.let { loadSms(it) }
    }

    private fun loadSms(number: String) = viewModelScope.launch {
        _state.update { it.copy(busy = true, error = null) }
        repository.sms(number)
            .onSuccess { response -> _state.update { it.copy(sms = response, busy = false) } }
            .onFailure { error -> fail(error) }
    }

    fun onNumberCopied() = _state.update { it.copy(copied = true) }
    fun consumeCopied() = _state.update { it.copy(copied = false) }
    fun dismissError() = _state.update { it.copy(error = null) }

    private fun fail(error: Throwable) {
        _state.update { it.copy(busy = false, loading = false, error = error.message ?: "error") }
    }
}

@Composable
fun TempPhoneScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: TempPhoneViewModel = viewModel(factory = viewModelFactory {
        initializer { TempPhoneViewModel(container.tempPhoneRepository) }
    })
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val copiedText = stringResource(R.string.temp_phone_number_copied)

    LaunchedEffect(state.copied) {
        if (state.copied) {
            snackbar.showSnackbar(copiedText)
            viewModel.consumeCopied()
        }
    }
    val genericError = stringResource(R.string.temp_phone_error_generic)

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.temp_phone_title),
                onBack = { navController.popBackStack() },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.busy) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.temp_phone_refresh))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (state.loading) {
            LoadingScreen(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                InfoBanner(
                    text = stringResource(R.string.temp_phone_shared_note),
                    icon = Icons.Filled.Phone
                )
            }
            if (state.error != null) {
                item { InfoBanner(text = genericError + "\n" + state.error, icon = Icons.Filled.Phone) }
            }
            if (state.countries.isNotEmpty()) {
                item {
                    Column {
                        Text(
                            text = stringResource(R.string.temp_phone_country),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = state.countryFilter == null,
                                    onClick = { viewModel.selectCountry(null) },
                                    label = { Text(stringResource(R.string.temp_phone_all_countries)) }
                                )
                            }
                            items(state.countries, key = { it.countrySlug }) { country ->
                                FilterChip(
                                    selected = state.countryFilter == country.countrySlug,
                                    onClick = { viewModel.selectCountry(country.countrySlug) },
                                    label = { Text(country.country) }
                                )
                            }
                        }
                    }
                }
            }
            item { SectionTitle(stringResource(R.string.temp_phone_title)) }
            if (state.numbers.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Phone,
                        title = stringResource(R.string.temp_phone_numbers_empty)
                    )
                }
            } else {
                items(state.numbers, key = { it.number }) { number ->
                    val selected = state.selected == number.number
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.selectNumber(number.number) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = number.number,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = number.country + " • " + stringResource(
                                            if (number.online) R.string.temp_phone_online else R.string.temp_phone_offline
                                        ) + " • " + stringResource(R.string.temp_phone_sms_count, number.smsTotal),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = {
                                    clipboard.setText(AnnotatedString(number.number))
                                    viewModel.onNumberCopied()
                                }) {
                                    Icon(
                                        Icons.Filled.Share,
                                        contentDescription = stringResource(R.string.temp_phone_copy_number)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val selected = state.selected
            if (selected != null) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(stringResource(R.string.temp_phone_sms_title), modifier = Modifier.weight(1f))
                        if (state.busy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            IconButton(onClick = viewModel::refreshSms) {
                                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.temp_phone_refresh_sms))
                            }
                        }
                    }
                }
                val messages = state.sms?.messages.orEmpty()
                if (messages.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Filled.Phone,
                            title = stringResource(R.string.temp_phone_sms_empty)
                        )
                    }
                } else {
                    items(messages, key = { it.received + it.from.orEmpty() + it.text.hashCode() }) { sms ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = stringResource(R.string.temp_phone_from) + ": " +
                                            (sms.from ?: sms.service ?: "?"),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!sms.ago.isNullOrBlank()) {
                                        Text(
                                            text = sms.ago,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (!sms.code.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.temp_phone_code) + ": " + sms.code,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(text = sms.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            } else if (state.numbers.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.temp_phone_select),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
