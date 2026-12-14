package com.swu.os.facelite.account

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {
    @Test
    fun samePasswordAndSaltMatches() {
        val salt = PasswordHasher.newSalt()
        val hash = PasswordHasher.hash("face1234", salt)

        assertTrue(PasswordHasher.verify("face1234", salt, hash))
        assertFalse(PasswordHasher.verify("wrong1234", salt, hash))
    }

    @Test
    fun differentSaltsProduceDifferentHashes() {
        val first = PasswordHasher.hash("face1234", PasswordHasher.newSalt())
        val second = PasswordHasher.hash("face1234", PasswordHasher.newSalt())

        assertNotEquals(first, second)
    }
}
