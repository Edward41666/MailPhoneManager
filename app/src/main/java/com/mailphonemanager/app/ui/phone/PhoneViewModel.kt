package com.mailphonemanager.app.ui.phone

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.data.database.PhoneNumberEntity
import com.mailphonemanager.app.data.database.ProviderSmsEntity
import com.mailphonemanager.app.data.database.VaultItemEntity
import com.mailphonemanager.app.data.database.VaultType
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.phone.DeviceSms
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PhoneUiState(
    val loading: Boolean = true,
    val numbers: List<PhoneNumberEntity> = emptyList(),
    val categories: List<String> = emptyList(),
    val query: String = "",
    val categoryFilter: String? = null,
    val tab: Int = 0,
    val smsSource: Int = 0,
    val deviceSms: List<DeviceSms> = emptyList(),
    val providerSms: List<ProviderSmsEntity> = emptyList(),
    val smsQuery: String = "",
    val smsPermission: Boolean = false,
    val twilioConfigured: Boolean = false,
    val smsLoading: Boolean = false
)

private data class NumbersState(
    val numbers: List<PhoneNumberEntity>,
    val categories: List<String>,
    val query: String,
    val categoryFilter: String?
)

private data class SmsState(
    val deviceSms: List<DeviceSms>,
    val providerSms: List<ProviderSmsEntity>,
    val smsQuery: String,
    val permission: Boolean,
    val twilioConfigured: Boolean,
    val smsLoading: Boolean
)

class PhoneViewModel(private val container: AppContainer) : ViewModel() {
    private val query = MutableStateFlow("")
    private val categoryFilter = MutableStateFlow<String?>(null)
    private val tab = MutableStateFlow(0)
    private val smsSource = MutableStateFlow(0)
    private val deviceSms = MutableStateFlow<List<DeviceSms>>(emptyList())
    private val smsQuery = MutableStateFlow("")
    private val smsPermission = MutableStateFlow(container.deviceSmsReader.hasPermission())
    private val twilioConfigured = MutableStateFlow(container.twilioRepository.isConfigured())
    private val smsLoading = MutableStateFlow(false)

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    private val numbersState = combine(
        container.phoneRepository.numbers,
        query,
        categoryFilter
    ) { numbers, q, cat ->
        val categories = numbers.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
        NumbersState(numbers, categories, q, cat)
    }

    private val smsPrefs = combine(smsPermission, smsLoading) { permission, loading -> permission to loading }

    private val smsState = combine(
        deviceSms,
        container.database.providerSmsDao().observeAll(),
        smsQuery,
        smsPrefs,
        twilioConfigured
    ) { device, provider, q, prefs, twilio ->
        SmsState(device, provider, q, prefs.first, twilio, prefs.second)
    }

    val uiState: StateFlow<PhoneUiState> = combine(numbersState, smsState, tab, smsSource) { nums, sms, currentTab, source ->
        PhoneUiState(
            loading = false,
            numbers = nums.numbers,
            categories = nums.categories,
            query = nums.query,
            categoryFilter = nums.categoryFilter,
            tab = currentTab,
            smsSource = source,
            deviceSms = sms.deviceSms,
            providerSms = sms.providerSms,
            smsQuery = sms.smsQuery,
            smsPermission = sms.permission,
            twilioConfigured = sms.twilioConfigured,
            smsLoading = sms.smsLoading
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhoneUiState())

    fun setQuery(value: String) { query.value = value }
    fun setCategoryFilter(value: String?) { categoryFilter.value = value }
    fun setTab(value: Int) { tab.value = value }
    fun setSmsSource(value: Int) { smsSource.value = value }
    fun setSmsQuery(value: String) { smsQuery.value = value }

    fun refresh() {
        viewModelScope.launch {
            val permission = container.deviceSmsReader.hasPermission()
            smsPermission.value = permission
            if (permission) loadDeviceSmsInternal()
            val configured = container.twilioRepository.isConfigured()
            twilioConfigured.value = configured
            if (configured) {
                container.twilioRepository.syncMessages(notify = false)
                    .onSuccess { count -> if (count > 0) _events.tryEmit(AppEvent.Message("$count nova(s) mensagem(ns) do provedor.")) }
                    .onFailure { _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao sincronizar Twilio.")) }
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        smsPermission.value = granted
        if (granted) viewModelScope.launch { loadDeviceSmsInternal() }
    }

    fun loadDeviceSms() {
        viewModelScope.launch {
            smsPermission.value = container.deviceSmsReader.hasPermission()
            if (smsPermission.value) loadDeviceSmsInternal()
        }
    }

    private suspend fun loadDeviceSmsInternal() {
        smsLoading.value = true
        deviceSms.value = container.deviceSmsReader.read()
        smsLoading.value = false
    }

    fun syncProviderMessages() {
        viewModelScope.launch {
            smsLoading.value = true
            container.twilioRepository.syncMessages(notify = false)
                .onSuccess { count -> _events.tryEmit(AppEvent.Message(if (count > 0) "$count nova(s) mensagem(ns) do provedor." else "Mensagens do provedor atualizadas.")) }
                .onFailure { _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao sincronizar Twilio.")) }
            smsLoading.value = false
        }
    }

    fun deleteNumber(id: Long) {
        viewModelScope.launch {
            container.phoneRepository.delete(id)
            _events.tryEmit(AppEvent.Message("Número excluído."))
        }
    }

    fun saveNumberToVault(number: PhoneNumberEntity) {
        viewModelScope.launch {
            val content = buildString {
                appendLine("Número: ${number.internationalFormat.ifBlank { number.e164 }}")
                appendLine("E.164: ${number.e164}")
                appendLine("País: ${number.countryIso} (${number.callingCode})")
                appendLine("Categoria: ${number.category}")
                if (number.description.isNotBlank()) appendLine("Descrição: ${number.description}")
                if (number.notes.isNotBlank()) appendLine("Observações: ${number.notes}")
                if (number.verified) appendLine("Verificado: sim")
            }
            container.vaultRepository.save(
                VaultItemEntity(
                    type = VaultType.PHONE,
                    title = number.description.ifBlank { number.internationalFormat.ifBlank { number.e164 } },
                    content = content.trim(),
                    category = number.category
                )
            )
            _events.tryEmit(AppEvent.Message("Número salvo no cofre."))
        }
    }
}
