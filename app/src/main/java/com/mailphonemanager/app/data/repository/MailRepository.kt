package com.mailphonemanager.app.data.repository

import android.text.Html
import com.google.gson.Gson
import com.mailphonemanager.app.core.MailFolder
import com.mailphonemanager.app.core.MimeBuilder
import com.mailphonemanager.app.core.NeedsAuthException
import com.mailphonemanager.app.core.OutgoingAttachment
import com.mailphonemanager.app.core.OutgoingMail
import com.mailphonemanager.app.core.safeIo
import com.mailphonemanager.app.core.userMessage
import com.mailphonemanager.app.data.database.AppDatabase
import com.mailphonemanager.app.data.database.MailAccountEntity
import com.mailphonemanager.app.data.database.MailMessageEntity
import com.mailphonemanager.app.data.prefs.SettingsStore
import com.mailphonemanager.app.mail.GmailMapper
import com.mailphonemanager.app.network.GmailApi
import com.mailphonemanager.app.network.GmailDraft
import com.mailphonemanager.app.network.GmailDraftSendRequest
import com.mailphonemanager.app.network.GmailMessage
import com.mailphonemanager.app.network.GmailModifyRequest
import com.mailphonemanager.app.network.GmailSendRequest
import com.mailphonemanager.app.notifications.NotificationHelper
import com.mailphonemanager.app.security.TokenInfo
import com.mailphonemanager.app.security.TokenVault
import kotlinx.coroutines.flow.Flow
import retrofit2.HttpException

