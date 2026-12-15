package com.swu.os.facelite.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCryptoTest {
    @Test
    fun roundTripRestoresPlaintext() {
        val plaintext = """{"accounts":[{"name":"测试用户","phone":"13800138000"}]}"""
        val encrypted = BackupCrypto.encrypt(plaintext, "backup-pass-123")

        assertEquals(plaintext, BackupCrypto.decrypt(encrypted, "backup-pass-123"))
        assertFalse(encrypted.ciphertextHex.contains("测试用户"))
    }

    @Test
    fun wrongPassphraseFailsAuthentication() {
        val encrypted = BackupCrypto.encrypt("sensitive payload", "correct-pass")

        assertThrows(Exception::class.java) {
            BackupCrypto.decrypt(encrypted, "wrong-pass")
        }
    }

    @Test
    fun shortPassphraseIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.encrypt("payload", "12345")
        }
    }
}
