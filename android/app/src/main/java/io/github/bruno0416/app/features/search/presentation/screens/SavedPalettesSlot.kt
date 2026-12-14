package io.github.bruno0416.app.features.search.presentation.screens

import androidx.compose.runtime.Composable

/**
 * The saved-palettes sheet, supplied by the app shell (the palettes feature) so Search never
 * imports another feature. Null hides the "Saved palettes" entry of the colour section.
 */
fun interface SavedPalettesSlot {
    /**
     * @param currentColours the colours chosen in the form ("Save current colours" uses them).
     * @param multiColour the active provider searches several colours together.
     * @param onApply receives the colours of the palette the user picked.
     */
    @Composable
    fun Sheet(currentColours: List<Int>, multiColour: Boolean, onApply: (List<Int>) -> Unit, onDismiss: () -> Unit)
}
