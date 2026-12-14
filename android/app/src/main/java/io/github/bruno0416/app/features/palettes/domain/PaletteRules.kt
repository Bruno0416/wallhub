package io.github.bruno0416.app.features.palettes.domain

import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS

/** Longest palette name the form accepts once trimmed. The engine stays the authority (`InvalidInput`). */
const val PALETTE_NAME_MAX: Int = 80

/** Why a palette cannot be saved or changed. */
enum class PaletteError { EmptyName, NameTooLong, NoColours, TooManyColours, Invalid, Duplicate, NotFound, Failed }

/** Checks a palette locally before asking the engine; null when it can be sent. */
fun validatePalette(name: String, colours: List<Int>): PaletteError? = when {
    name.trim().isEmpty() -> PaletteError.EmptyName
    name.trim().length > PALETTE_NAME_MAX -> PaletteError.NameTooLong
    colours.isEmpty() -> PaletteError.NoColours
    colours.size > MAX_PALETTE_COLORS -> PaletteError.TooManyColours
    else -> null
}

/** The message shown for an engine error of a palette save or delete. */
fun ErrorKind.toPaletteError(): PaletteError = when (this) {
    ErrorKind.InvalidInput -> PaletteError.Invalid
    ErrorKind.AlreadyExists -> PaletteError.Duplicate
    ErrorKind.NotFound -> PaletteError.NotFound
    else -> PaletteError.Failed
}
