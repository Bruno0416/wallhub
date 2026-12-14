package io.github.bruno0416.app.core.bridge

import io.github.bruno0416.app.core.model.AccountChanged
import io.github.bruno0416.app.core.model.AccountEvent
import io.github.bruno0416.app.core.model.CoreInfo
import io.github.bruno0416.app.core.model.DownloadEvent
import io.github.bruno0416.app.core.model.EngineConfig
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject

/**
 * [EngineClient] over the JNI [NativeBridge].
 *
 * Threading: blocking native calls run on [io]; the engine itself runs them on its own runtime,
 * so a slow call never blocks other calls. Each call gets a unique request id; cancelling the
 * calling coroutine calls `nativeCancel(id)`, which makes the blocked native call return.
 *
 * @param scope owns the shared event loop (application scope).
 */
class NativeEngineClient(
    private val native: NativeBridge = NativeEngine,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope,
    private val eventPollMs: Long = 500,
) : EngineClient {
    private val nextId = AtomicLong(0)

    override suspend fun <T> call(method: String, payload: JsonObject, result: KSerializer<T>): T {
        val id = nextId.incrementAndGet()
        val payloadJson = payload.toString()
        val raw = coroutineScope {
            val work = async(io) { native.nativeCall(id, method, payloadJson) }
            try {
                work.await()
            } catch (e: CancellationException) {
                native.nativeCancel(id)
                throw e
            }
        }
        return Envelope.decode(raw, result)
    }

    override suspend fun init(config: EngineConfig): CoreInfo {
        val json = BridgeJson.encodeToString(EngineConfig.serializer(), config)
        val raw = withContext(io) { native.nativeInit(json) }
        return Envelope.decode(raw, CoreInfo.serializer())
    }

    /**
     * One long-lived loop pulls `nativeNextEvent(eventPollMs)` while at least one collector is
     * subscribed; events stay queued in the engine (bounded) while nobody listens.
     */
    private val rawEvents: Flow<String> = flow {
        while (true) {
            currentCoroutineContext().ensureActive()
            val raw = native.nativeNextEvent(eventPollMs) ?: continue
            emit(raw)
        }
    }.flowOn(io).shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000), replay = 0)

    override val events: Flow<DownloadEvent> = rawEvents.mapNotNull { raw ->
        if (raw.startsWith(ACCOUNT_EVENT_PREFIX)) null else decodeOrNull(DownloadEvent.serializer(), raw)
    }

    override val accountEvents: Flow<AccountChanged> = rawEvents.mapNotNull { raw ->
        if (raw.startsWith(ACCOUNT_EVENT_PREFIX)) decodeOrNull(AccountEvent.serializer(), raw)?.accountChanged else null
    }

    private fun <T> decodeOrNull(serializer: KSerializer<T>, raw: String): T? = try {
        BridgeJson.decodeFromString(serializer, raw)
    } catch (_: Exception) {
        null
    }

    private companion object {
        /** Account events are serialised as `{"account_changed": {...}}` (compact JSON). */
        const val ACCOUNT_EVENT_PREFIX = "{\"account_changed\""
    }
}
