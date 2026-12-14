package io.github.bruno0416.app.core.bridge

import io.github.bruno0416.app.core.model.CoreInfo
import io.github.bruno0416.app.core.model.EngineConfig
import io.github.bruno0416.app.core.model.ErrorKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import io.github.bruno0416.app.core.model.ProviderInfo

/**
 * Scriptable [EngineClient] for unit tests of data layers and view models.
 *
 * ```
 * val fake = FakeEngineClient()
 * fake.respond("get_preferences", BridgeJson.encodeToJsonElement(Preferences()))
 * fake.fail("feed_next_page", ErrorKind.Offline)
 * fake.respondWith("folder_create") { payload -> ... JsonElement ... }
 * val api = EngineApi(fake)
 * ```
 * Calls without a script fail with [ErrorKind.Unexpected]. Every call is recorded in [calls].
 */
class FakeEngineClient : EngineClient {
    /** One recorded call. */
    data class Call(val method: String, val payload: JsonObject)

    private val handlers = mutableMapOf<String, (JsonObject) -> JsonElement>()
    private val recorded = mutableListOf<Call>()

    /** Calls made so far, in order. */
    val calls: List<Call> get() = synchronized(recorded) { recorded.toList() }

    /** Info returned by [init]. */
    var coreInfo: CoreInfo = CoreInfo(schemaVersion = 1, interruptedDownloads = 0)

    /** Configs passed to [init]. */
    val initConfigs = mutableListOf<EngineConfig>()

    private val eventFlow = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 64)
    override val events: Flow<EngineEvent> = eventFlow

    /** Delivers an event to current collectors of [events]. */
    fun emit(event: EngineEvent) {
        eventFlow.tryEmit(event)
    }

    /** Answers [method] with a fixed `ok` value. */
    fun respond(method: String, value: JsonElement) = respondWith(method) { value }

    /** Answers [method] computed from the payload. */
    fun respondWith(method: String, handler: (JsonObject) -> JsonElement) {
        handlers[method] = handler
    }

    /** Makes [method] fail with a bridge error. */
    fun fail(method: String, kind: ErrorKind, retryAfterMs: Long? = null) {
        handlers[method] = { throw BridgeException(kind, retryAfterMs) }
    }

    /** Scripts `provider_names`: display names of the active and retired providers. */
    fun respondProviderNames(names: Map<String, String>) =
        respond("provider_names", BridgeJson.encodeToJsonElement(MapSerializer(String.serializer(), String.serializer()), names))

    /** Scripts `list_providers`. */
    fun respondProviders(providers: List<ProviderInfo>) =
        respond("list_providers", BridgeJson.encodeToJsonElement(ListSerializer(ProviderInfo.serializer()), providers))

    /** Payloads of the calls to [method]. */
    fun payloadsOf(method: String): List<JsonObject> = calls.filter { it.method == method }.map { it.payload }

    override suspend fun <T> call(method: String, payload: JsonObject, result: KSerializer<T>): T {
        synchronized(recorded) { recorded += Call(method, payload) }
        val handler = handlers[method] ?: throw BridgeException(ErrorKind.Unexpected)
        val value = handler(payload)
        return try {
            BridgeJson.decodeFromJsonElement(result, value)
        } catch (_: Exception) {
            throw BridgeException(ErrorKind.InvalidResponse)
        }
    }

    override suspend fun init(config: EngineConfig): CoreInfo {
        initConfigs += config
        return coreInfo
    }
}
