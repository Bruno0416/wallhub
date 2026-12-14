package io.github.bruno0416.app.shared.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.FullShape
import io.github.bruno0416.app.app.theme.GroupPosition
import io.github.bruno0416.fluent.icons.IconPair

/** Row state for items that toggle a setting; the whole row is the switch target. */
data class SwitchSpec(val checked: Boolean, val onCheckedChange: (Boolean) -> Unit)

/** Collects the items of an [ExpressiveListSection]. */
interface GroupedListScope {
    /**
     * One row of the section. [trailing] is any trailing slot (see [GroupedListTrailingValue],
     * [GroupedListTrailingIcon]); [switch] makes the row a toggle with a [Switch] at the end and
     * takes precedence over [trailing] and [onClick].
     *
     * [leadingIcon] is drawn inside the tonal circle with its **filled** glyph (filled-first
     * policy, `docs/design/android-design-system.md` "Icons"): pass the `AppIcons` pair, never a
     * chosen side.
     */
    fun item(
        headline: String,
        modifier: Modifier = Modifier,
        supporting: String? = null,
        leadingIcon: IconPair? = null,
        onClick: (() -> Unit)? = null,
        switch: SwitchSpec? = null,
        trailing: (@Composable () -> Unit)? = null,
    )
}

/** Glyph drawn inside the tonal circle of a row: always the filled side of [icon]. */
fun rowLeadingGlyph(icon: IconPair): ImageVector = icon.filled

private class GroupedListItemData(val render: @Composable (GroupPosition) -> Unit)

private class GroupedListScopeImpl : GroupedListScope {
    val items = mutableListOf<GroupedListItemData>()

    override fun item(
        headline: String,
        modifier: Modifier,
        supporting: String?,
        leadingIcon: IconPair?,
        onClick: (() -> Unit)?,
        switch: SwitchSpec?,
        trailing: (@Composable () -> Unit)?,
    ) {
        items += GroupedListItemData { position ->
            GroupedListRow(
                headline = headline,
                position = position,
                modifier = modifier,
                supporting = supporting,
                leadingGlyph = leadingIcon?.let(::rowLeadingGlyph),
                onClick = onClick,
                switch = switch,
                trailing = trailing,
            )
        }
    }
}

/**
 * Titled group of rows with position-based shapes (outer 24dp, inner 4dp) and a 2dp gap, as in
 * the settings screens. The title is a [ListSectionTitle], so it starts on the start edge of the
 * first row's surface.
 */
@Composable
fun ExpressiveListSection(
    title: String?,
    modifier: Modifier = Modifier,
    content: GroupedListScope.() -> Unit,
) {
    val scope = GroupedListScopeImpl().apply(content)
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            ListSectionTitle(title)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.groupItemGap)) {
            scope.items.forEachIndexed { index, data ->
                data.render(GroupPosition.of(index, scope.items.size))
            }
        }
    }
}

/**
 * Primary-coloured title of a section on a grouped (settings-style) screen, for an
 * [ExpressiveListSection] or for free content such as a key panel, chips or a paragraph.
 *
 * Alignment rule: the screen column applies [Dimens.screenMargin] (16 dp) once; the title adds
 * only [Dimens.sectionHeaderInset] (0 dp), so its text starts exactly on the start edge of the
 * surface or content below it, 16 dp from the screen edge. Vertical rhythm:
 * [Dimens.sectionHeaderTop] (16 dp) above, [Dimens.sectionHeaderBottom] (8 dp) below. Never pad
 * a title again at the call site.
 */
@Composable
fun ListSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Dimens.sectionHeaderInset,
                end = Dimens.sectionHeaderInset,
                top = Dimens.sectionHeaderTop,
                bottom = Dimens.sectionHeaderBottom,
            )
            .semantics { heading() },
    )
}

/**
 * A single grouped row. Prefer [ExpressiveListSection] so the shapes follow the position. The
 * leading icon is drawn filled inside its tonal circle ([rowLeadingGlyph]).
 */
@Composable
fun GroupedListItem(
    headline: String,
    position: GroupPosition,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    leadingIcon: IconPair? = null,
    onClick: (() -> Unit)? = null,
    switch: SwitchSpec? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    GroupedListRow(headline, position, modifier, supporting, leadingIcon?.let(::rowLeadingGlyph), onClick, switch, trailing)
}

@Composable
private fun GroupedListRow(
    headline: String,
    position: GroupPosition,
    modifier: Modifier,
    supporting: String?,
    leadingGlyph: ImageVector?,
    onClick: (() -> Unit)?,
    switch: SwitchSpec?,
    trailing: (@Composable () -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val rowModifier = modifier
        .fillMaxWidth()
        .heightIn(min = Dimens.listItemMinHeight)

    val body: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(start = Dimens.space16, end = Dimens.space20, top = Dimens.space12, bottom = Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingGlyph != null) {
                Surface(shape = FullShape, color = colors.secondaryContainer, modifier = Modifier.size(Dimens.space40)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = leadingGlyph,
                            contentDescription = null,
                            tint = colors.onSecondaryContainer,
                            modifier = Modifier.size(Dimens.icon),
                        )
                    }
                }
                Spacer(Modifier.width(Dimens.space16))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                    overflow = TextOverflow.Ellipsis,
                )
                if (supporting != null) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            if (switch != null) {
                Spacer(Modifier.width(Dimens.space16))
                Switch(checked = switch.checked, onCheckedChange = null)
            } else if (trailing != null) {
                Spacer(Modifier.width(Dimens.space16))
                trailing()
            }
        }
    }

    // The press indication is drawn by the toggle/click modifier. It must sit inside the Surface,
    // whose shape clip only applies to its content: a toggle in the Surface's own `modifier` draws
    // its ripple outside the rounded corners. `Surface(onClick)` already clips its indication.
    when {
        switch != null -> Surface(shape = position.shape, color = colors.surfaceContainer, modifier = rowModifier) {
            Box(
                modifier = Modifier.toggleable(
                    value = switch.checked,
                    role = Role.Switch,
                    onValueChange = switch.onCheckedChange,
                ),
            ) { body() }
        }
        onClick != null -> Surface(onClick = onClick, shape = position.shape, color = colors.surfaceContainer, modifier = rowModifier, content = body)
        else -> Surface(shape = position.shape, color = colors.surfaceContainer, modifier = rowModifier, content = body)
    }
}

/** Trailing value text (current choice) in the primary colour. */
@Composable
fun GroupedListTrailingValue(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}

/** Trailing icon (chevron, external-link marker) in the variant colour. */
@Composable
fun GroupedListTrailingIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.size(Dimens.icon),
    )
}
