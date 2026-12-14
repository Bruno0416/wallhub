package io.github.bruno0416.app.core.bridge

import io.github.bruno0416.app.core.model.DownloadEvent
import io.github.bruno0416.app.core.model.DownloadEventKind
import io.github.bruno0416.app.core.model.EngineConfig
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class NativeEngineClientTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun tearDown() = scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()

    private fun client(native: NativeBridge) =
        NativeEngineClient(native, Dispatchers.IO, scope, eventPollMs = 20)

    @Test
    fun callSendsMethodPayloadAndUniqueIds() = runBlocking {
        val native = FakeNativeBridge { _, _, _ -> """{"ok":7}""" }
        val c = client(native)
        val payload = buildJsonObject { put("feed_id", 3) }
        assertEquals(7, c.call("feed_close", payload, Int.serializer()))
        assertEquals(7, c.call("feed_close", payload, Int.serializer()))
        val calls = native.calls.toList()
        assertEquals(listOf("feed_close", "feed_close"), calls.map { it.second })
        assertEquals("""{"feed_id":3}""", calls[0].third)
        assertEquals(2, calls.map { it.first }.toSet().size)
    }

    @Test
    fun engineErrorsBecomeBridgeExceptions() = runBlocking {
        val native = FakeNativeBridge { _, _, _ -> """{"err":{"kind":"Offline","retry_after_ms":null}}""" }
        val e = runCatching { client(native).call("x", JsonObject(emptyMap()), Int.serializer()) }
            .exceptionOrNull() as BridgeException
        assertEquals(ErrorKind.Offline, e.kind)
    }

    @Test
    fun coroutineCancellationCallsNativeCancelAndReturns() = runBlocking {
        lateinit var native: FakeNativeBridge
        native = FakeNativeBridge { id, _, _ -> native.blockUntilCancelled(id) }
        val c = client(native)
        val job = async(Dispatchers.Default) { c.call("feed_next_page", JsonObject(emptyMap()), Int.serializer()) }
        withTimeout(5_000) { while (native.calls.isEmpty()) delay(5) }
        val id = native.calls.first().first
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals(listOf(id), native.cancelled.toList())
    }

    @Test
    fun initEncodesTheConfigAndDecodesCoreInfo() = runBlocking {
        val native = FakeNativeBridge()
        val info = client(native).init(EngineConfig("/data", "/cache", "app/1 (Android)"))
        assertEquals(1, info.schemaVersion)
        assertEquals(
            """{"data_dir":"/data","cache_dir":"/cache","user_agent":"app/1 (Android)","debug_base_urls":{},"deviantart":{"client_id":"","licence_gate_open":false,"redirect_uri":"","account_testing":false}}""",
            native.inits.single(),
        )
        native.initResponse = """{"err":{"kind":"StorageFailure","retry_after_ms":null}}"""
        val e = assertThrows(BridgeException::class.java) {
            runBlocking { client(native).init(EngineConfig("/d", "/c", "u")) }
        }
        assertEquals(ErrorKind.StorageFailure, e.kind)
    }

    @Test
    fun eventsAreDecodedFromTheNativeQueueAndSkipGarbage() = runBlocking {
        val native = FakeNativeBridge()
        native.events += "garbage"
        native.events += """{"kind":"Progress","download_id":7,"bytes_done":10,"bytes_total":20,"record":null,"commit":null}"""
        val event = withTimeout(5_000) { client(native).events.first() }
        assertEquals(DownloadEvent(DownloadEventKind.Progress, 7, 10, 20), event)
    }

    @Test
    fun typedApiBuildsSnakeCasePayloads() = runBlocking {
        val native = FakeNativeBridge { _, method, _ ->
            when (method) {
                "get_preferences" ->
                    BridgeJson.encodeToString(Preferences.serializer(), Preferences()).let { """{"ok":$it}""" }
                "history_list" -> """{"ok":[]}"""
                else -> """{"ok":null}"""
            }
        }
        val api = EngineApi(client(native))
        assertEquals(Preferences(), api.getPreferences())
        api.setCredential("wallhaven", null)
        assertEquals(emptyList<Any>(), api.historyList("wallhaven", 5))
        val byMethod = native.calls.associate { it.second to it.third }
        assertEquals("""{}""", byMethod["get_preferences"])
        assertEquals("""{"provider_id":"wallhaven","secret":null}""", byMethod["set_credential"])
        assertEquals("""{"provider_id":"wallhaven","limit":5}""", byMethod["history_list"])
    }
}
