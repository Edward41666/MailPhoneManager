package com.mailphonemanager.app.ui.phone

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.core.PhoneUtils
import com.mailphonemanager.app.core.formatDateTime
import com.mailphonemanager.app.core.formatShortDateTime
import com.mailphonemanager.app.data.database.PhoneNumberEntity
import com.mailphonemanager.app.data.database.ProviderSmsEntity
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.phone.DeviceSms
import com.mailphonemanager.app.ui.Routes
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import com.mailphonemanager.app.ui.components.EmptyState
import com.mailphonemanager.app.ui.components.InfoBanner
import kotlinx.coroutines.launch

@Composable
fun PhoneScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: PhoneViewModel = viewModel(factory = viewModelFactory { initializer { PhoneViewModel(container) } })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var pendingDelete by remember { mutableStateOf<PhoneNumberEntity?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onPermissionResult(granted)
        if (!granted) scope.launch { snackbar.showSnackbar(context.getString(R.string.phone_sms_permission_denied)) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is AppEvent.Message) {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(event.text)
            }
        }
    }
    LaunchedEffect(state.tab, state.smsSource, state.smsPermission) {
        if (state.tab == 1 && state.smsSource == 0 && state.smsPermission && state.deviceSms.isEmpty()) {
            viewModel.loadDeviceSms()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = stringResource(R.string.phone_title),
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.phone_refresh))
                    }
                }
            )
            TabRow(selectedTabIndex = state.tab) {
                Tab(selected = state.tab == 0, onClick = { viewModel.setTab(0) }, text = { Text(stringResource(R.string.phone_tab_numbers)) })
                Tab(selected = state.tab == 1, onClick = { viewModel.setTab(1) }, text = { Text(stringResource(R.string.phone_tab_sms)) })
            }

            if (state.tab == 0) {
                NumbersTab(
                    state = state,
                    onQuery = viewModel::setQuery,
                    onCategory = viewModel::setCategoryFilter,
                    onCopy = { number ->
                        clipboard.setText(AnnotatedString(number.e164))
                        scope.launch { snackbar.showSnackbar(context.getString(R.string.phone_copied)) }
                    },
                    onCall = { number ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number.e164)}")))
                        }.onFailure { scope.launch { snackbar.showSnackbar(context.getString(R.string.phone_no_dialer)) } }
                    },
                    onSaveVault = viewModel::saveNumberToVault,
                    onEdit = { number -> navController.navigate(Routes.numberEdit(number.id)) },
                    onDelete = { number -> pendingDelete = number }
                )
            } else {
                SmsTab(
                    state = state,
                    onSource = viewModel::setSmsSource,
                    onQuery = viewModel::setSmsQuery,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.READ_SMS) },
                    onOpenIntegrations = { navController.navigate(Routes.INTEGRATIONS) },
                    onSyncProvider = viewModel::syncProviderMessages
                )
            }
        }

        if (state.tab == 0) {
            ExtendedFloatingActionButton(
                onClick = { navController.navigate(Routes.numberEdit()) },
                icon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                text = { Text(stringResource(R.string.phone_add)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            )
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    pendingDelete?.let { number ->
        ConfirmDialog(
            title = stringResource(R.string.phone_delete_title),
            text = stringResource(R.string.phone_delete_text, number.internationalFormat.ifBlank { number.e164 }),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { viewModel.deleteNumber(number.id) },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun NumbersTab(
    state: PhoneUiState,
    onQuery: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onCopy: (PhoneNumberEntity) -> Unit,
    onCall: (PhoneNumberEntity) -> Unit,
    onSaveVault: (PhoneNumberEntity) -> Unit,
    onEdit: (PhoneNumberEntity) -> Unit,
    onDelete: (PhoneNumberEntity) -> Unit
) {
    val filtered = remember(state.numbers, state.query, state.categoryFilter) {
        state.numbers.filter { number ->
            (state.categoryFilter == null || number.category == state.categoryFilter) &&
                (state.query.isBlank() || listOf(
                    number.e164, number.internationalFormat, countryNameOf(number),
                    number.category, number.description, number.notes
                ).any { it.contains(state.query.trim(), ignoreCase = true) })
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQuery,
            placeholder = { Text(stringResource(R.string.phone_search_numbers)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear)) }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
        )
        if (state.categories.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(selected = state.categoryFilter == null, onClick = { onCategory(null) }, label = { Text(stringResource(R.string.all)) })
                }
                items(state.categories) { category ->
                    FilterChip(selected = state.categoryFilter == category, onClick = { onCategory(category) }, label = { Text(category) })
                }
            }
        }
        if (filtered.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Phone,
                title = if (state.numbers.isEmpty()) stringResource(R.string.phone_empty) else stringResource(R.string.phone_empty_filter),
                subtitle = if (state.numbers.isEmpty()) stringResource(R.string.phone_empty_sub) else null
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(filtered, key = { it.id }) { number ->
                    NumberCard(number, onCopy, onCall, onSaveVault, onEdit, onDelete)
                }
            }
        }
    }
}

@Composable
private fun NumberCard(
    number: PhoneNumberEntity,
    onCopy: (PhoneNumberEntity) -> Unit,
    onCall: (PhoneNumberEntity) -> Unit,
    onSaveVault: (PhoneNumberEntity) -> Unit,
    onEdit: (PhoneNumberEntity) -> Unit,
    onDelete: (PhoneNumberEntity) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        number.internationalFormat.ifBlank { number.e164 },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        buildString {
                            append(number.category)
                            val country = countryNameOf(number)
                            if (country.isNotBlank()) append(" • $country (${number.callingCode})")
                            if (number.source == PhoneNumberEntity.SOURCE_TWILIO) append(" • Twilio")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (number.verified) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(stringResource(R.string.phone_verified), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (number.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(number.description, style = MaterialTheme.typography.bodyMedium)
            }
            if (number.notes.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(number.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (!number.lineStatus.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.phone_line_status) + ": " + lineStatusLabel(number.lineStatus.orEmpty()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { onCall(number) }) { Icon(Icons.Filled.Call, contentDescription = stringResource(R.string.phone_call)) }
                IconButton(onClick = { onCopy(number) }) { Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.copy)) }
                IconButton(onClick = { onSaveVault(number) }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.phone_save_vault)) }
                IconButton(onClick = { onEdit(number) }) { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit)) }
                IconButton(onClick = { onDelete(number) }) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete)) }
            }
        }
    }
}

