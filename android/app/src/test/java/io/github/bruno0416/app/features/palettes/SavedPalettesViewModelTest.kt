package io.github.bruno0416.app.features.palettes

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.bridge.BridgeJson
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.bridge.FakeEngineClient
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.SavedPalette
import io.github.bruno0416.app.features.palettes.data.EngineSavedPalettesRepository
import io.github.bruno0416.app.features.palettes.domain.PaletteError
import io.github.bruno0416.app.features.palettes.presentation.state.PalettesLoad
import io.github.bruno0416.app.features.palettes.presentation.state.SavedPalettesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The saved-palettes ViewModel over the real [EngineSavedPalettesRepository] and [EngineApi], with
 * a scripted engine ([FakeEngineClient]) that keeps palettes in memory and answers like the Rust
 * core (newest first, `AlreadyExists` for a duplicate name, `NotFound` for an unknown id).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SavedPalettesViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val client = FakeEngineClient()
    private val stored = mutableListOf<SavedPalette>()
    private var nextId = 1L
    private var clock = 100L

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        client.respondWith("saved_palettes_list") {
            BridgeJson.encodeToJsonElement(ListSerializer(SavedPalette.serializer()), stored.sortedByDescending { it.updatedAt })
        }
        client.respondWith("saved_palette_save") { payload ->
            val id = payload["id"]?.jsonPrimitive?.longOrNull
            val name = payload["name"]!!.jsonPrimitive.content
            val colours = payload["colors"]!!.jsonArray.map { it.jsonPrimitive.int }
            if (stored.any { it.name == name && it.id != id }) throw BridgeException(ErrorKind.AlreadyExists)
            val saved = if (id == null) {
                SavedPalette(nextId++, name, colours, clock, clock)
            } else {
                val old = stored.firstOrNull { it.id == id } ?: throw BridgeException(ErrorKind.NotFound)
                stored.remove(old)
                old.copy(name = name, colors = colours, updatedAt = clock)
            }
            clock++
            stored += saved
            BridgeJson.encodeToJsonElement(SavedPalette.serializer(), saved)
        }
        client.respondWith("saved_palette_delete") { payload ->
            val id = payload["id"]!!.jsonPrimitive.content.toLong()
            if (!stored.removeAll { it.id == id }) throw BridgeException(ErrorKind.NotFound)
            JsonNull
        }
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = SavedPalettesViewModel(EngineSavedPalettesRepository { EngineApi(client) })

    private fun seed(name: String, vararg colours: Int) {
        stored += SavedPalette(nextId++, name, colours.toList(), clock, clock)
        clock++
    }

    @Test fun `loads the saved palettes newest first`() {
        seed("Sea", 0x0099CC, 0x333399)
        seed("Sunset", 0xFF9900)
        val s = viewModel().state.value
        assertEquals(PalettesLoad.Ready, s.load)
        assertEquals(listOf("Sunset", "Sea"), s.palettes.map { it.name })
    }

    @Test fun `a failed load is reported and retried`() {
        client.fail("saved_palettes_list", ErrorKind.DatabaseFailure)
        val vm = viewModel()
        assertEquals(PalettesLoad.Failed(ErrorKind.DatabaseFailure), vm.state.value.load)
        client.respondWith("saved_palettes_list") { BridgeJson.encodeToJsonElement(ListSerializer(SavedPalette.serializer()), emptyList()) }
        vm.load()
        assertEquals(PalettesLoad.Ready, vm.state.value.load)
    }

    @Test fun `creating from the current colours saves them under the trimmed name`() {
        val vm = viewModel()
        vm.startCreate(listOf(0x0099CC, 0x0099CC, 0xCC0000))
        assertEquals(listOf(0x0099CC, 0xCC0000), vm.state.value.editor?.colours)
        vm.setName("  Ocean  ")
        vm.saveEditor()
        val s = vm.state.value
        assertNull(s.editor)
        assertEquals(listOf("Ocean"), s.palettes.map { it.name })
        assertEquals(listOf(0x0099CC, 0xCC0000), stored.single().colors)
    }

    @Test fun `an empty name or no colours are rejected locally without calling the engine`() {
        val vm = viewModel()
        vm.startCreate(listOf(0x0099CC))
        vm.setName("   ")
        vm.saveEditor()
        assertEquals(PaletteError.EmptyName, vm.state.value.editor?.error)
        vm.setName("Blue")
        vm.removeColour(0x0099CC)
        vm.saveEditor()
        assertEquals(PaletteError.NoColours, vm.state.value.editor?.error)
        assertTrue(client.payloadsOf("saved_palette_save").isEmpty())
    }

    @Test fun `a duplicate name shows the duplicate error and keeps the form open`() {
        seed("Sea", 0x0099CC)
        val vm = viewModel()
        vm.startCreate(listOf(0xCC0000))
        vm.setName("Sea")
        vm.saveEditor()
        val editor = vm.state.value.editor
        assertNotNull(editor)
        assertEquals(PaletteError.Duplicate, editor?.error)
        assertEquals(false, editor?.saving)
        // Typing again clears the error.
        vm.setName("Sea 2")
        assertNull(vm.state.value.editor?.error)
    }

    @Test fun `engine InvalidInput is shown as an invalid palette`() {
        client.fail("saved_palette_save", ErrorKind.InvalidInput)
        val vm = viewModel()
        vm.startCreate(listOf(0xCC0000))
        vm.setName("Red")
        vm.saveEditor()
        assertEquals(PaletteError.Invalid, vm.state.value.editor?.error)
    }

    @Test fun `editing renames and changes colours in place`() {
        seed("Sea", 0x0099CC)
        seed("Fire", 0xCC0000)
        val vm = viewModel()
        val before = vm.state.value.palettes.map { it.name }
        val sea = vm.state.value.palettes.first { it.name == "Sea" }
        vm.startEdit(sea)
        vm.setName("Deep sea")
        vm.addColour(0x333399)
        vm.saveEditor()
        val s = vm.state.value
        // Edited in place: same position as the engine lists it (newest created first).
        assertEquals(before.map { if (it == "Sea") "Deep sea" else it }, s.palettes.map { it.name })
        assertEquals(listOf(0x0099CC, 0x333399), s.palettes.first { it.name == "Deep sea" }.colors)
        assertEquals(sea.id, client.payloadsOf("saved_palette_save").single()["id"]!!.jsonPrimitive.content.toLong())
    }

    @Test fun `a palette deleted elsewhere reports not found and leaves the list`() {
        seed("Sea", 0x0099CC)
        val vm = viewModel()
        val sea = vm.state.value.palettes.single()
        stored.clear()
        vm.startEdit(sea)
        vm.saveEditor()
        assertEquals(PaletteError.NotFound, vm.state.value.editor?.error)
        assertTrue(vm.state.value.palettes.isEmpty())
    }

    @Test fun `a palette has at most five colours`() {
        val vm = viewModel()
        vm.startCreate(listOf(1, 2, 3, 4, 5, 6))
        assertEquals(5, vm.state.value.editor?.colours?.size)
        vm.addColour(7)
        assertEquals(listOf(1, 2, 3, 4, 5), vm.state.value.editor?.colours)
    }

    @Test fun `delete asks first and removes the palette once confirmed`() {
        seed("Sea", 0x0099CC)
        val vm = viewModel()
        val sea = vm.state.value.palettes.single()
        vm.requestDelete(sea)
        assertEquals(sea, vm.state.value.pendingDelete)
        assertTrue(client.payloadsOf("saved_palette_delete").isEmpty())
        vm.dismissDelete()
        assertEquals(1, vm.state.value.palettes.size)

        vm.requestDelete(sea)
        vm.confirmDelete()
        assertNull(vm.state.value.pendingDelete)
        assertTrue(vm.state.value.palettes.isEmpty())
        assertTrue(stored.isEmpty())
    }

    @Test fun `a failed delete brings the palette back with a message`() {
        seed("Sea", 0x0099CC)
        client.fail("saved_palette_delete", ErrorKind.DatabaseFailure)
        val vm = viewModel()
        vm.requestDelete(vm.state.value.palettes.single())
        vm.confirmDelete()
        assertEquals(PaletteError.Failed, vm.state.value.message)
        assertEquals(listOf("Sea"), vm.state.value.palettes.map { it.name })
        vm.dismissMessage()
        assertNull(vm.state.value.message)
    }
}
