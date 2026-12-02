package com.swu.os.facelite.detection

import kotlin.math.max
import kotlin.math.min

object ScrfdPostProcessor {
    private val strides = intArrayOf(8, 16, 32)
    private const val ANCHORS_PER_LOCATION = 2

    fun decode(
        scores: List<FloatArray>,
        boxes: List<FloatArray>,
        keypoints: List<FloatArray>,
        modelInputSize: Int,
        sourceScale: Float,
        sourceWidth: Int,
        sourceHeight: Int,
        scoreThreshold: Float = 0.5f,
        nmsThreshold: Float = 0.4f,
    ): List<FaceDetection> {
        require(scores.size == strides.size) { "Expected 3 score tensors" }
        require(boxes.size == strides.size) { "Expected 3 bbox tensors" }
        require(keypoints.size == strides.size) { "Expected 3 keypoint tensors" }

        val candidates = ArrayList<FaceDetection>()
        for (level in strides.indices) {
            val stride = strides[level]
            val height = modelInputSize / stride
            val width = modelInputSize / stride
            val anchors = anchorCenters(height, width, stride)
            val anchorCount = anchors.size / 2
            val scoreValues = scores[level]
            val boxValues = boxes[level]
            val keypointValues = keypoints[level]
            val boxCount = min(anchorCount, boxValues.size / 4)
            val keypointCount = min(anchorCount, keypointValues.size / 10)

            require(scoreValues.size >= boxCount) {
                "Score tensor for stride $stride is shorter than bbox tensor"
            }

            for (i in 0 until boxCount) {
                val score = scoreValues[i]
                if (score < scoreThreshold) continue

                val anchorX = anchors[i * 2]
                val anchorY = anchors[i * 2 + 1]
                val offset = i * 4
                val distanceScale = stride.toFloat()
                val left = (anchorX - boxValues[offset] * distanceScale) / sourceScale
                val top = (anchorY - boxValues[offset + 1] * distanceScale) / sourceScale
                val right = (anchorX + boxValues[offset + 2] * distanceScale) / sourceScale
                val bottom = (anchorY + boxValues[offset + 3] * distanceScale) / sourceScale

                val landmarkValues = if (i < keypointCount) {
                    FloatArray(10) { point ->
                        val kpOffset = i * 10 + point
                        val anchorCoordinate = if (point % 2 == 0) anchorX else anchorY
                        (
                            anchorCoordinate +
                                keypointValues[kpOffset] * distanceScale
                            ) / sourceScale
                    }
                } else {
                    FloatArray(0)
                }

                candidates += FaceDetection(
                    left = left.coerceIn(0f, sourceWidth.toFloat()),
                    top = top.coerceIn(0f, sourceHeight.toFloat()),
                    right = right.coerceIn(0f, sourceWidth.toFloat()),
                    bottom = bottom.coerceIn(0f, sourceHeight.toFloat()),
                    score = score,
                    landmarks = landmarkValues,
                )
            }
        }

        return nonMaximumSuppression(candidates, nmsThreshold)
    }

    internal fun anchorCenters(height: Int, width: Int, stride: Int): FloatArray {
        val result = FloatArray(height * width * ANCHORS_PER_LOCATION * 2)
        var cursor = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                repeat(ANCHORS_PER_LOCATION) {
                    result[cursor++] = (x * stride).toFloat()
                    result[cursor++] = (y * stride).toFloat()
                }
            }
        }
        return result
    }

    internal fun nonMaximumSuppression(
        detections: List<FaceDetection>,
        threshold: Float,
    ): List<FaceDetection> {
        if (detections.isEmpty()) return emptyList()

        val pending = detections.sortedByDescending { it.score }.toMutableList()
        val kept = ArrayList<FaceDetection>()
        while (pending.isNotEmpty()) {
            val best = pending.removeAt(0)
            kept += best
            pending.removeAll { candidate ->
                intersectionOverUnion(best, candidate) > threshold
            }
        }
        return kept
    }

    internal fun intersectionOverUnion(a: FaceDetection, b: FaceDetection): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        val interWidth = max(0f, interRight - interLeft + 1f)
        val interHeight = max(0f, interBottom - interTop + 1f)
        val intersection = interWidth * interHeight
        val areaA = max(0f, a.right - a.left + 1f) * max(0f, a.bottom - a.top + 1f)
        val areaB = max(0f, b.right - b.left + 1f) * max(0f, b.bottom - b.top + 1f)
        val union = areaA + areaB - intersection
        return if (union <= 0f) 0f else intersection / union
    }
}
