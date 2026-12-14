package io.github.bruno0416.app.core.bridge

import io.github.bruno0416.app.core.model.ErrorKind
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** Error returned by the engine: a stable [kind] plus an optional retry hint. No internal text. */
class BridgeException(
    val kind: ErrorKind,
    val retryAfterMs: Long? = null,
) : Exception(kind.name)

/**
 * JSON configuration of the bridge. Lenient on input (a newer engine may add fields); the
 * contract test decodes with a strict instance so unmirrored fields still fail the build.
 */
val BridgeJson: Json = Json {
    encodeDefaults = true
    explicitNulls = true
    ignoreUnknownKeys = true
}

/** Decoder of `{"ok": ...}` / `{"err": {"kind": ..., "retry_after_ms": ...}}` envelopes. */
object Envelope {
    /** Decodes the `ok` value with [serializer] or throws [BridgeException]. */
    fun <T> decode(raw: String, serializer: KSerializer<T>, json: Json = BridgeJson): T {
        val root = try {
            json.parseToJsonElement(raw) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: throw BridgeException(ErrorKind.Unexpected)
        root["err"]?.let { throw errorOf(it) }
        val ok: JsonElement = root["ok"] ?: throw BridgeException(ErrorKind.Unexpected)
        return try {
            json.decodeFromJsonElement(serializer, ok)
        } catch (_: Exception) {
            throw BridgeException(ErrorKind.InvalidResponse)
        }
    }

    private fun errorOf(err: JsonElement): BridgeException {
        val obj = err as? JsonObject ?: return BridgeException(ErrorKind.Unexpected)
        val kind = (obj["kind"] as? JsonPrimitive)?.contentOrNull
            ?.let { name -> ErrorKind.entries.firstOrNull { it.name == name } }
            ?: ErrorKind.Unexpected
        val retry = obj["retry_after_ms"]?.takeIf { it !is JsonNull }
            ?.let { (it as? JsonPrimitive)?.longOrNull }
        return BridgeException(kind, retry)
    }
}
