package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.bridge.BridgeJson
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.bridge.FakeEngineClient
import io.github.bruno0416.app.core.model.DuplicatePolicy
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.core.model.ThemePreference
import io.github.bruno0416.app.features.settings.data.EnginePreferencesRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EnginePreferencesRepositoryTest {
    private val client = FakeEngineClient()

    private fun repo(stored: Preferences = Preferences()): EnginePreferencesRepository {
        client.respond("get_preferences", BridgeJson.encodeToJsonElement(Preferences.serializer(), stored))
        client.respond("set_preferences", JsonNull)
        return EnginePreferencesRepository { EngineApi(client) }
    }

    private fun saved(): JsonObject = client.payloadsOf("set_preferences").last()["preferences"]!!.jsonObject

    @Test
    fun loadPublishesTheStoredPreferencesAndMarksThemLoaded() = runTest {
        val repo = repo(Preferences(theme = ThemePreference.Dark, dynamicColor = true, locale = "es"))
        assertFalse(repo.loaded.value)
        repo.load()
        assertTrue(repo.loaded.value)
        assertEquals(ThemePreference.Dark, repo.preferences.value.theme)
        assertTrue(repo.preferences.value.dynamicColor)
        assertEquals("es", repo.preferences.value.locale)
    }

    @Test
    fun everyPreferenceIsPublishedAtOnceAndPersistedUnderItsEngineField() = runTest {
        val repo = repo()
        repo.update { it.copy(theme = ThemePreference.Light) }
        assertEquals("Light", saved()["theme"]!!.jsonPrimitive.content)
        repo.update { it.copy(dynamicColor = true) }
        assertTrue(saved()["dynamic_color"]!!.jsonPrimitive.boolean)
        repo.update { it.copy(locale = "es") }
        assertEquals("es", saved()["locale"]!!.jsonPrimitive.content)
        repo.update { it.copy(density = GridDensity.Compact) }
        assertEquals("Compact", saved()["density"]!!.jsonPrimitive.content)
        repo.update { it.copy(searchHistoryEnabled = false) }
        assertFalse(saved()["search_history_enabled"]!!.jsonPrimitive.boolean)
        repo.update { it.copy(duplicatePolicy = DuplicatePolicy.KeepBoth) }
        assertEquals("KeepBoth", saved()["duplicate_policy"]!!.jsonPrimitive.content)
        // The last call carries all earlier changes: nothing is lost between updates.
        val last = repo.preferences.value
        assertEquals(ThemePreference.Light, last.theme)
        assertTrue(last.dynamicColor && last.locale == "es" && !last.searchHistoryEnabled)
    }

    @Test
    fun unchangedValuesAreNotWritten() = runTest {
        val repo = repo()
        repo.update { it }
        assertTrue(client.payloadsOf("set_preferences").isEmpty())
    }

    @Test
    fun aFailedSaveRestoresThePreviousValueAndRethrows() = runTest {
        val repo = repo()
        client.fail("set_preferences", ErrorKind.DatabaseFailure)
        try {
            repo.update { it.copy(theme = ThemePreference.Dark) }
            fail("expected BridgeException")
        } catch (e: BridgeException) {
            assertEquals(ErrorKind.DatabaseFailure, e.kind)
        }
        assertEquals(ThemePreference.System, repo.preferences.value.theme)
    }
}
