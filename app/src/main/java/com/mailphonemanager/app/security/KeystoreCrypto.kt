package com.mailphonemanager.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Chave mestre AES-256 no Android Keystore (não exportável). Usada para proteger tokens,
 * credenciais de provedores e PIN. Nunca há chave ou senha em texto puro no app.
 */
class KeystoreCrypto {
    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val ks = keyStore()
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    @Synchronized
    fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        return cipher.iv + cipher.doFinal(plain)
    }

    @Synchronized
    fun decrypt(data: ByteArray): ByteArray {
        require(data.size > IV_LENGTH) { "Dado criptografado inválido" }
        val iv = data.copyOfRange(0, IV_LENGTH)
        val ct = data.copyOfRange(IV_LENGTH, data.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(ct)
    }

    fun encryptString(plain: String): String =
        Base64.getEncoder().encodeToString(encrypt(plain.toByteArray(Charsets.UTF_8)))

    fun decryptString(encoded: String): String? = runCatching {
        String(decrypt(Base64.getDecoder().decode(encoded)), Charsets.UTF_8)
    }.getOrNull()

    /** Inutiliza todos os dados cifrados pela chave (usado no logout total). */
    fun wipeKey() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "mpm_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LENGTH = 12
        private const val TAG_BITS = 128
    }
}
