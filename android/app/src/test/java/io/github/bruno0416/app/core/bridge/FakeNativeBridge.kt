package io.github.bruno0416.app.core.bridge

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** In-memory [NativeBridge] so tests never load `libengine_jni.so`. */
class FakeNativeBridge(
    private val onCall: (requestId: Long, method: String, payload: String) -> String = { _, _, _ -> """{"ok":null}""" },
) : NativeBridge {
    val cancelled = ConcurrentLinkedQueue<Long>()
    val calls = ConcurrentLinkedQueue<Triple<Long, String, String>>()
    val inits = ConcurrentLinkedQueue<String>()
    var initResponse = """{"ok":{"schema_version":1,"interrupted_downloads":0}}"""
    val events = LinkedBlockingQueue<String>()

    override fun nativeInit(configJson: String): String {
        inits += configJson
        return initResponse
    }

    override fun nativeCall(requestId: Long, method: String, payloadJson: String): String {
        calls += Triple(requestId, method, payloadJson)
        return onCall(requestId, method, payloadJson)
    }

    override fun nativeCancel(requestId: Long) {
        cancelled += requestId
        released[requestId]?.countDown()
    }

    override fun nativeNextEvent(timeoutMs: Long): String? = events.poll(timeoutMs, TimeUnit.MILLISECONDS)

    private val released = java.util.concurrent.ConcurrentHashMap<Long, CountDownLatch>()

    /** Blocks the native call until `nativeCancel(requestId)` arrives, like the real engine. */
    fun blockUntilCancelled(requestId: Long): String {
        val latch = released.getOrPut(requestId) { CountDownLatch(1) }
        if (cancelled.contains(requestId)) latch.countDown()
        latch.await(10, TimeUnit.SECONDS)
        return """{"err":{"kind":"Cancelled","retry_after_ms":null}}"""
    }
}
