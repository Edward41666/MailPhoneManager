package com.mailphonemanager.app.mail

import android.text.Html
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mailphonemanager.app.core.MimeDecoder
import com.mailphonemanager.app.data.database.MailMessageEntity
import com.mailphonemanager.app.network.GmailMessage
import com.mailphonemanager.app.network.GmailPayload
import java.util.Base64

data class AttachmentInfo(
    val name: String = "",
    val mimeType: String = "application/octet-stream",
    val size: Long = 0L,
    val attachmentId: String? = null,
    val partId: String? = null
)

object GmailMapper {
    private val attachmentListType = object : TypeToken<List<AttachmentInfo>>() {}.type

    fun header(payload: GmailPayload?, name: String): String =
        MimeDecoder.decodeHeader(payload?.headers?.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value.orEmpty())

    fun toEntity(accountEmail: String, message: GmailMessage, existing: MailMessageEntity?, gson: Gson, draftId: String? = null): MailMessageEntity {
        val payload = message.payload
        val attachments = collectAttachments(payload)
        return MailMessageEntity(
            id = message.id,
            accountEmail = accountEmail,
            threadId = message.threadId ?: existing?.threadId,
            draftId = draftId ?: existing?.draftId,
            labels = message.labelIds ?: existing?.labels ?: emptyList(),
            from = header(payload, "From").ifBlank { existing?.from.orEmpty() },
            to = header(payload, "To").ifBlank { existing?.to.orEmpty() },
            cc = header(payload, "Cc").takeIf { it.isNotBlank() } ?: existing?.cc,
            subject = header(payload, "Subject").ifBlank { existing?.subject ?: "(sem assunto)" },
            snippet = decodeSnippet(message.snippet).ifBlank { existing?.snippet.orEmpty() },
            internalDate = message.internalDate?.toLongOrNull() ?: existing?.internalDate ?: System.currentTimeMillis(),
            sizeEstimate = message.sizeEstimate ?: existing?.sizeEstimate ?: 0L,
            hasAttachments = attachments.isNotEmpty(),
            attachmentsJson = if (attachments.isEmpty()) null else gson.toJson(attachments),
            bodyText = existing?.bodyText,
            bodyHtml = existing?.bodyHtml,
            bodyFetched = existing?.bodyFetched ?: false,
            messageIdHeader = header(payload, "Message-ID").takeIf { it.isNotBlank() } ?: existing?.messageIdHeader,
            referencesHeader = header(payload, "References").takeIf { it.isNotBlank() } ?: existing?.referencesHeader,
            syncedAt = System.currentTimeMillis()
        )
    }

    fun decodeSnippet(snippet: String?): String {
        if (snippet.isNullOrBlank()) return ""
        return runCatching { Html.fromHtml(snippet, Html.FROM_HTML_MODE_LEGACY).toString() }.getOrDefault(snippet).trim()
    }

    fun collectAttachments(payload: GmailPayload?): List<AttachmentInfo> {
        val out = ArrayList<AttachmentInfo>()
        fun visit(part: GmailPayload?) {
            if (part == null) return
            if (!part.filename.isNullOrBlank()) {
                out.add(AttachmentInfo(
                    name = part.filename,
                    mimeType = part.mimeType ?: "application/octet-stream",
                    size = part.body?.size?.toLong() ?: 0L,
                    attachmentId = part.body?.attachmentId,
                    partId = part.partId
                ))
            }
            part.parts?.forEach(::visit)
        }
        visit(payload)
        return out
    }

    fun attachmentsFromJson(json: String?, gson: Gson): List<AttachmentInfo> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { gson.fromJson<List<AttachmentInfo>>(json, attachmentListType) }.getOrDefault(emptyList())
    }

    fun extractBodies(payload: GmailPayload?): Pair<String?, String?> {
        var text: String? = null
        var html: String? = null
        fun walk(part: GmailPayload?) {
            if (part == null) return
            val data = part.body?.data
            if (part.filename.isNullOrBlank() && data != null) {
                when (part.mimeType) {
                    "text/plain" -> if (text == null) text = decodeBase64Url(data)
                    "text/html" -> if (html == null) html = decodeBase64Url(data)
                }
            }
            part.parts?.forEach(::walk)
        }
        walk(payload)
        return text to html
    }

    fun htmlToPlain(html: String): String = runCatching {
        Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\n{3,}"), "\n\n").trim()
    }.getOrDefault(html)

    fun decodeBase64Url(data: String): String = runCatching {
        String(Base64.getUrlDecoder().decode(data), Charsets.UTF_8)
    }.getOrNull() ?: runCatching {
        String(Base64.getDecoder().decode(data), Charsets.UTF_8)
    }.getOrDefault("")
}
