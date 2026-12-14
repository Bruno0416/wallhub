package io.github.bruno0416.app.shared.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.FullShape
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.pressFeedback
import io.github.bruno0416.motion.rememberMotionSpec

/*
 * One family for every compact pill of the app (the approved detail tag pill is the reference):
 * fully rounded, tonal surface, no border, `labelLarge`, content centred, [Dimens.chipHeight] tall.
 *
 * - Neutral: `surfaceContainerHigh` with `onSurface` content (the detail tag pill).
 * - Selected: `secondaryContainer` with `onSecondaryContainer` content (a check mark on selectable
 *   chips), same outer geometry, the colours crossfade with the motion library's effects tween.
 * - Pressed: the motion library's press scale (a graphics layer: never a relayout of the row).
 *
 * Height: every pill is `heightIn(min = chipHeight)` around a single line of `labelLarge` with the
 * same vertical padding, so pills of one row share top, bottom and centre at any font scale (they
 * all grow together when the text needs more room; text is never clipped). Width follows content.
 * The touch target is at least 48 dp around the visible pill (`minimumInteractiveComponentSize`).
 */

/** Inner vertical padding of every pill: it lets a large font grow all pills by the same amount. */
private val PillVerticalPadding: Dp = Dimens.space4

/** Colours of a pill. */
internal data class PillColours(val container: Color, val content: Color)

/** Neutral or selected colours of a pill from the active scheme (Material You included). */
@Composable
internal fun pillColours(selected: Boolean): PillColours {
    val scheme = MaterialTheme.colorScheme
    return if (selected) {
        PillColours(scheme.secondaryContainer, scheme.onSecondaryContainer)
    } else {
        PillColours(scheme.surfaceContainerHigh, scheme.onSurface)
    }
}

/**
 * The visible pill: a tonal surface of [Dimens.chipHeight] whose colours follow [selected]. The
 * caller adds the interaction (click, selection, menu anchor) through [interaction], applied inside
 * the touch target and after the clip, so the ripple matches the pill; the press scale is the
 * motion library's [pressFeedback].
 *
 * @param startPadding / [endPadding] horizontal padding; chips with an icon or a chevron use less
 *   on that side, so the icon sits optically centred in the rounded end.
 */
@Composable
fun PillSurface(
    selected: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = FullShape,
    enabled: Boolean = true,
    startPadding: Dp = Dimens.space16,
    endPadding: Dp = Dimens.space16,
    interaction: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val target = pillColours(selected)
    val spec = rememberMotionSpec(MotionPreset.Smooth)
    val container by animateColorAsState(target.container, spec.effects(), label = "pillContainer")
    val contentColour by animateColorAsState(target.content, spec.effects(), label = "pillContent")
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .pressFeedback(enabled = enabled && interaction != Modifier)
            .alpha(if (enabled) 1f else DisabledPillAlpha)
            .clip(shape)
            .background(container)
            .then(interaction)
            .heightIn(min = Dimens.chipHeight)
            .padding(start = startPadding, end = endPadding, top = PillVerticalPadding, bottom = PillVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColour) { content() }
    }
}

/** The single-line label of a pill. */
@Composable
fun PillLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** An icon of a pill (18 dp, the Material chip icon size, centred on the label). */
@Composable
fun PillIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(PillIconSize))
}

/**
 * A selectable chip (a filter, a category, one of several choices): a check mark while selected,
 * accessible as a checkbox-like selectable item. Same geometry in both states.
 */
@Composable
fun SelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val showsLeading = selected || leadingIcon != null || leading != null
    PillSurface(
        selected = selected,
        modifier = modifier,
        enabled = enabled,
        startPadding = if (showsLeading) Dimens.space8 else Dimens.space16,
        endPadding = Dimens.space16,
        interaction = Modifier.selectable(
            selected = selected,
            enabled = enabled,
            role = Role.Checkbox,
            interactionSource = source,
            indication = ripple(),
            onClick = onClick,
        ),
    ) {
        when {
            leading != null -> leading()
            selected -> PillIcon(AppIcons.Check.regular)
            leadingIcon != null -> PillIcon(leadingIcon)
        }
        PillLabel(label)
    }
}

/** An action pill (a removable criterion, a retry): a button with optional leading/trailing icons. */
@Composable
fun ActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val hasLeading = leadingIcon != null || leading != null
    val hasTrailing = trailingIcon != null || trailing != null
    PillSurface(
        selected = selected,
        modifier = modifier,
        startPadding = if (hasLeading) Dimens.space8 else Dimens.space16,
        endPadding = if (hasTrailing) Dimens.space8 else Dimens.space16,
        interaction = Modifier.clickable(interactionSource = source, indication = ripple(), role = Role.Button, onClick = onClick),
    ) {
        if (leading != null) leading() else leadingIcon?.let { PillIcon(it) }
        PillLabel(label)
        if (trailing != null) trailing() else trailingIcon?.let { PillIcon(it) }
    }
}

/** Icon size inside a pill. */
val PillIconSize: Dp = Dimens.space16 + Dimens.space2

private const val DisabledPillAlpha = 0.38f
