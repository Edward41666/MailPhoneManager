package com.mailphonemanager.app.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.GeneralSecurityException

class BackupCipherTest {
    @Test
    fun roundTripRecoversPlaintext() {
        val plain = "conteúdo do backup — números, notas e contas".toByteArray(Charsets.UTF_8)
        val pass = "senha-forte-123".toCharArray()
        val encrypted = BackupCipher.encrypt(plain, pass)
        assertFalse(encrypted.contentEquals(plain))
        assertArrayEquals("MPMBK1".toByteArray(Charsets.US_ASCII), encrypted.copyOfRange(0, 6))
        assertArrayEquals(plain, BackupCipher.decrypt(encrypted, pass))
    }

    @Test
    fun wrongPasswordFails() {
        val encrypted = BackupCipher.encrypt("segredo".toByteArray(), "senha-correta".toCharArray())
        assertThrows(GeneralSecurityException::class.java) {
            BackupCipher.decrypt(encrypted, "senha-errada".toCharArray())
        }
    }

    @Test
    fun tamperedCiphertextFails() {
        val encrypted = BackupCipher.encrypt("segredo".toByteArray(), "senha-correta".toCharArray())
        encrypted[encrypted.size - 1] = (encrypted[encrypted.size - 1].toInt() xor 0x01).toByte()
        assertThrows(GeneralSecurityException::class.java) {
            BackupCipher.decrypt(encrypted, "senha-correta".toCharArray())
        }
    }

    @Test
    fun rejectsForeignFormat() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupCipher.decrypt("nao-e-backup".toByteArray(), "x".toCharArray())
        }
    }
}
