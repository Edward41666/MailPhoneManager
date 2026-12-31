package com.mailphonemanager.app.core

import java.nio.charset.Charset
import java.util.Base64

/** Decodifica cabeçalhos MIME com encoded-words RFC 2047 (=?charset?B|Q?...?=). */
object MimeDecoder {
    private val encodedWord = Regex("=\\?([^?]+)\\?([BbQq])\\?([^?]*)\\?=")

    fun decodeHeader(value: String): String {
        if (!value.contains("=?")) return value
        return encodedWord.replace(value) { match ->
            val charsetName = match.groupValues[1].substringBefore('*')
            val encoding = match.groupValues[2].uppercase()
            val payload = match.groupValues[3]
            runCatching {
                val charset = Charset.forName(charsetName)
                val bytes = if (encoding == "B") Base64.getDecoder().decode(payload) else decodeQuotedPrintable(payload)
                String(bytes, charset)
            }.getOrDefault(match.value)
        }.replace(Regex("\\?=\\s+=\\?"), "?= =?")
    }

    private fun decodeQuotedPrintable(input: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c == '_' -> { out.write(' '.code); i++ }
                c == '=' && i + 2 < input.length -> {
                    val hex = input.substring(i + 1, i + 3)
                    val value = hex.toIntOrNull(16)
                    if (value != null) { out.write(value); i += 3 } else { out.write(c.code); i++ }
                }
                else -> { out.write(c.code); i++ }
            }
        }
        return out.toByteArray()
    }
}
