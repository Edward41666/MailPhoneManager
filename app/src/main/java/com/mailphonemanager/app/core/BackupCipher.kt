package com.mailphonemanager.app.core

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Formato do arquivo: "MPMBK1" (6 bytes) + salt(16) + iv(12) + ciphertext(AES-256-GCM).
 * Chave derivada com PBKDF2-HMAC-SHA256 (210.000 iterações). Sem segredo embutido no app.
 */
object BackupCipher {
    private val MAGIC = "MPMBK1".toByteArray(Charsets.US_ASCII)
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128

    fun encrypt(plain: ByteArray, passphrase: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also(random::nextBytes)
        val iv = ByteArray(IV_LEN).also(random::nextBytes)
        val key = derive(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(plain)
        key.fill(0)
        return MAGIC + salt + iv + ct
    }

    fun decrypt(data: ByteArray, passphrase: CharArray): ByteArray {
        require(data.size > MAGIC.size + SALT_LEN + IV_LEN + TAG_BITS / 8) { "Arquivo de backup inválido ou incompleto." }
        require(data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) { "Formato de backup não reconhecido." }
        val salt = data.copyOfRange(MAGIC.size, MAGIC.size + SALT_LEN)
        val iv = data.copyOfRange(MAGIC.size + SALT_LEN, MAGIC.size + SALT_LEN + IV_LEN)
        val ct = data.copyOfRange(MAGIC.size + SALT_LEN + IV_LEN, data.size)
        val key = derive(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        val plain = cipher.doFinal(ct)
        key.fill(0)
        return plain
    }

    private fun derive(passphrase: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, ITERATIONS, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun encodeForLog(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
}
