package com.mailphonemanager.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.di.AppContainer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IntegrationsUiState(
    val configured: Boolean = false,
    val twilioNumbers: Int = 0,
    val twilioMessages: Int = 0,
    val busy: Boolean = false,
    val busyLabel: String? = null
)

class IntegrationsViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(IntegrationsUiState(configured = container.twilioRepository.isConfigured()))
    val state: StateFlow<IntegrationsUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    init {
        refreshCounts()
    }

    private fun refreshCounts() {
        viewModelScope.launch {
            val numbers = container.database.phoneNumberDao().getAll().count { it.source == com.mailphonemanager.app.data.database.PhoneNumberEntity.SOURCE_TWILIO }
            val messages = container.database.providerSmsDao().getAll().size
            _state.update { it.copy(twilioNumbers = numbers, twilioMessages = messages) }
        }
    }

    fun connect(sid: String, token: String) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = "Validando credenciais na Twilio...") }
            container.twilioRepository.connect(sid, token)
                .onSuccess { count ->
                    _state.update { it.copy(configured = true) }
                    _events.tryEmit(AppEvent.Message("Twilio conectado. $count número(s) virtual(is) encontrado(s)."))
                }
                .onFailure { _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao conectar a Twilio.")) }
            _state.update { it.copy(busy = false, busyLabel = null) }
            refreshCounts()
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = "Desconectando Twilio...") }
            container.twilioRepository.disconnect()
            _state.update { it.copy(configured = false, busy = false, busyLabel = null, twilioNumbers = 0, twilioMessages = 0) }
            _events.tryEmit(AppEvent.Message("Twilio desconectado e credenciais removidas."))
        }
    }

    fun syncNumbers() {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = "Sincronizando números...") }
            container.twilioRepository.syncNumbers()
                .onSuccess { count -> _events.tryEmit(AppEvent.Message("$count número(s) virtual(is) sincronizado(s).")) }
                .onFailure { _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao sincronizar números.")) }
            _state.update { it.copy(busy = false, busyLabel = null) }
            refreshCounts()
        }
    }

    fun syncMessages() {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = "Sincronizando mensagens recebidas...") }
            container.twilioRepository.syncMessages(notify = false)
                .onSuccess { count -> _events.tryEmit(AppEvent.Message("$count nova(s) mensagem(ns) recebida(s) pelo provedor.")) }
                .onFailure { _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao sincronizar mensagens.")) }
            _state.update { it.copy(busy = false, busyLabel = null) }
            refreshCounts()
        }
    }
}
