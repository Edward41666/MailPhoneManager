package com.mailphonemanager.app.ui.mail

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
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
import com.mailphonemanager.app.core.MailFolder
import com.mailphonemanager.app.core.formatShortDateTime
import com.mailphonemanager.app.data.database.MailMessageEntity
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.Routes
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.EmptyState
import com.mailphonemanager.app.ui.components.InfoBanner

@Composable
fun MailScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: MailViewModel = viewModel(factory = viewModelFactory { initializer { MailViewModel(container) } })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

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
            AppTopBar(
                title = stringResource(R.string.mail_title),
                actions = {
                    if (state.syncing) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp).padding(end = 4.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = { viewModel.refresh() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.mail_refresh))
                        }
                    }
                    IconButton(onClick = { navController.navigate(Routes.ACCOUNTS) }) {
                        Icon(Icons.Filled.AccountCircle, contentDescription = stringResource(R.string.mail_accounts))
                    }
                }
            )

            if (state.accounts.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Email,
                    title = stringResource(R.string.mail_no_accounts),
                    subtitle = stringResource(R.string.mail_no_accounts_sub)
                )
                Button(
                    onClick = { navController.navigate(Routes.ACCOUNTS) },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) { Text(stringResource(R.string.mail_connect_account)) }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = state.selectedAccount == null,
                            onClick = { viewModel.selectAccount(null) },
                            label = { Text(stringResource(R.string.mail_all_accounts)) }
                        )
                    }
                    items(state.accounts, key = { it.email }) { account ->
                        FilterChip(
                            selected = state.selectedAccount == account.email,
                            onClick = { viewModel.selectAccount(account.email) },
                            label = { Text(account.email, maxLines = 1) }
                        )
                    }
                }

                val syncError = state.accounts.mapNotNull { account ->
                    account.lastSyncError?.let { error -> account.email to error }
                }.firstOrNull()
                if (syncError != null) {
                    InfoBanner(
                        text = "${syncError.first}: ${syncError.second}",
                        icon = Icons.Filled.Warning,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(MailFolder.entries) { folder ->
                        FilterChip(
                            selected = state.folder == folder,
                            onClick = { viewModel.selectFolder(folder) },
                            label = { Text(stringResource(folder.titleRes)) },
                            leadingIcon = { Icon(folderIcon(folder), contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                    }
                }

                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.mail_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                )

                if (state.messages.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = folderIcon(state.folder),
                            title = stringResource(R.string.mail_empty_folder),
                            subtitle = stringResource(R.string.mail_empty_folder_sub)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        items(state.messages, key = { it.id }) { message ->
                            MessageRow(
                                message = message,
                                showAccount = state.selectedAccount == null,
                                onClick = { navController.navigate(Routes.message(message.id)) }
                            )
                        }
                    }
                }
            }
        }

        if (state.accounts.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = {
                    val account = state.selectedAccount ?: state.accounts.first().email
                    navController.navigate(Routes.compose(account))
                },
                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                text = { Text(stringResource(R.string.mail_compose)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            )
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun MessageRow(message: MailMessageEntity, showAccount: Boolean, onClick: () -> Unit) {
    val unread = "UNREAD" in message.labels
    val outgoing = "SENT" in message.labels || "DRAFT" in message.labels
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (unread) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (outgoing) stringResource(R.string.mail_to_prefix) + " " + message.to.ifBlank { "—" } else message.from.ifBlank { "—" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if ("DRAFT" in message.labels) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.mail_draft_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (message.hasAttachments) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.mail_has_attachment), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = message.internalDate.formatShortDateTime(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(
            text = message.subject,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, top = 2.dp)
        )
        Text(
            text = message.snippet.ifBlank { if (showAccount) message.accountEmail else "" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, top = 2.dp)
        )
        if (showAccount) {
            Text(
                text = message.accountEmail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 2.dp)
            )
        }
    }
}

fun folderIcon(folder: MailFolder): ImageVector = when (folder) {
    MailFolder.INBOX -> Icons.Filled.MailOutline
    MailFolder.SENT -> Icons.Filled.Send
    MailFolder.DRAFTS -> Icons.Filled.Edit
    MailFolder.ARCHIVED -> Icons.Filled.Done
    MailFolder.SPAM -> Icons.Filled.Warning
    MailFolder.TRASH -> Icons.Filled.Delete
}
