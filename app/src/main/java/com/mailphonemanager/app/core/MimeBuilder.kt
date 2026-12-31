package com.mailphonemanager.app.core

import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID

data class OutgoingAttachment(val name: String, val mimeType: String, val bytes: ByteArray)

data class OutgoingMail(
    val fromEmail: String,
    val fromName: String? = null,
    val to: List<String>,
    val cc: List<String> = emptyList(),
    val subject: String,
    val body: String,
    val attachments: List<OutgoingAttachment> = emptyList(),
    val inReplyTo: String? = null,
    val references: String? = null
)

/** Monta a mensagem RFC 5322 completa e devolve o base64url exigido pelo Gmail API. */
object MimeBuilder {
    private const val CRLF = "\r\n"

    fun buildRaw(mail: OutgoingMail): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(buildMime(mail).toByteArray(StandardCharsets.UTF_8))

    fun buildMime(mail: OutgoingMail): String {
        val out = StringBuilder()
        fun header(name: String, value: String) {
            val clean = value.replace("\r", " ").replace("\n", " ")
            out.append(name).append(": ").append(clean).append(CRLF)
        }
        header("MIME-Version", "1.0")
        val from = if (mail.fromName.isNullOrBlank()) mail.fromEmail
        else "${encodeWord(mail.fromName!!)} <${mail.fromEmail}>"
        header("From", from)
        header("To", mail.to.joinToString(", "))
        if (mail.cc.isNotEmpty()) header("Cc", mail.cc.joinToString(", "))
        header("Subject", encodeWord(mail.subject))
        mail.inReplyTo?.takeIf { it.isNotBlank() }?.let {
            header("In-Reply-To", it)
            header("References", mail.references?.takeIf { r -> r.isNotBlank() } ?: it)
        } ?: mail.references?.takeIf { it.isNotBlank() }?.let { header("References", it) }

        if (mail.attachments.isEmpty()) {
            header("Content-Type", "text/plain; charset=\"UTF-8\"")
            header("Content-Transfer-Encoding", "base64")
            out.append(CRLF).append(base64Lines(mail.body.toByteArray(StandardCharsets.UTF_8)))
        } else {
            val boundary = "mpm-" + UUID.randomUUID().toString().replace("-", "")
            header("Content-Type", "multipart/mixed; boundary=\"$boundary\"")
            out.append(CRLF)
            out.append("--").append(boundary).append(CRLF)
            out.append("Content-Type: text/plain; charset=\"UTF-8\"").append(CRLF)
            out.append("Content-Transfer-Encoding: base64").append(CRLF).append(CRLF)
            out.append(base64Lines(mail.body.toByteArray(StandardCharsets.UTF_8))).append(CRLF)
            for (att in mail.attachments) {
                val name = sanitizeFilename(att.name)
                val mime = att.mimeType.ifBlank { "application/octet-stream" }
                out.append("--").append(boundary).append(CRLF)
                out.append("Content-Type: ").append(mime).append("; name=\"").append(name).append("\"").append(CRLF)
                out.append("Content-Disposition: attachment; filename=\"").append(name).append("\"").append(CRLF)
                out.append("Content-Transfer-Encoding: base64").append(CRLF).append(CRLF)
                out.append(base64Lines(att.bytes)).append(CRLF)
            }
            out.append("--").append(boundary).append("--").append(CRLF)
        }
        return out.toString()
    }

    private fun base64Lines(data: ByteArray): String {
        val encoded = Base64.getEncoder().encodeToString(data)
        val sb = StringBuilder(encoded.length + (encoded.length / 76 + 1) * 2)
        var i = 0
        while (i < encoded.length) {
            val end = minOf(i + 76, encoded.length)
            sb.append(encoded, i, end).append(CRLF)
            i = end
        }
        return sb.toString()
    }

    private fun sanitizeFilename(name: String): String {
        val cleaned = name.replace("\"", "").replace("\r", "").replace("\n", "").ifBlank { "anexo" }
        return cleaned.map { c -> if (c.code in 32..126 && c != '\\') c else '_' }.joinToString("")
    }

    private fun encodeWord(text: String): String {
        val clean = text.replace("\r", " ").replace("\n", " ")
        if (clean.all { it.code in 32..126 } && !clean.contains("=?")) return clean
        val bytes = clean.toByteArray(StandardCharsets.UTF_8)
        val chunks = ArrayList<ByteArray>()
        var start = 0
        var i = 0
        while (i < bytes.size) {
            val first = bytes[i].toInt() and 0xFF
            val len = when {
                first and 0x80 == 0 -> 1
                first and 0xE0 == 0xC0 -> 2
                first and 0xF0 == 0xE0 -> 3
                else -> 4
            }
            if (i - start + len > 39 && i > start) {
                chunks.add(bytes.copyOfRange(start, i))
                start = i
            }
            i += len
        }
        if (start < bytes.size) chunks.add(bytes.copyOfRange(start, bytes.size))
        if (chunks.isEmpty()) return ""
        return chunks.joinToString(" ") { "=?UTF-8?B?" + Base64.getEncoder().encodeToString(it) + "?=" }
    }
}
