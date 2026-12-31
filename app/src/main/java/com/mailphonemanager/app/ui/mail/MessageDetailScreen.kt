package com.mailphonemanager.app.ui.mail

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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.core.formatBytes
import com.mailphonemanager.app.core.formatDateTime
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.mail.GmailMapper
import com.mailphonemanager.app.ui.Routes
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import com.mailphonemanager.app.ui.components.EmptyState
import com.mailphonemanager.app.ui.components.LoadingScreen

@Composable
fun MessageDetailScreen(container: AppContainer, navController: NavHostController, messageId: String) {
    val viewModel: MessageDetailViewModel = viewModel(
        key = "message_$messageId",
        factory = viewModelFactory { initializer { MessageDetailViewModel(container, container.gson, messageId) } }
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is AppEvent.Message -> {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(event.text)
                }
                AppEvent.Close -> navController.popBackStack()
            }
        }
    }

    val message = state.message

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = message?.subject?.takeIf { it.isNotBlank() } ?: stringResource(R.string.message_title),
                onBack = { navController.popBackStack() },
                actions = {
                    if (message != null) {
                        IconButton(onClick = viewModel::toggleRead) {
                            Icon(
                                if ("UNREAD" in message.labels) Icons.Filled.CheckCircle else Icons.Filled.Email,
                                contentDescription = stringResource(R.string.message_toggle_read)
                            )
                        }
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_actions))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if ("INBOX" in message.labels) stringResource(R.string.message_archive) else stringResource(R.string.message_unarchive)) },
                                onClick = { menuOpen = false; viewModel.toggleArchive() }
                            )
                            DropdownMenuItem(
                                text = { Text(if ("SPAM" in message.labels) stringResource(R.string.message_not_spam) else stringResource(R.string.message_spam)) },
                                onClick = { menuOpen = false; viewModel.toggleSpam() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.message_save_vault)) },
                                onClick = { menuOpen = false; viewModel.saveToVault() }
                            )
                            if ("TRASH" in message.labels) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.message_restore)) },
                                    onClick = { menuOpen = false; viewModel.restoreFromTrash() }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.message_trash)) },
                                    onClick = { menuOpen = false; viewModel.trash() }
                                )
                            }
                            if ("TRASH" in message.labels || "SPAM" in message.labels) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.message_delete_forever), color = MaterialTheme.colorScheme.error) },
                                    onClick = { menuOpen = false; confirmDelete = true }
                                )
                            }
                        }
                    }
                }
            )

            when {
                state.loading -> LoadingScreen()
                message == null -> EmptyState(
                    icon = Icons.Filled.Email,
                    title = stringResource(R.string.message_not_found),
                    subtitle = stringResource(R.string.message_not_found_sub)
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    item {
                        Text(message.subject, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.message_from) + ": " + message.from,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    stringResource(R.string.message_to) + ": " + message.to.ifBlank { "—" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!message.cc.isNullOrBlank()) {
                                    Text(
                                        "Cc: ${message.cc}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            message.internalDate.formatDateTime() + " • " + message.accountEmail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }

                    if (state.attachments.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                stringResource(R.string.message_attachments, state.attachments.size),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            state.attachments.forEach { attachment ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(attachment.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${attachment.mimeType} • ${formatBytes(attachment.size)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        when {
                            state.loadingBody -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.message_loading_body), style = MaterialTheme.typography.bodySmall)
                            }
                            state.bodyError != null -> Column {
                                Text(stringResource(R.string.message_body_error), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                Text(state.bodyError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = viewModel::retryBody) { Text(stringResource(R.string.retry)) }
                            }
                            else -> {
                                val body = message.bodyText?.takeIf { it.isNotBlank() }
                                    ?: message.bodyHtml?.takeIf { it.isNotBlank() }?.let { GmailMapper.htmlToPlain(it) }
                                    ?: message.snippet
                                SelectionContainer {
                                    Text(
                                        body.ifBlank { stringResource(R.string.message_empty_body) },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(16.dp))
                        if ("DRAFT" in message.labels) {
                            val draftId = message.draftId
                            Button(
                                onClick = { if (draftId != null) navController.navigate(Routes.compose(message.accountEmail, "draft", draftId = draftId)) },
                                enabled = draftId != null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.message_edit_draft))
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { navController.navigate(Routes.compose(message.accountEmail, "reply", messageId = message.id)) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.message_reply))
                                }
                                FilledTonalButton(
                                    onClick = { navController.navigate(Routes.compose(message.accountEmail, "forward", messageId = message.id)) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.message_forward))
                                }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.message_delete_title),
            text = stringResource(R.string.message_delete_text),
            confirmLabel = stringResource(R.string.message_delete_forever),
            onConfirm = { viewModel.deleteForever() },
            onDismiss = { confirmDelete = false }
        )
    }
}
