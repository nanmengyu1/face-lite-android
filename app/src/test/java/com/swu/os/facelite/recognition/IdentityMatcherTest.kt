package com.swu.os.facelite.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IdentityMatcherTest {
    @Test
    fun matchesHighestCosineTemplate() {
        val embedding = floatArrayOf(1f, 0f, 0f)
        val result = IdentityMatcher.match(
            embedding,
            mapOf(
                "same" to floatArrayOf(0.98f, 0.1f, 0f),
                "different" to floatArrayOf(0f, 1f, 0f),
            ),
            threshold = 0.8f,
        )
        assertEquals("same", result?.name)
    }

    @Test
    fun rejectsUnknownIdentity() {
        val result = IdentityMatcher.match(
            floatArrayOf(1f, 0f, 0f),
            mapOf("different" to floatArrayOf(0f, 1f, 0f)),
            threshold = 0.45f,
        )
        assertNull(result)
    }
}
