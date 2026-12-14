package io.github.bruno0416.app.core.hiddentags

import io.github.bruno0416.app.core.model.ErrorKind

/** Longest hidden tag the form accepts once normalised, in characters (code points). The engine stays the authority. */
const val HIDDEN_TAG_MAX_CHARS: Int = 64

/** Most hidden tags the engine keeps. */
const val HIDDEN_TAGS_MAX: Int = 200

/** Search operators a hidden tag cannot start with: Wallhaven would read them as operators. */
private val LEADING_OPERATORS = charArrayOf('+', '-', '@')

/** Why a hidden tag cannot be saved. */
enum class HiddenTagError { Empty, TooLong, LeadingOperator, Invalid, Duplicate, Full, NotFound, Failed }

/**
 * Unicode `White_Space`, the set Rust's `split_whitespace` uses: the space separators (Zs, which
 * include U+00A0 and U+3000), line and paragraph separators, and the controls U+0009..U+000D and
 * U+0085. `Character.isWhitespace` alone differs (it skips no-break spaces and adds U+001C..U+001F).
 */
private fun isUnicodeWhitespace(codePoint: Int): Boolean =
    Character.isSpaceChar(codePoint) || codePoint in 0x09..0x0D || codePoint == 0x85

/** Splits [raw] on Unicode whitespace and joins the words with one space (engine `split_whitespace`). */
private fun collapseWhitespace(raw: String): String {
    val words = mutableListOf<String>()
    val word = StringBuilder()
    var i = 0
    while (i < raw.length) {
        val cp = raw.codePointAt(i)
        if (isUnicodeWhitespace(cp)) {
            if (word.isNotEmpty()) words += word.toString().also { word.clear() }
        } else {
            word.appendCodePoint(cp)
        }
        i += Character.charCount(cp)
    }
    if (word.isNotEmpty()) words += word.toString()
    return words.joinToString(" ")
}

/** Matching form of a tag, identical to the engine's: trimmed, single spaces, lowercase. */
fun normalizeTag(raw: String): String = collapseWhitespace(raw).lowercase()

/**
 * Checks a tag locally before asking the engine, with the engine's rules (`domain::tags::validate`)
 * in the same order; null when it can be sent. Length counts characters (code points), not UTF-16
 * units, so an emoji counts once.
 */
fun validateHiddenTag(raw: String): HiddenTagError? {
    val n = normalizeTag(raw)
    return when {
        n.isEmpty() -> HiddenTagError.Empty
        n.codePointCount(0, n.length) > HIDDEN_TAG_MAX_CHARS -> HiddenTagError.TooLong
        n.first() in LEADING_OPERATORS -> HiddenTagError.LeadingOperator
        n.any { it.isISOControl() || it == '"' } -> HiddenTagError.Invalid
        else -> null
    }
}

/** The message shown for an engine error of a hidden-tag change. */
fun ErrorKind.toHiddenTagError(): HiddenTagError = when (this) {
    ErrorKind.InvalidInput -> HiddenTagError.Invalid
    ErrorKind.AlreadyExists -> HiddenTagError.Duplicate
    ErrorKind.NotFound -> HiddenTagError.NotFound
    else -> HiddenTagError.Failed
}
