package io.github.bruno0416.app.core.bridge

import io.github.bruno0416.app.core.model.AccountChanged
import io.github.bruno0416.app.core.model.CoreInfo
import io.github.bruno0416.app.core.model.DownloadEvent
import io.github.bruno0416.app.core.model.EngineConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject

/** Download event pulled from the engine (account changes arrive on [EngineClient.accountEvents]). */
typealias EngineEvent = DownloadEvent

/**
 * Suspending access to the Rust engine. Feature data layers use [EngineApi] on top of this;
 * tests use `FakeEngineClient`.
 */
interface EngineClient {
    /**
     * Calls bridge [method] with a payload whose keys are the Rust parameter names and decodes
     * the result with [result]. Coroutine cancellation aborts the call in the engine.
     *
     * @throws BridgeException on an engine error (including `Cancelled`).
     */
    suspend fun <T> call(method: String, payload: JsonObject, result: KSerializer<T>): T

    /** Download events (progress, state changes, ready-to-commit), shared between collectors. */
    val events: Flow<EngineEvent>

    /** Grant changes of account providers (refresh, revocation, connect, disconnect). */
    val accountEvents: Flow<AccountChanged> get() = emptyFlow()

    /** Opens the engine. Idempotent: later calls return the existing core's info. */
    suspend fun init(config: EngineConfig): CoreInfo
}
