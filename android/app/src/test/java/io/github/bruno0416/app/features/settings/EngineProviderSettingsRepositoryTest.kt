package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.core.bridge.BridgeJson
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.bridge.FakeEngineClient
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.platform.SecretStore
import io.github.bruno0416.app.features.settings.data.EngineProviderSettingsRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private class MemorySecrets : SecretStore {
    val map = mutableMapOf<String, String>()
    override suspend fun get(id: String) = map[id]
    override suspend fun set(id: String, secret: String) {
        map[id] = secret
    }

    override suspend fun remove(id: String) {
        map.remove(id)
    }
}

class EngineProviderSettingsRepositoryTest {
    private val client = FakeEngineClient()
    private val secrets = MemorySecrets()
    private val repo = EngineProviderSettingsRepository({ EngineApi(client) }, secrets)

    init {
        client.respond("set_credential", JsonNull)
        client.respond(
            "list_providers",
            BridgeJson.encodeToJsonElement(ListSerializer(ProviderInfo.serializer()), listOf(testProvider())),
        )
    }

    @Test
    fun savingAKeyStoresItSecurelyAndPushesItToTheEngine() = runTest {
        repo.saveKey("wallhaven", "abc")
        assertEquals("abc", secrets.map["wallhaven"])
        val call = client.payloadsOf("set_credential").single()
        assertEquals("wallhaven", call["provider_id"]!!.jsonPrimitive.content)
        assertEquals("abc", call["secret"]!!.jsonPrimitive.content)
    }

    @Test
    fun removingAKeyClearsBothTheStoreAndTheEngine() = runTest {
        repo.saveKey("wallhaven", "abc")
        repo.removeKey("wallhaven")
        assertNull(secrets.map["wallhaven"])
        assertEquals(JsonNull, client.payloadsOf("set_credential").last()["secret"])
    }

    @Test
    fun startupPushesStoredKeysAndSkipsProvidersWithoutOne() = runTest {
        repo.restoreCredentials()
        assertEquals(0, client.payloadsOf("set_credential").size)
        secrets.map["wallhaven"] = "stored"
        repo.restoreCredentials()
        assertEquals("stored", client.payloadsOf("set_credential").single()["secret"]!!.jsonPrimitive.content)
    }

    @Test
    fun validatingDoesNotStoreAnything() = runTest {
        client.respond("validate_credential", kotlinx.serialization.json.JsonPrimitive(true))
        assertEquals(true, repo.validateKey("wallhaven", "abc"))
        assertNull(secrets.map["wallhaven"])
    }
}
