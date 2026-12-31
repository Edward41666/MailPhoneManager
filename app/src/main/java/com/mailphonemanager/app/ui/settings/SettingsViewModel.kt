package com.mailphonemanager.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.data.prefs.AppSettings
import com.mailphonemanager.app.di.AppContainer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val loaded: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val hasPin: Boolean = false
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    private val pinTick = kotlinx.coroutines.flow.MutableStateFlow(0)

    val uiState: StateFlow<SettingsUiState> = combine(
        container.settingsStore.settings,
        pinTick
    ) { settings, _ ->
        SettingsUiState(loaded = settings.loaded, settings = settings, hasPin = container.pinManager.hasPin())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setTheme(value: String) {
        viewModelScope.launch { container.settingsStore.setTheme(value) }
    }

    fun setLanguage(value: String) {
        viewModelScope.launch { container.settingsStore.setLanguage(value) }
    }

    fun setNotifications(value: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setNotificationsEnabled(value)
            if (value && !container.notifications.canNotify()) {
                _events.tryEmit(AppEvent.Message("Ative a permissão de notificações nas configurações do sistema para receber avisos."))
            }
        }
    }

    fun createPinAndEnable(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = runCatching {
                container.pinManager.setPin(pin)
                container.settingsStore.setLockEnabled(true)
                container.appLock.markUnlocked()
            }.onFailure {
                _events.tryEmit(AppEvent.Message(it.message ?: "Não foi possível definir o PIN."))
            }.isSuccess
            if (ok) pinTick.value++
            onResult(ok)
        }
    }

    fun disableLock(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            if (!container.pinManager.verify(pin)) {
                onResult(false)
                return@launch
            }
            container.settingsStore.setBiometricEnabled(false)
            container.settingsStore.setLockEnabled(false)
            container.pinManager.clear()
            container.appLock.markUnlocked()
            pinTick.value++
            _events.tryEmit(AppEvent.Message("Bloqueio desativado."))
            onResult(true)
        }
    }

    fun changePin(current: String, newPin: String): Boolean {
        if (!container.pinManager.verify(current)) return false
        return runCatching { container.pinManager.setPin(newPin) }.isSuccess
    }

    fun setBiometric(value: Boolean) {
        viewModelScope.launch {
            if (value && !container.pinManager.hasPin()) {
                _events.tryEmit(AppEvent.Message("Defina um PIN antes de ativar a biometria."))
                return@launch
            }
            container.settingsStore.setBiometricEnabled(value)
        }
    }

    fun lockNow() {
        container.appLock.lockNow()
    }
}
