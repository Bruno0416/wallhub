package io.github.bruno0416.app.features.palettes.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.SavedPalette
import io.github.bruno0416.app.features.palettes.domain.SavedPalettesRepository

/** [SavedPalettesRepository] over the engine bridge. [engine] opens the engine on first use. */
class EngineSavedPalettesRepository(
    private val engine: suspend () -> EngineApi,
) : SavedPalettesRepository {
    override suspend fun list(): List<SavedPalette> = engine().savedPalettesList()

    override suspend fun save(id: Long?, name: String, colours: List<Int>): SavedPalette =
        engine().savedPaletteSave(id, name, colours)

    override suspend fun delete(id: Long) = engine().savedPaletteDelete(id)
}
