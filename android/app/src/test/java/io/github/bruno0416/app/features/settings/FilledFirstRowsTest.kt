package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.shared.components.rowLeadingGlyph
import io.github.bruno0416.app.features.settings.domain.ProviderReadiness
import io.github.bruno0416.app.features.settings.presentation.widgets.SettingsRowIcons
import io.github.bruno0416.app.features.settings.presentation.widgets.icon
import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.fluent.icons.FluentIcons
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Filled-first policy: leading icons inside the tonal circle of a grouped row are filled. */
class FilledFirstRowsTest {
    @Test
    fun theSharedRowDrawsTheFilledSideOfThePair() {
        assertSame(FluentIcons.Filled.DarkTheme, rowLeadingGlyph(AppIcons.Theme))
        assertSame(FluentIcons.Filled.Grid, rowLeadingGlyph(AppIcons.Grid))
        assertSame(FluentIcons.Filled.Globe, rowLeadingGlyph(AppIcons.Provider))
        assertTrue(rowLeadingGlyph(AppIcons.Theme) !== AppIcons.Theme.regular)
    }

    @Test
    fun everySettingsRowIconHasARealFilledVariant() {
        val pairs = SettingsRowIcons.all +
            ProviderReadiness.entries.map { it.icon() } +
            DownloadAuthorization.entries.map { it.icon() }
        pairs.forEach { pair ->
            val filled = rowLeadingGlyph(pair)
            assertTrue(pair.regular.name, filled !== pair.regular)
            assertNotEquals(pair.regular.name, filled.name)
            // Generated names are "Fluent.Filled.<Glyph>": a real filled glyph, not IconPair.same.
            assertTrue(filled.name, filled.name.startsWith("Fluent.Filled."))
        }
    }

    @Test
    fun settingsRowsUseTheExpectedGlyphs() {
        assertSame(FluentIcons.Filled.LocalLanguage, rowLeadingGlyph(SettingsRowIcons.Language))
        assertSame(FluentIcons.Filled.HistoryDismiss, rowLeadingGlyph(SettingsRowIcons.ClearHistory))
        assertSame(FluentIcons.Filled.ImageCopy, rowLeadingGlyph(SettingsRowIcons.Duplicates))
        assertSame(FluentIcons.Filled.LockShield, rowLeadingGlyph(SettingsRowIcons.Privacy))
        assertSame(FluentIcons.Filled.Certificate, rowLeadingGlyph(SettingsRowIcons.Licences))
    }
}
