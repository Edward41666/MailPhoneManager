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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.core.openBrowser
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import com.mailphonemanager.app.ui.components.InfoBanner
import com.mailphonemanager.app.ui.components.SectionTitle
import androidx.compose.ui.platform.LocalContext

@Composable
fun IntegrationsScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: IntegrationsViewModel = viewModel(factory = viewModelFactory { initializer { IntegrationsViewModel(container) } })
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    var sid by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var confirmDisconnect by remember { mutableStateOf(false) }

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
            AppTopBar(title = stringResource(R.string.integrations_title), onBack = { navController.popBackStack() })
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    InfoBanner(
                        text = stringResource(R.string.integrations_intro),
                        icon = Icons.Filled.Info,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
                item {
                    Text(
                        stringResource(R.string.integrations_google_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        stringResource(R.string.integrations_google_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { navController.navigate(com.mailphonemanager.app.ui.Routes.ACCOUNTS) }) {
                        Text(stringResource(R.string.integrations_google_manage))
                    }
                }
                item { SectionTitle(stringResource(R.string.integrations_twilio_title)) }
                if (state.configured) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.integrations_twilio_connected), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.integrations_twilio_numbers, state.twilioNumbers), style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.integrations_twilio_messages, state.twilioMessages), style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { viewModel.syncNumbers() }, enabled = !state.busy) { Text(stringResource(R.string.integrations_twilio_sync_numbers)) }
                                    TextButton(onClick = { viewModel.syncMessages() }, enabled = !state.busy) { Text(stringResource(R.string.integrations_twilio_sync_messages)) }
                                    TextButton(onClick = { confirmDisconnect = true }, enabled = !state.busy) {
                                        Text(stringResource(R.string.integrations_twilio_disconnect), color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item {
                        OutlinedTextField(
                            value = sid,
                            onValueChange = { sid = it },
                            label = { Text(stringResource(R.string.integrations_twilio_sid)) },
                            placeholder = { Text("ACxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            label = { Text(stringResource(R.string.integrations_twilio_token)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Button(
                            onClick = { viewModel.connect(sid, token) },
                            enabled = !state.busy && sid.isNotBlank() && token.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.integrations_twilio_connect)) }
                    }
                    item {
                        TextButton(onClick = { openBrowser(context, "https://console.twilio.com/") }) {
                            Text(stringResource(R.string.integrations_twilio_console))
                        }
                    }
                }
                if (state.busy) {
                    item {
                        Column {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            state.busyLabel?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
                item {
                    InfoBanner(
                        text = stringResource(R.string.integrations_twilio_note),
                        icon = Icons.Filled.Info,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (confirmDisconnect) {
        ConfirmDialog(
            title = stringResource(R.string.integrations_twilio_disconnect_title),
            text = stringResource(R.string.integrations_twilio_disconnect_text),
            confirmLabel = stringResource(R.string.integrations_twilio_disconnect),
            onConfirm = { viewModel.disconnect(); sid = ""; token = "" },
            onDismiss = { confirmDisconnect = false }
        )
    }
}
