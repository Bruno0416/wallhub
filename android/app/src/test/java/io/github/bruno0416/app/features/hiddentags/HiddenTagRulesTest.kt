package io.github.bruno0416.app.features.hiddentags

import io.github.bruno0416.app.core.hiddentags.HIDDEN_TAG_MAX_CHARS
import io.github.bruno0416.app.core.hiddentags.HiddenTagError
import io.github.bruno0416.app.core.hiddentags.normalizeTag
import io.github.bruno0416.app.core.hiddentags.validateHiddenTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The local rules mirror the engine's `domain::tags::{normalize, validate}`. */
class HiddenTagRulesTest {
    @Test
    fun `normalising trims, collapses whitespace and lowercases`() {
        assertEquals("night sky", normalizeTag("  Night \t\n SKY "))
    }

    @Test
    fun `no-break and ideographic spaces are whitespace, as in the engine`() {
        assertEquals("night sky", normalizeTag(" Night 　Sky "))
        assertEquals("a b", normalizeTag("a\u0085b"))
        assertEquals(HiddenTagError.Empty, validateHiddenTag(" 　 "))
    }

    @Test
    fun `information separators are not whitespace and stay invalid`() {
        // Rust split_whitespace keeps U+001C..U+001F (not White_Space), then refuses them as controls.
        assertEquals(HiddenTagError.Invalid, validateHiddenTag("a\u001Cb"))
    }

    @Test
    fun `length counts characters, not UTF-16 units`() {
        val emoji = "🌅" // one character, two UTF-16 units
        assertNull(validateHiddenTag(emoji.repeat(HIDDEN_TAG_MAX_CHARS)))
        assertEquals(HiddenTagError.TooLong, validateHiddenTag(emoji.repeat(HIDDEN_TAG_MAX_CHARS + 1)))
        assertNull(validateHiddenTag("a".repeat(HIDDEN_TAG_MAX_CHARS)))
        assertEquals(HiddenTagError.TooLong, validateHiddenTag("a".repeat(HIDDEN_TAG_MAX_CHARS + 1)))
    }

    @Test
    fun `names starting with a search operator are refused`() {
        for (bad in listOf("-", "@", "+", "--", "@@", "-anime", "@artist", "+ tag", "  -x")) {
            assertEquals(bad, HiddenTagError.LeadingOperator, validateHiddenTag(bad))
        }
        assertNull(validateHiddenTag("c++"))
        assertNull(validateHiddenTag("e-mail"))
    }

    @Test
    fun `quotes and control characters are invalid`() {
        assertEquals(HiddenTagError.Invalid, validateHiddenTag("say \"hi\""))
        assertEquals(HiddenTagError.Invalid, validateHiddenTag("a\u0000b"))
        assertNull(validateHiddenTag("forêt"))
    }
}
