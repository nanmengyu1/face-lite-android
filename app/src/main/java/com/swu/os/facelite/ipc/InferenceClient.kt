package com.swu.os.facelite.ipc

interface InferenceClient : AutoCloseable {
    fun submitFrame(request: FrameRequest, callback: InferenceCallback): Boolean
    fun templateNames(ownerAccountId: String): List<String>
    fun deleteTemplate(ownerAccountId: String, name: String): Boolean
    fun statusJson(): String
}
