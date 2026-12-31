package com.mailphonemanager.app.ui.mail

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.core.MailFolder
import com.mailphonemanager.app.core.formatDateTime
import com.mailphonemanager.app.data.database.MailAccountEntity
import com.mailphonemanager.app.data.database.MailMessageEntity
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.mail.AttachmentInfo
import com.mailphonemanager.app.mail.GmailMapper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MailUiState(
    val loading: Boolean = true,
    val accounts: List<MailAccountEntity> = emptyList(),
    val selectedAccount: String? = null,
    val folder: MailFolder = MailFolder.INBOX,
    val query: String = "",
    val messages: List<MailMessageEntity> = emptyList(),
    val syncing: Boolean = false
)

private data class MailFilters(val account: String?, val folder: MailFolder, val query: String, val syncing: Boolean)

class MailViewModel(private val container: AppContainer) : ViewModel() {
    private val selectedAccount = MutableStateFlow<String?>(null)
    private val folder = MutableStateFlow(MailFolder.INBOX)
    private val query = MutableStateFlow("")
    private val syncing = MutableStateFlow(false)

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    private val filters = combine(selectedAccount, folder, query, syncing) { account, selectedFolder, q, isSyncing ->
        MailFilters(account, selectedFolder, q, isSyncing)
    }

    val uiState: StateFlow<MailUiState> = combine(
        container.mailRepository.accounts,
        container.mailRepository.messages,
        filters
    ) { accounts, messages, f ->
        val account = f.account?.takeIf { email -> accounts.any { it.email == email } }
        val filtered = messages.asSequence()
            .filter { account == null || it.accountEmail == account }
            .filter { f.folder.matches(it.labels) }
            .filter { matches(it, f.query) }
            .sortedByDescending { it.internalDate }
            .toList()
        MailUiState(
            loading = false,
            accounts = accounts,
            selectedAccount = account,
            folder = f.folder,
            query = f.query,
            messages = filtered,
            syncing = f.syncing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MailUiState())

    fun selectAccount(email: String?) { selectedAccount.value = email }
    fun selectFolder(value: MailFolder) { folder.value = value }
    fun setQuery(value: String) { query.value = value }

    private fun matches(message: MailMessageEntity, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        return message.subject.contains(q, true) || message.from.contains(q, true) ||
            message.to.contains(q, true) || message.snippet.contains(q, true) ||
            message.bodyText?.contains(q, true) == true || message.accountEmail.contains(q, true)
    }

    fun refresh() {
        if (syncing.value) return
        viewModelScope.launch {
            syncing.value = true
            val outcomes = container.mailRepository.syncAll(notify = false)
            syncing.value = false
            val needsReauth = outcomes.count { it.needsReauth }
            val errors = outcomes.mapNotNull { it.error }.distinct()
            when {
                needsReauth > 0 -> _events.tryEmit(AppEvent.Message("$needsReauth conta(s) com sessão expirada. Reconecte em Contas."))
                errors.isNotEmpty() -> _events.tryEmit(AppEvent.Message(errors.first()))
                else -> _events.tryEmit(AppEvent.Message("Mensagens atualizadas."))
            }
        }
    }

    fun onTokenReceived(accessToken: String) {
        viewModelScope.launch {
            container.authManager.registerAccount(accessToken)
                .onSuccess { account ->
                    selectedAccount.value = account.email
                    _events.tryEmit(AppEvent.Message("Conta conectada: ${account.email}"))
                    container.appScope.launch { container.mailRepository.syncAccount(account.email, false) }
                }
                .onFailure { _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao conectar a conta.")) }
        }
    }
}

class AccountsViewModel(private val container: AppContainer) : ViewModel() {
    val accounts: StateFlow<List<MailAccountEntity>> = container.mailRepository.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    fun onTokenReceived(accessToken: String) {
        viewModelScope.launch {
            _busy.value = true
            container.authManager.registerAccount(accessToken)
                .onSuccess { account ->
                    _events.tryEmit(AppEvent.Message("Conta conectada: ${account.email}"))
                    container.appScope.launch { container.mailRepository.syncAccount(account.email, false) }
                    container.syncScheduler.syncNow()
                }
                .onFailure { _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao conectar a conta.")) }
            _busy.value = false
        }
    }

    fun remove(email: String) {
        viewModelScope.launch {
            container.mailRepository.removeAccount(email)
            _events.tryEmit(AppEvent.Message("Conta removida: $email"))
        }
    }

    fun sync(email: String) {
        container.appScope.launch {
            val outcome = container.mailRepository.syncAccount(email, false)
            _events.tryEmit(AppEvent.Message(outcome.error ?: "Conta sincronizada."))
        }
    }
}

data class MessageDetailUiState(
    val message: MailMessageEntity? = null,
    val loading: Boolean = true,
    val loadingBody: Boolean = false,
    val bodyError: String? = null,
    val attachments: List<AttachmentInfo> = emptyList()
)

class MessageDetailViewModel(
    private val container: AppContainer,
    private val gson: Gson,
    private val messageId: String
) : ViewModel() {
    private val loadingBody = MutableStateFlow(false)
    private val bodyError = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    val uiState: StateFlow<MessageDetailUiState> = combine(
        container.mailRepository.messages.map { list -> list.firstOrNull { it.id == messageId } },
        loadingBody,
        bodyError
    ) { message, loading, error ->
        MessageDetailUiState(
            message = message,
            loading = false,
            loadingBody = loading,
            bodyError = error,
            attachments = GmailMapper.attachmentsFromJson(message?.attachmentsJson, gson)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MessageDetailUiState())

    init {
        loadBodyIfNeeded()
    }

    private fun loadBodyIfNeeded() {
        viewModelScope.launch {
            val current = container.database.mailMessageDao().get(messageId) ?: return@launch
            if (current.bodyFetched) return@launch
            loadingBody.value = true
            bodyError.value = null
            container.mailRepository.fetchMessageBody(messageId).onFailure { bodyError.value = it.message }
            loadingBody.value = false
        }
    }

    fun retryBody() = loadBodyIfNeeded()

    private fun act(successText: String, closeAfter: Boolean = false, block: suspend () -> Result<*>) {
        viewModelScope.launch {
            block()
                .onSuccess {
                    if (closeAfter) _events.tryEmit(AppEvent.Close) else _events.tryEmit(AppEvent.Message(successText))
                }
                .onFailure { _events.tryEmit(AppEvent.Message(it.message ?: "Falha na operação.")) }
        }
    }

    private fun current(): MailMessageEntity? = uiState.value.message

    fun toggleRead() {
        val m = current() ?: return
        val isRead = "UNREAD" !in m.labels
        act(if (isRead) "Marcada como não lida." else "Marcada como lida.") {
            container.mailRepository.setRead(m, !isRead)
        }
    }

    fun toggleArchive() {
        val m = current() ?: return
        if ("INBOX" in m.labels) {
            act("Mensagem arquivada.") { container.mailRepository.archive(m) }
        } else {
            act("Mensagem movida para a caixa de entrada.") { container.mailRepository.unarchive(m) }
        }
    }

    fun toggleSpam() {
        val m = current() ?: return
        if ("SPAM" in m.labels) {
            act("Mensagem marcada como não spam.") { container.mailRepository.notSpam(m) }
        } else {
            act("Mensagem marcada como spam.") { container.mailRepository.markSpam(m) }
        }
    }

    fun trash() {
        val m = current() ?: return
        act("Mensagem movida para a lixeira.") { container.mailRepository.trash(m) }
    }

    fun restoreFromTrash() {
        val m = current() ?: return
        act("Mensagem restaurada.") { container.mailRepository.untrash(m) }
    }

    fun deleteForever() {
        val m = current() ?: return
        act("Mensagem excluída definitivamente.", closeAfter = true) { container.mailRepository.deleteForever(m) }
    }

    fun saveToVault() {
        val m = current() ?: return
        viewModelScope.launch {
            val body = m.bodyText ?: m.bodyHtml?.let { GmailMapper.htmlToPlain(it) } ?: m.snippet
            val content = buildString {
                appendLine("De: ${m.from}")
                appendLine("Para: ${m.to}")
                if (!m.cc.isNullOrBlank()) appendLine("Cc: ${m.cc}")
                appendLine("Data: ${m.internalDate.formatDateTime()}")
                appendLine("Conta: ${m.accountEmail}")
                appendLine()
                append(body)
            }
            val id = container.vaultRepository.save(
                com.mailphonemanager.app.data.database.VaultItemEntity(
                    type = com.mailphonemanager.app.data.database.VaultType.EMAIL,
                    title = m.subject,
                    content = content,
                    category = "E-mails salvos"
                )
            )
            _events.tryEmit(AppEvent.Message(if (id > 0) "E-mail salvo no cofre." else "Não foi possível salvar no cofre."))
        }
    }
}

data class ComposeUiState(
    val account: String = "",
    val accountName: String? = null,
    val to: String = "",
    val cc: String = "",
    val showCc: Boolean = false,
    val subject: String = "",
    val body: String = "",
    val attachments: List<com.mailphonemanager.app.core.OutgoingAttachment> = emptyList(),
    val draftId: String? = null,
    val threadId: String? = null,
    val inReplyTo: String? = null,
    val references: String? = null,
    val sending: Boolean = false,
    val savingDraft: Boolean = false,
    val loading: Boolean = true,
    val initialized: Boolean = false,
    val mode: String = "new"
)

class ComposeViewModel(
    private val container: AppContainer,
    private val accountEmail: String,
    private val mode: String,
    private val draftIdArg: String?,
    private val sourceMessageId: String?
) : ViewModel() {
    private val _state = MutableStateFlow(ComposeUiState(account = accountEmail, draftId = draftIdArg, mode = mode))
    val state: StateFlow<ComposeUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch { initialize() }
    }

    private suspend fun initialize() {
        val account = container.mailRepository.getAccount(accountEmail)
        _state.update { it.copy(accountName = account?.displayName) }
        if (draftIdArg != null) {
            container.mailRepository.fetchDraftContent(accountEmail, draftIdArg)
                .onSuccess { draft ->
                    _state.update {
                        it.copy(
                            to = draft.to, cc = draft.cc, showCc = draft.cc.isNotBlank(), subject = draft.subject,
                            body = draft.body, threadId = draft.threadId, loading = false, initialized = true
                        )
                    }
                }
                .onFailure {
                    _events.tryEmit(AppEvent.Message(it.message ?: "Não foi possível carregar o rascunho."))
                    _state.update { s -> s.copy(loading = false, initialized = true) }
                }
            return
        }
        if (sourceMessageId != null && (mode == "reply" || mode == "forward")) {
            val source = container.mailRepository.fetchMessageBody(sourceMessageId).getOrNull()
                ?: container.database.mailMessageDao().get(sourceMessageId)
            if (source != null) {
                val sourceBody = source.bodyText ?: source.bodyHtml?.let { GmailMapper.htmlToPlain(it) } ?: source.snippet
                if (mode == "reply") {
                    val replySubject = if (source.subject.startsWith("Re:", ignoreCase = true)) source.subject else "Re: ${source.subject}"
                    val quote = sourceBody.lines().joinToString("\n") { if (it.isBlank()) ">" else "> $it" }
                    _state.update {
                        it.copy(
                            to = source.from,
                            subject = replySubject,
                            body = "\n\nEm ${source.internalDate.formatDateTime()}, ${source.from} escreveu:\n$quote",
                            threadId = source.threadId,
                            inReplyTo = source.messageIdHeader,
                            references = listOfNotNull(source.referencesHeader, source.messageIdHeader).filter { r -> r.isNotBlank() }.joinToString(" ").takeIf { r -> r.isNotBlank() }
                        )
                    }
                } else {
                    val fwdSubject = if (source.subject.startsWith("Fwd:", true) || source.subject.startsWith("Fw:", true)) source.subject else "Fwd: ${source.subject}"
                    val fwdHeader = "---------- Mensagem encaminhada ----------\nDe: ${source.from}\nData: ${source.internalDate.formatDateTime()}\nPara: ${source.to}\n" +
                        (if (!source.cc.isNullOrBlank()) "Cc: ${source.cc}\n" else "") +
                        "Assunto: ${source.subject}\n\n"
                    _state.update { it.copy(subject = fwdSubject, body = "\n\n$fwdHeader$sourceBody") }
                }
            } else {
                _events.tryEmit(AppEvent.Message("Mensagem original não encontrada."))
            }
        }
        _state.update { it.copy(loading = false, initialized = true) }
    }

    fun setTo(v: String) = _state.update { it.copy(to = v) }
    fun setCc(v: String) = _state.update { it.copy(cc = v) }
    fun setShowCc(v: Boolean) = _state.update { it.copy(showCc = v) }
    fun setSubject(v: String) = _state.update { it.copy(subject = v) }
    fun setBody(v: String) = _state.update { it.copy(body = v) }

    fun addAttachment(name: String, mimeType: String, bytes: ByteArray) {
        val current = _state.value
        val total = current.attachments.sumOf { it.bytes.size.toLong() } + bytes.size
        if (total > MAX_ATTACHMENT_TOTAL) {
            _events.tryEmit(AppEvent.Message("Anexos limitados a ${MAX_ATTACHMENT_TOTAL / (1024 * 1024)} MB no total."))
            return
        }
        _state.update { it.copy(attachments = it.attachments + com.mailphonemanager.app.core.OutgoingAttachment(name, mimeType, bytes)) }
    }

    fun removeAttachment(index: Int) =
        _state.update { it.copy(attachments = it.attachments.filterIndexed { i, _ -> i != index }) }

    private fun parseAddresses(input: String): List<String> =
        input.split(",", ";").map { it.trim() }.filter { it.isNotEmpty() && it.contains("@") }

    fun send() {
        val s = _state.value
        if (s.sending || s.savingDraft) return
        val toList = parseAddresses(s.to)
        if (toList.isEmpty()) {
            _events.tryEmit(AppEvent.Message("Informe ao menos um destinatário válido."))
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(sending = true) }
            val result = container.mailRepository.sendMail(
                accountEmail = s.account,
                accountName = s.accountName,
                to = toList,
                cc = parseAddresses(s.cc),
                subject = s.subject,
                body = s.body,
                attachments = s.attachments,
                inReplyTo = s.inReplyTo,
                references = s.references,
                threadId = s.threadId,
                draftId = s.draftId
            )
            result.onSuccess {
                _events.tryEmit(AppEvent.Message("E-mail enviado."))
                _events.tryEmit(AppEvent.Close)
                container.appScope.launch { container.mailRepository.syncAccount(s.account, false) }
            }.onFailure {
                _state.update { s0 -> s0.copy(sending = false) }
                _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao enviar e-mail."))
            }
        }
    }

    fun saveDraft(closeAfter: Boolean) {
        val s = _state.value
        if (s.sending || s.savingDraft) return
        viewModelScope.launch {
            _state.update { it.copy(savingDraft = true) }
            container.mailRepository.saveDraft(
                accountEmail = s.account,
                accountName = s.accountName,
                draftId = s.draftId,
                to = parseAddresses(s.to),
                cc = parseAddresses(s.cc),
                subject = s.subject,
                body = s.body,
                attachments = s.attachments,
                threadId = s.threadId,
                inReplyTo = s.inReplyTo,
                references = s.references
            ).onSuccess { saved ->
                _state.update { it.copy(draftId = saved.draftId, savingDraft = false, mode = "draft") }
                _events.tryEmit(AppEvent.Message("Rascunho salvo."))
                if (closeAfter) _events.tryEmit(AppEvent.Close)
            }.onFailure {
                _state.update { s0 -> s0.copy(savingDraft = false) }
                _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao salvar rascunho."))
            }
        }
    }

    fun discardDraft() {
        val s = _state.value
        val draftId = s.draftId
        if (draftId == null) {
            _events.tryEmit(AppEvent.Close)
            return
        }
        viewModelScope.launch {
            container.mailRepository.deleteDraft(accountEmail, draftId)
                .onSuccess { _events.tryEmit(AppEvent.Close) }
                .onFailure {
                    _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao descartar rascunho."))
                    _events.tryEmit(AppEvent.Close)
                }
        }
    }

    companion object {
        const val MAX_ATTACHMENT_TOTAL = 20L * 1024 * 1024

        fun readAttachment(context: Context, uri: android.net.Uri): Triple<String, String, ByteArray>? {
            return runCatching {
                val resolver = context.contentResolver
                var name = "anexo"
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) name = c.getString(0) ?: name
                }
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
                Triple(name, mime, bytes)
            }.getOrNull()
        }
    }
}
