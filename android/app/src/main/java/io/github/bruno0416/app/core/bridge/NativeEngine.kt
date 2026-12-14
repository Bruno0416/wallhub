package io.github.bruno0416.app.core.bridge

/**
 * The four blocking JNI entry points exported by `libengine_jni.so` (ADR-0024).
 *
 * Every function exchanges JSON strings. [nativeCall] and [nativeNextEvent] block the calling
 * thread: call them from `Dispatchers.IO` only (see [NativeEngineClient]).
 */
interface NativeBridge {
    /** Idempotent. Takes an `EngineConfig` JSON, returns an envelope holding `CoreInfo`. */
    fun nativeInit(configJson: String): String

    /** Runs [method] with a JSON object payload and returns the envelope. */
    fun nativeCall(requestId: Long, method: String, payloadJson: String): String

    /** Aborts the in-flight call with [requestId]; that call returns a `Cancelled` envelope. */
    fun nativeCancel(requestId: Long)

    /** Next engine event as JSON, or null when [timeoutMs] elapsed without one. */
    fun nativeNextEvent(timeoutMs: Long): String?
}

/** JNI binding. Loading the library happens on first use of this object, never in unit tests. */
object NativeEngine : NativeBridge {
    init {
        System.loadLibrary("engine_jni")
    }

    external override fun nativeInit(configJson: String): String

    external override fun nativeCall(requestId: Long, method: String, payloadJson: String): String

    external override fun nativeCancel(requestId: Long)

    external override fun nativeNextEvent(timeoutMs: Long): String?
}
