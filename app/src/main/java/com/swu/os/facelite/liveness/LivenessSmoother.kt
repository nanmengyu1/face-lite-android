package com.swu.os.facelite.liveness

class LivenessSmoother(
    private val windowSize: Int = 5,
    private val requiredRealFrames: Int = 3,
) {
    private val window = ArrayDeque<Boolean>()

    fun add(isReal: Boolean): Boolean {
        window.addLast(isReal)
        while (window.size > windowSize) window.removeFirst()
        return window.count { it } >= requiredRealFrames
    }

    fun reset() {
        window.clear()
    }
}
