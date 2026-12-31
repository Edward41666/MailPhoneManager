package com.mailphonemanager.app.ui.mail

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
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
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.LoadingScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ComposeScreen(
    container: AppContainer,
    navController: NavHostController,
    account: String,
    mode: String,
    draftId: String?,
    sourceMessageId: String?
) {
    val viewModel: ComposeViewModel = viewModel(
        key = "compose_${account}_${mode}_${draftId}_${sourceMessageId}",
        factory = viewModelFactory { initializer { ComposeViewModel(container, account, mode, draftId, sourceMessageId) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showDiscard by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) { ComposeViewModel.readAttachment(context, uri) }
                if (picked != null) {
                    viewModel.addAttachment(picked.first, picked.second, picked.third)
                } else {
                    snackbar.showSnackbar(context.getString(R.string.compose_attach_error))
                }
            }
        }
    }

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

    val hasContent = state.to.isNotBlank() || state.cc.isNotBlank() || state.subject.isNotBlank() ||
        state.body.isNotBlank() || state.attachments.isNotEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = stringResource(composeTitleRes(mode, state.draftId != null)),
                onBack = { if (hasContent) showDiscard = true else viewModel.discardDraft() },
                actions = {
                    if (state.sending || state.savingDraft) {
                        CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp).size(22.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = viewModel::send, enabled = !state.loading) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.compose_send))
                        }
                    }
                }
            )
            if (state.loading) {
                LoadingScreen()
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.account + (state.accountName?.takeIf { it.isNotBlank() && it != state.account }?.let { " ($it)" } ?: ""),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.compose_from)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.to,
                        onValueChange = viewModel::setTo,
                        label = { Text(stringResource(R.string.compose_to)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.showCc) {
                        OutlinedTextField(
                            value = state.cc,
                            onValueChange = viewModel::setCc,
                            label = { Text(stringResource(R.string.compose_cc)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        TextButton(onClick = { viewModel.setShowCc(true) }) {
                            Text(stringResource(R.string.compose_add_cc))
                        }
                    }
                    OutlinedTextField(
                        value = state.subject,
                        onValueChange = viewModel::setSubject,
                        label = { Text(stringResource(R.string.compose_subject)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.body,
                        onValueChange = viewModel::setBody,
                        label = { Text(stringResource(R.string.compose_body)) },
                        minLines = 8,
                        maxLines = 20,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp)
                    )
                    if (state.attachments.isNotEmpty()) {
                        Text(
                            stringResource(R.string.compose_attachments, state.attachments.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        state.attachments.forEachIndexed { index, attachment ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(attachment.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatBytes(attachment.bytes.size.toLong()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { viewModel.removeAttachment(index) }) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            enabled = !state.sending && !state.savingDraft,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.compose_attach), maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = { viewModel.saveDraft(closeAfter = false) },
                            enabled = !state.sending && !state.savingDraft,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.compose_save_draft), maxLines = 1)
                        }
                    }
                    Button(
                        onClick = viewModel::send,
                        enabled = !state.sending && !state.savingDraft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.compose_send))
                    }
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.compose_leave_title)) },
            text = { Text(stringResource(R.string.compose_leave_text)) },
            confirmButton = {
                TextButton(onClick = { showDiscard = false; viewModel.saveDraft(closeAfter = true) }) {
                    Text(stringResource(R.string.compose_save_draft_close))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscard = false; viewModel.discardDraft() }) {
                    Text(stringResource(R.string.compose_discard), color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}

@StringRes
private fun composeTitleRes(mode: String, hasDraft: Boolean): Int = when {
    mode == "reply" -> R.string.compose_title_reply
    mode == "forward" -> R.string.compose_title_forward
    mode == "draft" || hasDraft -> R.string.compose_title_draft
    else -> R.string.compose_title_new
}
