package io.github.bruno0416.app.shared.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.animateShape
import io.github.bruno0416.motion.rememberMotionRole

/** Ring between the avatar and the edge of its immediate container, in dp. */
private const val RingDp = 4

/** Number of tonal palettes [providerTonalIndex] chooses from. */
private const val TonalPaletteCount = 3

/**
 * Up to two initials of [name]: the first letters of the first two words (spaces and punctuation
 * separate words, so "Example.com" gives "EC"); a single camel-case word gives its first two
 * capitals ("ArtGallery" gives "AG"); any other single word gives its first letter. Blank names
 * give "?". Pure, so it is unit tested.
 */
fun providerInitials(name: String): String {
    val words = name.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return "?"
    if (words.size == 1) {
        val word = words.single()
        val hump = (1 until word.length).firstOrNull { word[it].isUpperCase() && word[it - 1].isLowerCase() }
        return if (hump != null) "${word.first().uppercaseChar()}${word[hump]}" else word.first().uppercase()
    }
    return words.take(2).joinToString("") { it.first().uppercase() }
}

/**
 * Stable palette slot (0 until [TonalPaletteCount]) for an id. Deterministic across runs and devices
 * (no `hashCode` of the platform), so a provider keeps its colour.
 */
fun providerTonalIndex(id: String): Int =
    id.fold(7) { hash, char -> (hash * 31 + char.code) and 0x7FFFFFFF } % TonalPaletteCount

/**
 * Palette slot of the provider at [position] in a list: consecutive rows always differ, so four or
 * more providers stay distinguishable even when their ids hash to the same slot.
 */
fun providerTonalIndexAt(position: Int): Int = Math.floorMod(position, TonalPaletteCount)

private fun ColorScheme.tonalPair(index: Int): Pair<Color, Color> = when (index) {
    0 -> primaryContainer to onPrimaryContainer
    1 -> tertiaryContainer to onTertiaryContainer
    else -> secondaryContainer to onSecondaryContainer
}

/**
 * Monogram avatar of a provider (no third-party logos or insignia: initials only). Generic: it only
 * knows an id, a display name and optionally its palette slot [tonalIndex] (by default derived from
 * the id; lists pass [providerTonalIndexAt] so neighbours never share a colour).
 *
 * Shape rules: when [selected] the avatar is a circle inside a circular container ring (concentric,
 * the container radius is the avatar radius plus the ring); otherwise both are the rounded square
 * of the design system (`Radii.md`) and the ring is transparent. The outer size is constant, so
 * selecting never shifts the layout. Shape and ring colour morph with the Selection motion role:
 * its spatial spring (small overshoot) for the corners, its effects spring (never overshoots) for
 * the colour; under reduced motion the shape snaps and the colour fades briefly.
 */
@Composable
fun ProviderAvatar(
    providerId: String,
    name: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = Dimens.space40,
    tonalIndex: Int = providerTonalIndex(providerId),
) {
    val colors = MaterialTheme.colorScheme
    val (tonal, onTonal) = colors.tonalPair(tonalIndex)
    val spec = rememberMotionRole(MotionRole.Selection)

    val avatarRadius = if (selected) size / 2 else Radii.md
    val avatarShape = animateShape(avatarRadius, MotionRole.Selection)
    val containerShape = animateShape(avatarRadius + RingDp.dp, MotionRole.Selection)
    val ringColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.primary.copy(alpha = 0f),
        animationSpec = spec.effects(),
        label = "ProviderAvatarRing",
    )

    Box(
        modifier = modifier
            .size(size + RingDp.dp * 2)
            .clip(containerShape)
            .background(ringColor),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(avatarShape)
                .background(tonal)
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = providerInitials(name),
                style = MaterialTheme.typography.titleSmall,
                color = onTonal,
                maxLines = 1,
            )
        }
    }
}
