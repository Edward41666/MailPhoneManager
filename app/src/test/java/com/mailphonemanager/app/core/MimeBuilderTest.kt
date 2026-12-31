package com.mailphonemanager.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class MimeBuilderTest {
    private val mail = OutgoingMail(
        fromEmail = "remetente@exemplo.com",
        fromName = "João Ávila",
        to = listOf("destino@exemplo.com"),
        cc = listOf("copia@exemplo.com"),
        subject = "Olá, mundo",
        body = "Linha 1\nLinha 2 com acentuação: ção"
    )

    @Test
    fun buildsHeadersAndBody() {
        val mime = MimeBuilder.buildMime(mail)
        assertTrue(mime.contains("From: =?UTF-8?B?"))
        assertTrue(mime.contains("<remetente@exemplo.com>"))
        assertTrue(mime.contains("To: destino@exemplo.com"))
        assertTrue(mime.contains("Cc: copia@exemplo.com"))
        assertTrue(mime.contains("Subject: =?UTF-8?B?"))
        assertTrue(mime.contains("MIME-Version: 1.0"))
        assertTrue(mime.contains("Content-Type: text/plain; charset=\"UTF-8\""))
        assertTrue(mime.contains("Content-Transfer-Encoding: base64"))
    }

    @Test
    fun rawMatchesMimeBase64UrlWithoutPadding() {
        val mime = MimeBuilder.buildMime(mail)
        val raw = MimeBuilder.buildRaw(mail)
        assertFalse(raw.contains("="))
        assertFalse(raw.contains("+"))
        assertFalse(raw.contains("/"))
        val decoded = String(Base64.getUrlDecoder().decode(raw), Charsets.UTF_8)
        assertEquals(mime, decoded)
    }

    @Test
    fun attachmentsUseMultipartMixed() {
        val withAttachment = mail.copy(
            attachments = listOf(OutgoingAttachment("nota.txt", "text/plain", "anexo".toByteArray()))
        )
        val mime = MimeBuilder.buildMime(withAttachment)
        assertTrue(mime.contains("multipart/mixed"))
        assertTrue(mime.contains("Content-Disposition: attachment; filename=\"nota.txt\""))
        assertTrue(mime.contains("Content-Type: text/plain; name=\"nota.txt\""))
    }

    @Test
    fun replyHeadersArePreserved() {
        val reply = mail.copy(inReplyTo = "<abc@exemplo.com>", references = "<pai@exemplo.com> <abc@exemplo.com>")
        val mime = MimeBuilder.buildMime(reply)
        assertTrue(mime.contains("In-Reply-To: <abc@exemplo.com>"))
        assertTrue(mime.contains("References: <pai@exemplo.com> <abc@exemplo.com>"))
    }
}