class MailRepository(
    private val db: AppDatabase,
    private val tokenVault: TokenVault,
    private val gmailApi: GmailApi,
    private val notifier: NotificationHelper,
    private val settingsStore: SettingsStore,
    private val gson: Gson
) {
    private val accountDao = db.mailAccountDao()
    private val messageDao = db.mailMessageDao()

    val accounts: Flow<List<MailAccountEntity>> = accountDao.observeAll()
    val messages: Flow<List<MailMessageEntity>> = messageDao.observeAll()

    data class SyncOutcome(val account: String, val newMessages: Int = 0, val needsReauth: Boolean = false, val error: String? = null)

    data class DraftSaveResult(val draftId: String, val messageId: String? = null)

    data class DraftContent(
        val draftId: String,
        val messageId: String? = null,
        val threadId: String? = null,
        val to: String = "",
        val cc: String = "",
        val subject: String = "",
        val body: String = ""
    )

    suspend fun getAccount(email: String): MailAccountEntity? = accountDao.get(email)
    suspend fun removeAccount(email: String) {
        messageDao.deleteForAccount(email)
        accountDao.delete(email)
        tokenVault.remove(email)
    }

    fun hasValidToken(email: String): Boolean = tokenVault.hasValid(email)
    fun storeToken(email: String, accessToken: String) {
        tokenVault.put(email, TokenInfo(accessToken, System.currentTimeMillis() + TOKEN_TTL_MS, ""))
    }

    private fun authFor(email: String): String {
        val info = tokenVault.get(email)
        if (info == null || info.isExpired()) throw NeedsAuthException()
        return "Bearer ${info.accessToken}"
    }

    suspend fun syncAll(notify: Boolean): List<SyncOutcome> = accountDao.getAll().map { syncAccount(it.email, notify) }

    suspend fun syncAccount(email: String, notify: Boolean = true): SyncOutcome {
        val account = accountDao.get(email) ?: return SyncOutcome(email, error = "Conta não encontrada.")
        val token = tokenVault.get(email)?.takeUnless { it.isExpired() } ?: return SyncOutcome(email, needsReauth = true)
        val auth = "Bearer ${token.accessToken}"
        return try {
            val before = messageDao.getForAccount(email).associateBy { it.id }
            val previousSync = account.lastSyncAt ?: account.addedAt
            val fetches = LinkedHashMap<MailFolder, FolderFetch>()
            for (folder in MailFolder.entries) fetches[folder] = fetchFolderIds(auth, folder)
            val allRemote = fetches.values.flatMap { it.ids }.toSet()

            var newInboxCount = 0
            var newestSubject = ""
            var newestDate = 0L
            for (id in allRemote) {
                if (id in before) continue
                val remote = try {
                    gmailApi.getMessage(auth, id, "metadata", METADATA_HEADERS)
                } catch (e: HttpException) {
                    if (e.code() == 404) continue else throw e
                }
                if (remote.id.isBlank()) continue
                val entity = GmailMapper.toEntity(email, remote, null, gson)
                messageDao.upsert(entity)
                val inInbox = id in fetches.getValue(MailFolder.INBOX).ids
                if (inInbox && entity.internalDate > previousSync && "UNREAD" in entity.labels) {
                    newInboxCount++
                    if (entity.internalDate >= newestDate) {
                        newestDate = entity.internalDate
                        newestSubject = entity.subject
                    }
                }
            }

            // Reconcilia mensagens locais cuja pasta não confere mais com o servidor.
            for (existing in messageDao.getForAccount(email)) {
                val stale = MailFolder.entries.any { folder ->
                    val fetch = fetches.getValue(folder)
                    !fetch.truncated && folder.matches(existing.labels) && existing.id !in fetch.ids
                }
                if (stale) {
                    try {
                        val remote = gmailApi.getMessage(auth, existing.id, "metadata", METADATA_HEADERS)
                        messageDao.upsert(GmailMapper.toEntity(email, remote, existing, gson))
                    } catch (e: HttpException) {
                        if (e.code() == 404) messageDao.delete(existing.id) else throw e
                    }
                }
            }

            // Mapeia draftId (id do recurso Draft) para o id da mensagem.
            val draftList = runCatching { gmailApi.listDrafts(auth, 50).drafts.orEmpty() }.getOrDefault(emptyList())
            val draftMap = HashMap<String, String>()
            for (draft in draftList) {
                val messageId = draft.message?.id ?: continue
                val draftId = draft.id ?: continue
                draftMap[messageId] = draftId
                messageDao.updateDraftId(messageId, draftId)
            }
            for (existing in messageDao.getForAccount(email)) {
                if (existing.draftId != null && existing.id !in draftMap && "DRAFT" !in existing.labels) {
                    messageDao.updateDraftId(existing.id, null)
                }
            }

            accountDao.updateSync(email, System.currentTimeMillis(), null)
            if (notify && newInboxCount > 0 && settingsStore.settings.value.notificationsEnabled) {
                notifier.notifyNewMail(email, newInboxCount, newestSubject)
            }
            SyncOutcome(email, newMessages = newInboxCount)
        } catch (e: Exception) {
            when {
                e is NeedsAuthException || (e is HttpException && e.code() == 401) -> {
                    accountDao.updateSync(email, System.currentTimeMillis(), "Sessão expirada. Reconecte a conta.")
                    SyncOutcome(email, needsReauth = true, error = "Sessão expirada. Reconecte a conta.")
                }
                else -> {
                    val msg = e.userMessage()
                    accountDao.updateSync(email, System.currentTimeMillis(), msg)
                    SyncOutcome(email, error = msg)
                }
            }
        }
    }

    private data class FolderFetch(val ids: Set<String>, val truncated: Boolean)

    private suspend fun fetchFolderIds(auth: String, folder: MailFolder): FolderFetch {
        val max = PAGE_LIMIT
        val response = when (folder) {
            MailFolder.INBOX -> gmailApi.listMessages(auth, labelIds = "INBOX", maxResults = max)
            MailFolder.SENT -> gmailApi.listMessages(auth, labelIds = "SENT", maxResults = max)
            MailFolder.DRAFTS -> gmailApi.listMessages(auth, labelIds = "DRAFT", maxResults = max)
            MailFolder.SPAM -> gmailApi.listMessages(auth, labelIds = "SPAM", maxResults = max, includeSpamTrash = true)
            MailFolder.TRASH -> gmailApi.listMessages(auth, labelIds = "TRASH", maxResults = max, includeSpamTrash = true)
            MailFolder.ARCHIVED -> gmailApi.listMessages(auth, q = "-in:inbox -in:sent -in:drafts -in:spam -in:trash", maxResults = max)
        }
        val ids = response.messages?.map { it.id }?.toSet() ?: emptySet()
        return FolderFetch(ids, ids.size >= max)
    }

    suspend fun fetchMessageBody(messageId: String): Result<MailMessageEntity> = safeIo {
        val existing = messageDao.get(messageId) ?: throw IllegalStateException("Mensagem não encontrada no cache local.")
        if (existing.bodyFetched) return@safeIo existing
        val auth = authFor(existing.accountEmail)
        val remote = gmailApi.getMessage(auth, messageId, "full", null)
        val (text, html) = GmailMapper.extractBodies(remote.payload)
        val attachments = GmailMapper.collectAttachments(remote.payload)
        val updated = existing.copy(
            labels = remote.labelIds ?: existing.labels,
            snippet = GmailMapper.decodeSnippet(remote.snippet).ifBlank { existing.snippet },
            bodyText = text,
            bodyHtml = html,
            bodyFetched = true,
            hasAttachments = attachments.isNotEmpty(),
            attachmentsJson = if (attachments.isEmpty()) null else gson.toJson(attachments),
            messageIdHeader = GmailMapper.header(remote.payload, "Message-ID").takeIf { it.isNotBlank() } ?: existing.messageIdHeader,
            referencesHeader = GmailMapper.header(remote.payload, "References").takeIf { it.isNotBlank() } ?: existing.referencesHeader
        )
        messageDao.upsert(updated)
        updated
    }

    suspend fun fetchDraftContent(accountEmail: String, draftId: String): Result<DraftContent> = safeIo {
        val auth = authFor(accountEmail)
        val draft = gmailApi.getDraft(auth, draftId, "full")
        val message = draft.message ?: throw IllegalStateException("Rascunho vazio.")
        val (text, html) = GmailMapper.extractBodies(message.payload)
        DraftContent(
            draftId = draftId,
            messageId = message.id.takeIf { it.isNotBlank() },
            threadId = message.threadId,
            to = GmailMapper.header(message.payload, "To"),
            cc = GmailMapper.header(message.payload, "Cc"),
            subject = GmailMapper.header(message.payload, "Subject"),
            body = text ?: html?.let { GmailMapper.htmlToPlain(it) }.orEmpty()
        )
    }

    suspend fun setRead(message: MailMessageEntity, read: Boolean): Result<MailMessageEntity> = modifyLabels(
        message,
        add = if (read) emptyList() else listOf("UNREAD"),
        remove = if (read) listOf("UNREAD") else emptyList()
    )

    suspend fun archive(message: MailMessageEntity): Result<MailMessageEntity> = modifyLabels(message, emptyList(), listOf("INBOX"))
    suspend fun unarchive(message: MailMessageEntity): Result<MailMessageEntity> = modifyLabels(message, listOf("INBOX"), emptyList())
    suspend fun markSpam(message: MailMessageEntity): Result<MailMessageEntity> = modifyLabels(message, listOf("SPAM"), listOf("INBOX"))
    suspend fun notSpam(message: MailMessageEntity): Result<MailMessageEntity> = modifyLabels(message, listOf("INBOX"), listOf("SPAM"))

    private suspend fun modifyLabels(message: MailMessageEntity, add: List<String>, remove: List<String>): Result<MailMessageEntity> = safeIo {
        val auth = authFor(message.accountEmail)
        val updated = gmailApi.modifyMessage(auth, message.id, GmailModifyRequest(add, remove))
        val labels = updated.labelIds ?: ((message.labels - remove.toSet()) + add).distinct()
        messageDao.updateLabels(message.id, labels)
        message.copy(labels = labels)
    }

    suspend fun trash(message: MailMessageEntity): Result<MailMessageEntity> = safeIo {
        val auth = authFor(message.accountEmail)
        val updated = gmailApi.trashMessage(auth, message.id)
        val labels = updated.labelIds ?: ((message.labels - "INBOX" - "SENT" - "DRAFT" - "SPAM") + "TRASH").distinct()
        messageDao.updateLabels(message.id, labels)
        message.copy(labels = labels)
    }

    suspend fun untrash(message: MailMessageEntity): Result<MailMessageEntity> = safeIo {
        val auth = authFor(message.accountEmail)
        val updated = gmailApi.untrashMessage(auth, message.id)
        val labels = updated.labelIds ?: (message.labels - "TRASH")
        messageDao.updateLabels(message.id, labels)
        message.copy(labels = labels)
    }

    suspend fun deleteForever(message: MailMessageEntity): Result<Unit> = safeIo {
        val auth = authFor(message.accountEmail)
        gmailApi.deleteMessage(auth, message.id)
        messageDao.delete(message.id)
    }

    suspend fun sendMail(
        accountEmail: String,
        accountName: String?,
        to: List<String>,
        cc: List<String>,
        subject: String,
        body: String,
        attachments: List<OutgoingAttachment>,
        inReplyTo: String? = null,
        references: String? = null,
        threadId: String? = null,
        draftId: String? = null
    ): Result<String> = safeIo {
        val auth = authFor(accountEmail)
        val raw = MimeBuilder.buildRaw(
            OutgoingMail(
                fromEmail = accountEmail,
                fromName = accountName,
                to = to,
                cc = cc,
                subject = subject,
                body = body,
                attachments = attachments,
                inReplyTo = inReplyTo,
                references = references
            )
        )
        val sentId = if (draftId != null) {
            val sent = gmailApi.sendDraft(auth, GmailDraftSendRequest(draftId))
            messageDao.deleteByDraftId(draftId)
            sent.id
        } else {
            gmailApi.sendMessage(auth, GmailSendRequest(raw, threadId)).id
        }
        if (sentId.isBlank()) throw IllegalStateException("A API não retornou o id da mensagem enviada.")
        sentId
    }

    suspend fun saveDraft(
        accountEmail: String,
        accountName: String?,
        draftId: String?,
        to: List<String>,
        cc: List<String>,
        subject: String,
        body: String,
        attachments: List<OutgoingAttachment>,
        threadId: String? = null,
        inReplyTo: String? = null,
        references: String? = null
    ): Result<DraftSaveResult> = safeIo {
        val auth = authFor(accountEmail)
        val raw = MimeBuilder.buildRaw(
            OutgoingMail(
                fromEmail = accountEmail,
                fromName = accountName,
                to = to.ifEmpty { listOf("(destinatário não informado)") },
                cc = cc,
                subject = subject,
                body = body,
                attachments = attachments,
                inReplyTo = inReplyTo,
                references = references
            )
        )
        val saved = if (draftId != null) {
            gmailApi.updateDraft(auth, draftId, GmailDraft(id = draftId, message = GmailMessage(raw = raw, threadId = threadId)))
        } else {
            gmailApi.createDraft(auth, GmailDraft(message = GmailMessage(raw = raw, threadId = threadId)))
        }
        val newDraftId = saved.id?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("A API não retornou o id do rascunho.")
        val message = saved.message
        val messageId = message?.id?.takeIf { it.isNotBlank() }
        if (message != null && messageId != null) {
            val existing = messageDao.get(messageId)
            val entity = GmailMapper.toEntity(accountEmail, message.copy(id = messageId), existing, gson, draftId = newDraftId)
                .copy(draftId = newDraftId, labels = (existing?.labels ?: listOf("DRAFT")).let { if ("DRAFT" in it) it else it + "DRAFT" })
            messageDao.upsert(entity)
        }
        DraftSaveResult(newDraftId, messageId)
    }

    suspend fun deleteDraft(accountEmail: String, draftId: String): Result<Unit> = safeIo {
        val auth = authFor(accountEmail)
        gmailApi.deleteDraft(auth, draftId)
        messageDao.deleteByDraftId(draftId)
    }

    suspend fun clearMailCache() {
        messageDao.clearAll()
    }

    companion object {
        private const val PAGE_LIMIT = 50
        private const val TOKEN_TTL_MS = 55 * 60 * 1000L
        private val METADATA_HEADERS = listOf("From", "To", "Cc", "Subject", "Date", "Message-ID", "References")
    }
}
