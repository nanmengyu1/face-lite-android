package com.swu.os.facelite.runtime

data class Week7Profile(
    val id: String,
    val variant: EdgeFaceModelVariant,
    val policy: BackpressurePolicy,
    val threads: Int,
    val queueCapacity: Int,
    val maxInFlight: Int,
) {
    val label: String
        get() = "$id · ${variant.name} · ${policy.name} · ${threads}线程"
}

object Week7Profiles {
    val all: List<Week7Profile> = listOf(
        Week7Profile("B0", EdgeFaceModelVariant.FP32, BackpressurePolicy.BOUNDED_QUEUE, 2, 2, 2),
        Week7Profile("M1", EdgeFaceModelVariant.FP16, BackpressurePolicy.BOUNDED_QUEUE, 2, 2, 2),
        Week7Profile("S1", EdgeFaceModelVariant.FP32, BackpressurePolicy.LATEST_ONLY, 2, 2, 1),
        Week7Profile("C1", EdgeFaceModelVariant.FP16, BackpressurePolicy.LATEST_ONLY, 2, 2, 1),
        Week7Profile("A1", EdgeFaceModelVariant.FP16, BackpressurePolicy.ADAPTIVE, 2, 2, 1),
        Week7Profile("T1", EdgeFaceModelVariant.FP32, BackpressurePolicy.LATEST_ONLY, 1, 2, 1),
        Week7Profile("T2", EdgeFaceModelVariant.FP32, BackpressurePolicy.LATEST_ONLY, 2, 2, 1),
        Week7Profile("T4", EdgeFaceModelVariant.FP32, BackpressurePolicy.LATEST_ONLY, 4, 2, 1),
    )

    fun byId(id: String): Week7Profile? = all.firstOrNull { it.id.equals(id, ignoreCase = true) }
}

fun RuntimeSettings.withProfile(profile: Week7Profile): RuntimeSettings = copy(
    threadCount = profile.threads,
    queueCapacity = profile.queueCapacity,
    maxInFlight = profile.maxInFlight,
    edgeFaceVariant = profile.variant,
    backpressurePolicy = profile.policy,
)
