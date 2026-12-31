package com.mailphonemanager.app.security

import android.os.SystemClock
import com.mailphonemanager.app.data.prefs.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Controla o bloqueio do app. unlockedInSession volta a false no cold start (quando o bloqueio
 * está ativo) e após o app ficar em segundo plano além do período de graça.
 */
class AppLockManager(private val settingsStore: SettingsStore, private val pinManager: PinManager) {
    private val _unlockedInSession = MutableStateFlow(false)
    val unlockedInSession: StateFlow<Boolean> = _unlockedInSession.asStateFlow()

    private var backgroundedAt = 0L

    fun onAppBackgrounded() {
        if (settingsStore.settings.value.lockEnabled) backgroundedAt = SystemClock.elapsedRealtime()
    }

    fun onAppForegrounded() {
        val enabled = settingsStore.settings.value.lockEnabled
        if (enabled && backgroundedAt != 0L && SystemClock.elapsedRealtime() - backgroundedAt > GRACE_MS) {
            _unlockedInSession.value = false
        }
        backgroundedAt = 0L
    }

    fun unlockWithPin(pin: String): Boolean {
        if (!pinManager.verify(pin)) return false
        _unlockedInSession.value = true
        return true
    }

    fun markUnlocked() { _unlockedInSession.value = true }
    fun lockNow() { _unlockedInSession.value = false }
    fun hasPin(): Boolean = pinManager.hasPin()
    fun setPin(pin: String) = pinManager.setPin(pin)
    fun clearPin() = pinManager.clear()

    companion object {
        private const val GRACE_MS = 15_000L
    }
}
