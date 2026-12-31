package com.mailphonemanager.app.ui.settings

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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class StorageStats(
    val accounts: Int = 0,
    val messages: Int = 0,
    val numbers: Int = 0,
    val providerSms: Int = 0,
    val vault: Int = 0,
    val loading: Boolean = true
)

class StorageViewModel(private val container: AppContainer) : androidx.lifecycle.ViewModel() {
    private val _stats = MutableStateFlow(StorageStats())
    val stats: StateFlow<StorageStats> = _stats.asStateFlow()

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val db = container.database
            _stats.value = StorageStats(
                accounts = db.mailAccountDao().getAll().size,
                messages = db.mailMessageDao().count(),
                numbers = db.phoneNumberDao().count(),
                providerSms = db.providerSmsDao().getAll().size,
                vault = db.vaultDao().count(),
                loading = false
            )
        }
    }

    fun clearMailCache() {
        viewModelScope.launch {
            container.mailRepository.clearMailCache()
            _events.tryEmit(AppEvent.Message("Cache de e-mails locais limpo. Sincronize para baixar novamente."))
            refresh()
        }
    }
}

@Composable
fun StorageScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: StorageViewModel = viewModel(factory = viewModelFactory { initializer { StorageViewModel(container) } })
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is AppEvent.Message) {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(event.text)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(title = stringResource(R.string.storage_title), onBack = { navController.popBackStack() })
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.storage_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StorageRow(Icons.Filled.AccountCircle, stringResource(R.string.storage_accounts), stats.accounts)
                        StorageRow(Icons.Filled.Email, stringResource(R.string.storage_messages), stats.messages)
                        StorageRow(Icons.Filled.Phone, stringResource(R.string.storage_numbers), stats.numbers)
                        StorageRow(Icons.Filled.Send, stringResource(R.string.storage_provider_sms), stats.providerSms)
                        StorageRow(Icons.Filled.Lock, stringResource(R.string.storage_vault), stats.vault)
                    }
                }
                Text(stringResource(R.string.storage_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { confirmClear = true },
                    enabled = stats.messages > 0,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.storage_clear_mail))
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.storage_clear_title),
            text = stringResource(R.string.storage_clear_text),
            confirmLabel = stringResource(R.string.storage_clear_mail),
            onConfirm = { viewModel.clearMailCache() },
            onDismiss = { confirmClear = false }
        )
    }
}

@Composable
private fun StorageRow(icon: ImageVector, label: String, value: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value.toString(), style = MaterialTheme.typography.titleMedium)
    }
}
