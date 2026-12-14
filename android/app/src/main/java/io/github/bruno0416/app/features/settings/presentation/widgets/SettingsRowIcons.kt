package io.github.bruno0416.app.features.settings.presentation.widgets

import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.fluent.icons.IconPair

/**
 * Leading icons of the Settings rows and their sub-screens, one place so the filled-first policy
 * can be checked (every pair must have a real filled glyph). The shared row draws `.filled`.
 */
object SettingsRowIcons {
    // Appearance
    val Theme: IconPair = AppIcons.Theme
    val Grid: IconPair = AppIcons.Grid
    val Language: IconPair = AppIcons.Language
    val DeviceColours: IconPair = AppIcons.Colour
    val Amoled: IconPair = AppIcons.Dark

    // Search & discovery
    val DefaultOrientation: IconPair = AppIcons.Portrait
    val RememberSearches: IconPair = AppIcons.History
    val ClearHistory: IconPair = AppIcons.ClearHistory

    // Providers (no third-party logos: a generic provider glyph)
    val Provider: IconPair = AppIcons.Provider

    // Downloads
    val Duplicates: IconPair = AppIcons.Duplicates
    val SaveExplanation: IconPair = AppIcons.Info

    // Storage & privacy
    val Storage: IconPair = AppIcons.Storage
    val ClearCache: IconPair = AppIcons.ClearCache
    val Privacy: IconPair = AppIcons.Privacy
    val Origin: IconPair = AppIcons.Provider

    // About
    val About: IconPair = AppIcons.Info
    val ProviderWebsite: IconPair = AppIcons.OpenSource
    val Licences: IconPair = AppIcons.Licences
    val AboutHiddenTags: IconPair = AppIcons.Tag
    val HiddenTags: IconPair = AppIcons.Hide

    /** Every pair above, for the filled-variant check. */
    val all: List<IconPair> = listOf(
        Theme, Grid, Language, DeviceColours, Amoled, DefaultOrientation, RememberSearches, ClearHistory, Provider,
        Duplicates, SaveExplanation, Storage, ClearCache, Privacy, Origin, About, ProviderWebsite, Licences,
        AboutHiddenTags, HiddenTags,
    )
}
