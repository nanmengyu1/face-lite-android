package com.swu.os.facelite.recognition

data class IdentityMatch(
    val name: String,
    val similarity: Float,
)

object IdentityMatcher {
    fun cosine(left: FloatArray, right: FloatArray): Float {
        require(left.size == right.size) { "Embedding dimensions differ" }
        var dot = 0f
        var leftNorm = 0f
        var rightNorm = 0f
        for (index in left.indices) {
            dot += left[index] * right[index]
            leftNorm += left[index] * left[index]
            rightNorm += right[index] * right[index]
        }
        val denominator = kotlin.math.sqrt(leftNorm * rightNorm)
        return if (denominator <= 1e-12f) 0f else dot / denominator
    }

    fun match(
        embedding: FloatArray,
        templates: Map<String, FloatArray>,
        threshold: Float,
    ): IdentityMatch? {
        return templates
            .map { (name, template) -> IdentityMatch(name, cosine(embedding, template)) }
            .sortedByDescending { it.similarity }
            .firstOrNull { it.similarity >= threshold }
    }

    fun match(
        embedding: FloatArray,
        templates: List<StoredEmbedding>,
        threshold: Float,
    ): IdentityMatch? {
        return templates
            .map { template ->
                IdentityMatch(template.name, cosine(embedding, template.embedding))
            }
            .sortedByDescending { it.similarity }
            .firstOrNull { it.similarity >= threshold }
    }
}
