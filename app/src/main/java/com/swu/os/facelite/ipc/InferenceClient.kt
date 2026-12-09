package com.swu.os.facelite.ipc

interface InferenceClient : AutoCloseable {
    fun submitFrame(request: FrameRequest, callback: InferenceCallback): Boolean
    fun templateNames(): List<String>
    fun deleteTemplate(name: String): Boolean
    fun statusJson(): String
}
