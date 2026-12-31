package com.mailphonemanager.app.ui.home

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import com.mailphonemanager.app.MpmApplication
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.formatDateTime
import com.mailphonemanager.app.data.database.MailAccountEntity
import com.mailphonemanager.app.data.database.MailMessageEntity
import com.mailphonemanager.app.data.database.PhoneNumberEntity
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.Routes
import com.mailphonemanager.app.ui.auth.findActivity
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.EmptyState
import com.mailphonemanager.app.ui.components.LoadingScreen
import com.mailphonemanager.app.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    val accounts: List<MailAccountEntity> = emptyList(),
    val messages: List<MailMessageEntity> = emptyList(),
    val numbers: List<PhoneNumberEntity> = emptyList(),
    val vaultCount: Int = 0
)

class HomeViewModel(container: AppContainer) : ViewModel() {
    val uiState: StateFlow<HomeUiState> = combine(
        container.mailRepository.accounts,
        container.mailRepository.messages,
        container.phoneRepository.numbers,
        container.vaultRepository.items
    ) { accounts, messages, numbers, vault ->
        HomeUiState(false, accounts, messages, numbers, vault.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    suspend fun refresh(container: AppContainer, activity: android.app.Activity): String? {
        runCatching { container.authManager.refreshAll(activity) }
        val outcomes = container.mailRepository.syncAll(notify = false)
        container.syncScheduler.syncNow()
        val failed = outcomes.firstOrNull { it.error != null }
        return failed?.error
    }
}

@Composable
fun HomeScreen(container: AppContainer, navController: NavHostController) {
    val app = LocalContext.current.applicationContext as MpmApplication
    val viewModel: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(container) } })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = stringResource(R.string.home_title),
            actions = {
                IconButton(onClick = {
                    scope.launch {
                        val error = viewModel.refresh(container, context.findActivity())
                        if (error != null) snackbar.showSnackbar(error)
                    }
                }) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.home_refresh))
                }
            }
        )
        if (state.loading) {
            LoadingScreen()
        } else {
            BoxWithSnackbar(snackbar) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard(
                                icon = Icons.Filled.Email,
                                value = state.accounts.size.toString(),
                                label = stringResource(R.string.home_accounts),
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                icon = Icons.Filled.Phone,
                                value = state.numbers.size.toString(),
                                label = stringResource(R.string.home_numbers),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard(
                                icon = Icons.Filled.Lock,
                                value = state.vaultCount.toString(),
                                label = stringResource(R.string.home_vault),
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                icon = Icons.Filled.MailOutline,
                                value = state.messages.size.toString(),
                                label = stringResource(R.string.home_messages_cached),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { navController.navigate(Routes.ACCOUNTS) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.home_add_account), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = { navController.navigate(Routes.numberEdit()) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.home_add_number), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    item {
                        val tempAddress by produceState<String?>(initialValue = null) {
                            value = withContext(Dispatchers.IO) {
                                runCatching { container.tempMailRepository.current()?.address }.getOrNull()
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ServiceCard(
                                icon = Icons.Filled.MailOutline,
                                title = stringResource(R.string.home_temp_mail),
                                subtitle = tempAddress ?: stringResource(R.string.home_no_mail),
                                highlight = tempAddress != null,
                                onClick = { navController.navigate(Routes.TEMP_MAIL) },
                                modifier = Modifier.weight(1f)
                            )
                            ServiceCard(
                                icon = Icons.Filled.Phone,
                                title = stringResource(R.string.home_temp_phone),
                                subtitle = stringResource(R.string.home_temp_phone_sub),
                                highlight = false,
                                onClick = { navController.navigate(Routes.TEMP_PHONE) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item { SectionTitle(stringResource(R.string.home_latest_messages)) }
                    if (state.messages.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Filled.MailOutline,
                                title = stringResource(R.string.home_no_messages),
                                subtitle = stringResource(R.string.home_no_messages_sub)
                            )
                        }
                    } else {
                        items(state.messages.take(5), key = { it.id }) { message ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { navController.navigate(Routes.message(message.id)) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = message.from.ifBlank { message.to }.ifBlank { message.accountEmail },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if ("UNREAD" in message.labels) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = message.subject,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = message.internalDate.formatDateTime().take(10),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                    item { SectionTitle(stringResource(R.string.home_latest_numbers)) }
                    if (state.numbers.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Filled.Phone,
                                title = stringResource(R.string.home_no_numbers),
                                subtitle = stringResource(R.string.home_no_numbers_sub)
                            )
                        }
                    } else {
                        items(state.numbers.take(3), key = { it.id }) { number ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { navController.navigate(Routes.numberEdit(number.id)) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = number.internationalFormat.ifBlank { number.e164 },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = listOf(number.category, number.description).filter { it.isNotBlank() }.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    highlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StatCard(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
private fun BoxWithSnackbar(snackbar: SnackbarHostState, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
        content()
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
}
