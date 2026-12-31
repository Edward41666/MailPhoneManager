package com.mailphonemanager.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.core.formatDateTime
import com.mailphonemanager.app.core.openBrowser
import com.mailphonemanager.app.data.database.MailAccountEntity
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.auth.rememberGoogleAuthLauncher
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import com.mailphonemanager.app.ui.components.EmptyState
import com.mailphonemanager.app.ui.components.InfoBanner
import com.mailphonemanager.app.ui.mail.AccountsViewModel
import kotlinx.coroutines.launch

private const val GOOGLE_SIGNUP_URL = "https://accounts.google.com/signup"

@Composable
fun AccountsScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: AccountsViewModel = viewModel(factory = viewModelFactory { initializer { AccountsViewModel(container) } })
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<MailAccountEntity?>(null) }

    val authLauncher = rememberGoogleAuthLauncher(
        onToken = { viewModel.onTokenReceived(it) },
        onError = { message -> scope.launch { snackbar.showSnackbar(message) } }
    )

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
            AppTopBar(title = stringResource(R.string.accounts_title), onBack = { navController.popBackStack() })
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        stringResource(R.string.accounts_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { authLauncher(null) },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.accounts_add), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { openBrowser(context, GOOGLE_SIGNUP_URL) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.accounts_create), maxLines = 1)
                        }
                    }
                }
                if (busy) {
                    item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                }
                if (accounts.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Filled.Email,
                            title = stringResource(R.string.accounts_empty),
                            subtitle = stringResource(R.string.accounts_empty_sub)
                        )
                    }
                }
                items(accounts, key = { it.email }) { account ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(account.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(account.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.accounts_last_sync) + ": " + (account.lastSyncAt?.formatDateTime() ?: stringResource(R.string.accounts_never)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!account.lastSyncError.isNullOrBlank()) {
                                Text(account.lastSyncError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(onClick = { authLauncher(account.email) }, enabled = !busy) {
                                    Text(stringResource(R.string.accounts_reconnect))
                                }
                                TextButton(onClick = { viewModel.sync(account.email) }) {
                                    Text(stringResource(R.string.accounts_sync_now))
                                }
                                TextButton(onClick = { pendingDelete = account }) {
                                    Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                item {
                    InfoBanner(
                        text = stringResource(R.string.accounts_footer),
                        icon = Icons.Filled.Info,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    pendingDelete?.let { account ->
        ConfirmDialog(
            title = stringResource(R.string.accounts_remove_title),
            text = stringResource(R.string.accounts_remove_text, account.email),
            confirmLabel = stringResource(R.string.remove),
            onConfirm = { viewModel.remove(account.email) },
            onDismiss = { pendingDelete = null }
        )
    }
}
