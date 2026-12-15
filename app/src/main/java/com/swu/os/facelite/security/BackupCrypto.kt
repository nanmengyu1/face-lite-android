package com.swu.os.facelite.security

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    const val MIN_PASSPHRASE_LENGTH = 6

    data class EncryptedPayload(
        val saltHex: String,
        val ivHex: String,
        val ciphertextHex: String,
    )

    fun encrypt(plainText: String, passphrase: String): EncryptedPayload {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "Backup passphrase is too short"
        }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(passphrase, salt), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            saltHex = salt.toHex(),
            ivHex = iv.toHex(),
            ciphertextHex = encrypted.toHex(),
        )
    }

    fun decrypt(payload: EncryptedPayload, passphrase: String): String {
        val salt = payload.saltHex.hexToBytes()
        val iv = payload.ivHex.hexToBytes()
        require(salt.size == SALT_BYTES && iv.size == IV_BYTES) {
            "Invalid backup encryption metadata"
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(passphrase, salt), GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(payload.ciphertextHex.hexToBytes())
        return String(plain, Charsets.UTF_8)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(
            passphrase.toCharArray(),
            salt,
            PBKDF2_ITERATIONS,
            KEY_BITS,
        )
        val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
            .generateSecret(spec)
            .encoded
        return SecretKeySpec(derived, "AES")
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray {
        require(length % 2 == 0) { "Invalid hex payload" }
        return ByteArray(length / 2) { index ->
            substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val PBKDF2_ITERATIONS = 120_000
}