@Composable
private fun lineStatusLabel(status: String): String = when (status) {
    "in-use" -> stringResource(R.string.phone_line_active)
    "pending" -> stringResource(R.string.phone_line_pending)
    "offline" -> stringResource(R.string.phone_line_offline)
    else -> status
}

@Composable
private fun SmsTab(
    state: PhoneUiState,
    onSource: (Int) -> Unit,
    onQuery: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenIntegrations: () -> Unit,
    onSyncProvider: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = state.smsSource == 0, onClick = { onSource(0) }, label = { Text(stringResource(R.string.phone_sms_device)) })
            FilterChip(selected = state.smsSource == 1, onClick = { onSource(1) }, label = { Text(stringResource(R.string.phone_sms_provider)) })
        }
        if (state.smsLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        if (state.smsSource == 0) {
            if (!state.smsPermission) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
                    EmptyState(
                        icon = Icons.Filled.Send,
                        title = stringResource(R.string.phone_sms_permission_title),
                        subtitle = stringResource(R.string.phone_sms_permission_sub)
                    )
                    OutlinedButton(onClick = onRequestPermission, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.phone_sms_grant))
                    }
                }
            } else {
                val filtered = remember(state.deviceSms, state.smsQuery) {
                    if (state.smsQuery.isBlank()) state.deviceSms
                    else state.deviceSms.filter { it.address.contains(state.smsQuery.trim(), true) || it.body.contains(state.smsQuery.trim(), true) }
                }
                SmsSearchField(state.smsQuery, onQuery)
                InfoBanner(
                    text = stringResource(R.string.phone_sms_device_note),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                if (filtered.isEmpty()) {
                    EmptyState(icon = Icons.Filled.Send, title = stringResource(R.string.phone_sms_empty))
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(filtered, key = { it.id }) { sms -> DeviceSmsRow(sms) }
                    }
                }
            }
        } else {
            if (!state.twilioConfigured) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
                    EmptyState(
                        icon = Icons.Filled.Send,
                        title = stringResource(R.string.phone_provider_not_configured),
                        subtitle = stringResource(R.string.phone_provider_not_configured_sub)
                    )
                    OutlinedButton(onClick = onOpenIntegrations, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.phone_provider_configure))
                    }
                }
            } else {
                val filtered = remember(state.providerSms, state.smsQuery) {
                    if (state.smsQuery.isBlank()) state.providerSms
                    else state.providerSms.filter {
                        it.phoneNumber.contains(state.smsQuery.trim(), true) ||
                            it.remoteNumber.contains(state.smsQuery.trim(), true) ||
                            it.body.contains(state.smsQuery.trim(), true)
                    }
                }
                SmsSearchField(state.smsQuery, onQuery)
                InfoBanner(
                    text = stringResource(R.string.phone_sms_provider_note),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                if (filtered.isEmpty()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(icon = Icons.Filled.Send, title = stringResource(R.string.phone_sms_provider_empty))
                        OutlinedButton(onClick = onSyncProvider) { Text(stringResource(R.string.phone_provider_sync)) }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(filtered, key = { it.id }) { sms -> ProviderSmsRow(sms) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmsSearchField(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.phone_sms_search)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear)) }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

@Composable
private fun DeviceSmsRow(sms: DeviceSms) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                sms.address.ifBlank { stringResource(R.string.phone_sms_unknown_sender) },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (sms.read) FontWeight.Normal else FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                (if (sms.isIncoming) "" else stringResource(R.string.phone_sms_sent) + " • ") + sms.date.formatShortDateTime(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(sms.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ProviderSmsRow(sms: ProviderSmsEntity) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "De ${sms.remoteNumber}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(sms.date.formatDateTime(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
        Text(
            stringResource(R.string.phone_sms_for_line) + ": ${sms.phoneNumber}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(sms.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 5, overflow = TextOverflow.Ellipsis)
    }
}

private fun countryNameOf(number: PhoneNumberEntity): String =
    if (number.countryIso.isBlank()) "" else runCatching { PhoneUtils.countryName(number.countryIso) }.getOrDefault("")
