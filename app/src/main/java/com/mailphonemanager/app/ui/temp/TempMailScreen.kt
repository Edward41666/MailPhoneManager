package com.mailphonemanager.app.ui.temp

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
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
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.formatShortDateTime
import com.mailphonemanager.app.data.database.VaultItemEntity
import com.mailphonemanager.app.data.database.VaultType
import com.mailphonemanager.app.data.repository.VaultRepository
import com.mailphonemanager.app.data.temp.TempMailRepository
import com.mailphonemanager.app.data.temp.TempMailSession
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.network.TempMailMessage
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import com.mailphonemanager.app.ui.components.EmptyState
import com.mailphonemanager.app.ui.components.InfoBanner
import com.mailphonemanager.app.ui.components.LoadingScreen
import com.mailphonemanager.app.ui.components.SectionTitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

enum class TempMailNotice { CREATED, REMOVED, ADDRESS_COPIED, CODE_COPIED, SAVED_VAULT, VAULT_ERROR }

data class TempMailUiState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val sessions: List<TempMailSession> = emptyList(),
    val session: TempMailSession? = null,
    val messages: List<TempMailMessage> = emptyList(),
    val openedId: String? = null,
    val error: String? = null,
    val notice: TempMailNotice? = null
)

class TempMailViewModel(
    private val repository: TempMailRepository,
    private val vaultRepository: VaultRepository
) : ViewModel() {
    private val _state = MutableStateFlow(TempMailUiState())
    val state: StateFlow<TempMailUiState> = _state.asStateFlow()

    init {
        val list = repository.sessions()
        val session = repository.current()
        _state.update { it.copy(sessions = list, session = session, loading = session != null) }
        if (session != null) refresh()
    }

    fun generateAddress() = viewModelScope.launch {
        _state.update { it.copy(busy = true, error = null) }
        repository.generateAddress()
            .onSuccess { session ->
                _state.update {
                    it.copy(
                        busy = false, sessions = repository.sessions(), session = session,
                        messages = emptyList(), openedId = null, loading = false,
                        notice = TempMailNotice.CREATED
                    )
                }
                refresh()
            }
            .onFailure { error -> fail(error) }
    }

    fun selectAddress(address: String) = viewModelScope.launch {
        if (repository.current()?.address == address) return@launch
        repository.select(address)
        val session = repository.current()
        _state.update {
            it.copy(session = session, messages = emptyList(), openedId = null, busy = true, error = null)
        }
        if (session != null) loadMessages(session.address) else _state.update { it.copy(busy = false) }
    }

    fun removeAddress(address: String) = viewModelScope.launch {
        repository.removeLocal(address)
        val session = repository.current()
        _state.update {
            it.copy(
                sessions = repository.sessions(), session = session, messages = emptyList(),
                openedId = null, busy = session != null, error = null, notice = TempMailNotice.REMOVED
            )
        }
        if (session != null) loadMessages(session.address) else _state.update { it.copy(busy = false, loading = false) }
    }

    fun refresh() = viewModelScope.launch {
        val session = repository.current()
        if (session == null) {
            _state.update { it.copy(loading = false) }
            return@launch
        }
        _state.update { it.copy(busy = true, error = null) }
        loadMessages(session.address)
    }

    private suspend fun loadMessages(address: String) {
        repository.messages(address)
            .onSuccess { list ->
                _state.update { current ->
                    if (current.session?.address != address) current
                    else current.copy(busy = false, loading = false, messages = list.reversed())
                }
            }
            .onFailure { error -> fail(error) }
    }

    fun toggleMessage(id: String) = _state.update { current ->
        current.copy(openedId = if (current.openedId == id) null else id)
    }

    fun saveMessageToVault(message: TempMailMessage) {
        viewModelScope.launch {
            val session = _state.value.session ?: return@launch
            val body = message.bodyText.ifBlank { stripHtml(message.bodyHtml) }
            val content = buildString {
                appendLine("De: ${message.from}")
                if (message.to.isNotBlank()) appendLine("Para: ${message.to}")
                appendLine("Data: ${isoShort(message.createdAt)}")
                appendLine("Endereço: ${session.address}")
                appendLine()
                append(body)
            }
            val id = runCatching {
                vaultRepository.save(
                    VaultItemEntity(
                        type = VaultType.EMAIL,
                        title = message.subject.ifBlank { "(sem assunto)" },
                        content = content,
                        category = "E-mails temporários"
                    )
                )
            }.getOrNull() ?: 0L
            _state.update {
                it.copy(notice = if (id > 0) TempMailNotice.SAVED_VAULT else TempMailNotice.VAULT_ERROR)
            }
        }
    }

    fun onAddressCopied() = _state.update { it.copy(notice = TempMailNotice.ADDRESS_COPIED) }
    fun onCodeCopied() = _state.update { it.copy(notice = TempMailNotice.CODE_COPIED) }
    fun consumeNotice() = _state.update { it.copy(notice = null) }

    private fun fail(error: Throwable) {
        _state.update { it.copy(busy = false, loading = false, error = error.message ?: "error") }
    }
}

