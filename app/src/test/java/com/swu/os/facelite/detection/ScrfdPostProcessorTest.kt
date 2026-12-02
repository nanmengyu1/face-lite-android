package com.swu.os.facelite.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrfdPostProcessorTest {
    @Test
    fun anchorCentersFollowFeatureMapOrder() {
        val anchors = ScrfdPostProcessor.anchorCenters(
            height = 2,
            width = 2,
            stride = 8,
        )

        assertEquals(16, anchors.size)
        assertEquals(0f, anchors[0])
        assertEquals(0f, anchors[1])
        assertEquals(0f, anchors[2])
        assertEquals(0f, anchors[3])
        assertEquals(8f, anchors[4])
        assertEquals(0f, anchors[5])
        assertEquals(0f, anchors[8])
        assertEquals(8f, anchors[9])
    }

    @Test
    fun nmsKeepsHighestScoringOverlappingBox() {
        val high = FaceDetection(10f, 10f, 110f, 110f, 0.95f, FloatArray(10))
        val low = FaceDetection(12f, 12f, 108f, 108f, 0.80f, FloatArray(10))
        val separate = FaceDetection(220f, 220f, 300f, 300f, 0.90f, FloatArray(10))

        val result = ScrfdPostProcessor.nonMaximumSuppression(
            listOf(low, separate, high),
            threshold = 0.4f,
        )

        assertEquals(2, result.size)
        assertEquals(high.score, result[0].score)
        assertTrue(result.any { it === separate })
    }
}
