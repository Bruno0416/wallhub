package io.github.bruno0416.app.features.palettes.domain

import io.github.bruno0416.app.core.model.SavedPalette

/**
 * The user's saved palettes, stored by the engine in SQLite (shared by every provider). Every
 * function throws `BridgeException` on an engine error.
 */
interface SavedPalettesRepository {
    /** Newest first, as the engine orders them. */
    suspend fun list(): List<SavedPalette>

    /**
     * Creates ([id] null) or replaces a palette. Errors: `InvalidInput` (empty or too long name, 0 or
     * more than five colours), `AlreadyExists` (duplicate name), `NotFound` (unknown [id]).
     */
    suspend fun save(id: Long?, name: String, colours: List<Int>): SavedPalette

    suspend fun delete(id: Long)
}