@Composable
fun TempMailScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: TempMailViewModel = viewModel(factory = viewModelFactory {
        initializer { TempMailViewModel(container.tempMailRepository, container.vaultRepository) }
    })
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    var pendingRemove by remember { mutableStateOf<TempMailSession?>(null) }

    val noticeText = when (state.notice) {
        TempMailNotice.CREATED -> stringResource(R.string.temp_mail_created)
        TempMailNotice.REMOVED -> stringResource(R.string.temp_mail_deleted)
        TempMailNotice.ADDRESS_COPIED -> stringResource(R.string.temp_mail_address_copied)
        TempMailNotice.CODE_COPIED -> stringResource(R.string.temp_mail_code_copied)
        TempMailNotice.SAVED_VAULT -> stringResource(R.string.temp_mail_saved_vault)
        TempMailNotice.VAULT_ERROR -> stringResource(R.string.temp_mail_vault_error)
        null -> null
    }
    LaunchedEffect(state.notice) {
        if (noticeText != null) {
            snackbar.showSnackbar(noticeText)
            viewModel.consumeNotice()
        }
    }
    val genericError = stringResource(R.string.temp_mail_error_generic)

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.temp_mail_title),
                onBack = { navController.popBackStack() },
                actions = {
                    if (state.session != null) {
                        IconButton(onClick = viewModel::refresh, enabled = !state.busy) {
                            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.temp_mail_refresh))
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        when {
            state.loading -> LoadingScreen(Modifier.padding(padding))
            state.session == null -> NoAddress(
                modifier = Modifier.padding(padding),
                busy = state.busy,
                genericError = genericError,
                error = state.error,
                onGenerate = viewModel::generateAddress
            )
            else -> Inbox(
                modifier = Modifier.padding(padding),
                state = state,
                genericError = genericError,
                onCopy = { text, isCode ->
                    clipboard.setText(AnnotatedString(text))
                    if (isCode) viewModel.onCodeCopied() else viewModel.onAddressCopied()
                },
                onRefresh = viewModel::refresh,
                onGenerate = viewModel::generateAddress,
                onSelect = viewModel::selectAddress,
                onRemove = { session -> pendingRemove = session },
                onToggle = viewModel::toggleMessage,
                onSaveVault = viewModel::saveMessageToVault
            )
        }
    }

    val target = pendingRemove
    if (target != null) {
        ConfirmDialog(
            title = stringResource(R.string.temp_mail_delete_title),
            text = target.address + "\n\n" + stringResource(R.string.temp_mail_delete_text),
            confirmLabel = stringResource(R.string.temp_mail_delete),
            onConfirm = { viewModel.removeAddress(target.address) },
            onDismiss = { pendingRemove = null },
            destructive = true
        )
    }
}

