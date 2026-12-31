package com.mailphonemanager.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.mailphonemanager.app.network.DriveFile
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import com.mailphonemanager.app.ui.components.InfoBanner
import com.mailphonemanager.app.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PassphrasePurpose { EXPORT_LOCAL, IMPORT_LOCAL, UPLOAD_DRIVE, DOWNLOAD_DRIVE }

@Composable
fun BackupScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: BackupViewModel = viewModel(factory = viewModelFactory { initializer { BackupViewModel(container) } })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingFileName by remember { mutableStateOf<String?>(null) }
    var pendingImportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingDriveFile by remember { mutableStateOf<DriveFile?>(null) }
    var passphrasePurpose by remember { mutableStateOf<PassphrasePurpose?>(null) }
    var confirmDriveDelete by remember { mutableStateOf<DriveFile?>(null) }

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val bytes = pendingBytes
        val name = pendingFileName
        pendingBytes = null
        pendingFileName = null
        if (uri != null && bytes != null) {
            scope.launch {
                val error = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Não foi possível abrir o destino.")
                    }
                }.exceptionOrNull()
                snackbar.showSnackbar(
                    if (error == null) context.getString(R.string.backup_export_ok, name ?: "") else (error.message ?: "Falha ao salvar arquivo.")
                )
            }
        }
    }

    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                }
                if (bytes == null || bytes.isEmpty()) {
                    snackbar.showSnackbar(context.getString(R.string.backup_read_error))
                } else {
                    pendingImportBytes = bytes
                    passphrasePurpose = PassphrasePurpose.IMPORT_LOCAL
                }
            }
        }
    }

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
            AppTopBar(title = stringResource(R.string.backup_title), onBack = { navController.popBackStack() })
            if (state.busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.busyLabel?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(stringResource(R.string.backup_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item {
                    InfoBanner(
                        text = stringResource(R.string.backup_security_note),
                        icon = Icons.Filled.Info,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
                item { SectionTitle(stringResource(R.string.backup_local_section)) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { passphrasePurpose = PassphrasePurpose.EXPORT_LOCAL },
                            enabled = !state.busy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.backup_export), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { openDocument.launch(arrayOf("*/*")) },
                            enabled = !state.busy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.backup_import), maxLines = 1)
                        }
                    }
                }
                item { SectionTitle(stringResource(R.string.backup_drive_section)) }
                if (state.accounts.isEmpty()) {
                    item {
                        Text(stringResource(R.string.backup_drive_no_accounts), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.accounts, key = { it.email }) { account ->
                                FilterChip(
                                    selected = state.driveAccount == account.email,
                                    onClick = { viewModel.selectDriveAccount(account.email) },
                                    label = { Text(account.email, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                    item {
                        if (!state.driveUsable) {
                            InfoBanner(
                                text = stringResource(R.string.backup_drive_token_hint),
                                icon = Icons.Filled.Info,
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { passphrasePurpose = PassphrasePurpose.UPLOAD_DRIVE },
                                    enabled = !state.busy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.backup_drive_upload), maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.loadDrive() },
                                    enabled = !state.busy && !state.driveLoading,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.backup_drive_refresh), maxLines = 1)
                                }
                            }
                        }
                    }
                    if (state.driveLoading) {
                        item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                    }
                    items(state.driveFiles, key = { it.id }) { file ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.name.orEmpty(), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOfNotNull(file.createdTime?.take(16)?.replace("T", " "), file.size?.toLongOrNull()?.let { formatBytes(it) }).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = {
                                    pendingDriveFile = file
                                    passphrasePurpose = PassphrasePurpose.DOWNLOAD_DRIVE
                                }) { Text(stringResource(R.string.backup_drive_import)) }
                                IconButton(onClick = { confirmDriveDelete = file }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    passphrasePurpose?.let { purpose ->
        PassphraseDialog(
            title = stringResource(
                when (purpose) {
                    PassphrasePurpose.EXPORT_LOCAL, PassphrasePurpose.UPLOAD_DRIVE -> R.string.passphrase_title_create
                    PassphrasePurpose.IMPORT_LOCAL, PassphrasePurpose.DOWNLOAD_DRIVE -> R.string.passphrase_title_enter
                }
            ),
            requireConfirm = purpose == PassphrasePurpose.EXPORT_LOCAL || purpose == PassphrasePurpose.UPLOAD_DRIVE,
            onDismiss = { passphrasePurpose = null; pendingDriveFile = null },
            onConfirm = { passphrase ->
                passphrasePurpose = null
                when (purpose) {
                    PassphrasePurpose.EXPORT_LOCAL -> viewModel.prepareExport(passphrase) { bytes, name ->
                        pendingBytes = bytes
                        pendingFileName = name
                        createDocument.launch(name)
                    }
                    PassphrasePurpose.IMPORT_LOCAL -> {
                        val bytes = pendingImportBytes ?: return@PassphraseDialog
                        pendingImportBytes = null
                        viewModel.importLocal(bytes, passphrase)
                    }
                    PassphrasePurpose.UPLOAD_DRIVE -> viewModel.uploadDrive(passphrase)
                    PassphrasePurpose.DOWNLOAD_DRIVE -> {
                        val file = pendingDriveFile ?: return@PassphraseDialog
                        pendingDriveFile = null
                        viewModel.downloadDrive(file, passphrase)
                    }
                }
            }
        )
    }

    confirmDriveDelete?.let { file ->
        ConfirmDialog(
            title = stringResource(R.string.backup_drive_delete_title),
            text = stringResource(R.string.backup_drive_delete_text, file.name.orEmpty()),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { viewModel.deleteDrive(file) },
            onDismiss = { confirmDriveDelete = null }
        )
    }
}

@Composable
private fun PassphraseDialog(
    title: String,
    requireConfirm: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.passphrase_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it; error = null },
                    label = { Text(stringResource(R.string.passphrase_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                if (requireConfirm) {
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it; error = null },
                        label = { Text(stringResource(R.string.passphrase_confirm)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (passphrase.length < 8) {
                    error = "Use uma senha com pelo menos 8 caracteres."
                } else if (requireConfirm && passphrase != confirm) {
                    error = "As senhas não coincidem."
                } else {
                    onConfirm(passphrase.toCharArray())
                }
            }) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