@Composable
private fun NoAddress(
    modifier: Modifier,
    busy: Boolean,
    genericError: String,
    error: String?,
    onGenerate: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        EmptyState(
            icon = Icons.Filled.MailOutline,
            title = stringResource(R.string.temp_mail_no_address),
            subtitle = stringResource(R.string.temp_mail_no_address_sub)
        )
        if (error != null) {
            InfoBanner(text = genericError + "\n" + error, icon = Icons.Filled.MailOutline)
            Spacer(Modifier.height(12.dp))
        }
        Button(onClick = onGenerate, enabled = !busy) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(8.dp))
            }
            Text(stringResource(R.string.temp_mail_generate))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.temp_mail_provider_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Inbox(
    modifier: Modifier,
    state: TempMailUiState,
    genericError: String,
    onCopy: (String, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onGenerate: () -> Unit,
    onSelect: (String) -> Unit,
    onRemove: (TempMailSession) -> Unit,
    onToggle: (String) -> Unit,
    onSaveVault: (TempMailMessage) -> Unit
) {
    val session = state.session ?: return
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.temp_mail_address_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = session.address,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { onCopy(session.address, false) }) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.temp_mail_copy_address), maxLines = 1)
                        }
                        OutlinedButton(onClick = onRefresh, enabled = !state.busy) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.temp_mail_refresh), maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onGenerate, enabled = !state.busy) {
                            Text(stringResource(R.string.temp_mail_regenerate))
                        }
                        TextButton(onClick = { onRemove(session) }, enabled = !state.busy) {
                            Text(
                                text = stringResource(R.string.temp_mail_delete),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
        if (state.error != null) {
            item { InfoBanner(text = genericError + "\n" + state.error, icon = Icons.Filled.MailOutline) }
        }
        if (state.sessions.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.temp_mail_saved_title)) }
            items(state.sessions, key = { "session:" + it.address }) { saved ->
                val active = saved.address == session.address
                Card(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = !active && !state.busy) {
                        onSelect(saved.address)
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = saved.address,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val created = if (saved.createdAt > 0) saved.createdAt.formatShortDateTime() else ""
                            Text(
                                text = listOf(
                                    if (active) stringResource(R.string.temp_mail_in_use) else "",
                                    created
                                ).filter { it.isNotBlank() }.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onCopy(saved.address, false) }) {
                            Icon(
                                Icons.Filled.Share,
                                contentDescription = stringResource(R.string.temp_mail_copy_address),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = { onRemove(saved) }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.temp_mail_delete),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
        item { InfoBanner(text = stringResource(R.string.temp_mail_provider_note), icon = Icons.Filled.MailOutline) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(stringResource(R.string.temp_mail_inbox_title), modifier = Modifier.weight(1f))
                if (state.busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
        }
        if (state.messages.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.MailOutline,
                    title = stringResource(R.string.temp_mail_empty_title),
                    subtitle = stringResource(R.string.temp_mail_empty_sub)
                )
            }
        } else {
            items(state.messages, key = { it.id.ifBlank { it.createdAt + it.subject } }) { message ->
                val opened = state.openedId == message.id && message.id.isNotBlank()
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { if (message.id.isNotBlank()) onToggle(message.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = message.from.ifBlank { "?" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = message.subject.ifBlank { "(sem assunto)" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = isoShort(message.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (opened) {
                            val body = message.bodyText.ifBlank { stripHtml(message.bodyHtml) }
                            val code = extractCode(body)
                            if (code != null) {
                                Spacer(Modifier.height(8.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.temp_mail_code_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = code,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        TextButton(onClick = { onCopy(code, true) }) {
                                            Text(stringResource(R.string.temp_mail_copy_code))
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = body.ifBlank { stringResource(R.string.temp_mail_body_empty) },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (message.attachments.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.temp_mail_attachments) + ": " +
                                        message.attachments.joinToString(", ") { it.name.ifBlank { it.id } },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { onSaveVault(message) }) {
                                Text(stringResource(R.string.temp_mail_save_vault))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun stripHtml(html: String): String = html
    .replace(Regex("<(script|style)[^>]*>.*?</\\1>", RegexOption.DOT_MATCHES_ALL), " ")
    .replace(Regex("<[^>]+>"), " ")
    .replace("&nbsp;", " ")
    .replace("&amp;", "&")
    .replace(Regex("\\s+"), " ")
    .trim()

/** Procura código de verificação perto de palavras-chave; cai para um número de 6 dígitos isolado. */
private fun extractCode(text: String): String? {
    if (text.isBlank()) return null
    val contextual = Regex(
        "(?i)(?:c[oó]digo|code|otp|verifica\\w*|pin|token)\\D{0,16}(\\d{4,8})\\b"
    ).find(text)
    if (contextual != null) return contextual.groupValues[1]
    return Regex("(?<!\\d)(\\d{6})(?!\\d)").find(text)?.groupValues?.get(1)
}

private fun isoShort(iso: String): String = runCatching {
    Instant.parse(iso).toEpochMilli().formatShortDateTime()
}.getOrElse { iso.take(16).replace('T', ' ') }
