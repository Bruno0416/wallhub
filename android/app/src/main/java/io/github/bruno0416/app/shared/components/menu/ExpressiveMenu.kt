package io.github.bruno0416.app.shared.components.menu

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.motion.MotionTokens
import io.github.bruno0416.motion.anchoredReveal
import io.github.bruno0416.motion.isReducedMotion
import io.github.bruno0416.motion.rememberAnchoredReveal

/** Metrics of the expressive menu that are not shape rules (see [MenuShapeRules]). */
object ExpressiveMenuDefaults {
    /** Tallest a panel gets; longer lists scroll inside it. */
    val MaxHeight: Dp = 350.dp

    /** Distance between the anchor and the panel. */
    val AnchorGap: Dp = 8.dp

    /** Narrowest panel when it is not as wide as its anchor (overflow menus). */
    val MinWidth: Dp = 200.dp

    /** Distance kept from the window edges and insets. */
    val EdgeMargin: Dp = 8.dp

    /** Vertical gap between two items. */
    val ItemGap: Dp = 5.dp

    /** Tonal elevation of the panel. */
    val TonalElevation: Dp = 3.dp

    internal val ItemHorizontalPadding: Dp = 16.dp
    internal val ItemVerticalPadding: Dp = 12.dp
    internal val ItemMinHeight: Dp = 48.dp
    internal val ItemIconGap: Dp = 12.dp
    internal const val DisabledContainerAlpha: Float = 0.04f
    internal const val DisabledContentAlpha: Float = 0.38f
}

/**
 * The app's one dropdown / overflow menu: a tonal panel (28 dp corners, 8 dp padding, at most
 * 350 dp tall) that opens 8 dp below its anchor, or above it when there is not room for a full panel
 * below and more room above. It is start-aligned with the anchor and clamped inside the window, clear
 * of the system bars, the display cutout and the keyboard.
 *
 * Put it next to its anchor inside the same parent (a `Box` around an `IconButton`, for example): the
 * parent's bounds are the anchor, as with Material's `DropdownMenu`. Fill it with
 * [ExpressiveMenuItem]s.
 *
 * Motion comes from the motion library ([rememberAnchoredReveal], [anchoredReveal]): the panel fades
 * and grows from the anchor edge while a clip reveals it from that side; reopening mid-close
 * continues from the current values; reduced motion is a short fade.
 *
 * Behaviour: the popup is focusable, so an outside tap and the system Back close it (Back closes only
 * the menu: the popup's own dismissal, no extra back handler); Escape closes it; with a hardware
 * keyboard the selected item (or the first) takes focus on open, arrows and Tab move between items
 * and Enter / Space choose. The anchor keeps its focus in the window below, so focus is back on it when
 * the menu closes.
 *
 * @param matchAnchorWidth the panel is exactly as wide as the anchor (exposed dropdowns); otherwise
 *   it is as wide as its content, at least [minWidth].
 */
@Composable
fun ExpressiveMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    matchAnchorWidth: Boolean = false,
    minWidth: Dp = ExpressiveMenuDefaults.MinWidth,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reveal = rememberAnchoredReveal(expanded)
    val anchor = remember { AnchorTracker() }
    // Zero-size probe: its parent is the anchor.
    Box(Modifier.onPlaced { anchor.coordinates = it.parentLayoutCoordinates })
    if (!reveal.isVisible) return

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safe = WindowInsets.safeDrawing
    val insets = IntRect(
        safe.getLeft(density, layoutDirection),
        safe.getTop(density),
        safe.getRight(density, layoutDirection),
        safe.getBottom(density),
    )
    val window = LocalWindowInfo.current.containerSize
    val resolved = with(density) {
        resolvePlacement(
            anchor = anchor.bounds(),
            area = MenuPlacement.area(window, insets, ExpressiveMenuDefaults.EdgeMargin.roundToPx()),
            gap = ExpressiveMenuDefaults.AnchorGap.roundToPx(),
            maxHeight = ExpressiveMenuDefaults.MaxHeight.roundToPx(),
        )
    }
    // Follows the anchor and the insets (keyboard) while open; frozen while closing so the panel
    // shrinks back toward the side it opened from.
    if (expanded || anchor.placement == null) anchor.placement = resolved
    val placement = anchor.placement ?: resolved
    val provider = remember(placement) { MenuPositionProvider(placement) }
    val panelShape = RoundedCornerShape(MenuShapeRules.PANEL_RADIUS.dp)
    val widthModifier = with(density) {
        val anchorWidth = placement.anchor?.width
        val maxWidth = placement.area?.width?.toDp() ?: Dp.Unspecified
        if (matchAnchorWidth && anchorWidth != null && anchorWidth > 0) {
            Modifier.width(anchorWidth.toDp())
        } else {
            Modifier.widthIn(min = minWidth, max = maxWidth)
        }
    }
    val maxHeight = with(density) { placement.availableHeight.toDp() }

    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        val focus = remember { MenuFocus() }
        val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
        LaunchedEffect(expanded, keyboard) {
            if (expanded && keyboard) {
                withFrameNanos { } // the items are attached after the first frame
                focus.initial()?.requestFocus()
            }
        }
        Surface(
            modifier = modifier
                .anchoredReveal(
                    state = reveal,
                    fromTop = placement.direction == MenuDirection.Below,
                    clipShape = panelShape,
                    pivotFractionX = if (layoutDirection == LayoutDirection.Ltr) 0f else 1f,
                )
                .then(widthModifier)
                .heightIn(max = maxHeight)
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                        onDismissRequest()
                        true
                    } else {
                        false
                    }
                },
            shape = panelShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = ExpressiveMenuDefaults.TonalElevation,
        ) {
            CompositionLocalProvider(LocalMenuFocus provides focus) {
                Column(
                    modifier = Modifier
                        .then(if (matchAnchorWidth) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max))
                        .verticalScroll(rememberScrollState())
                        .padding(MenuShapeRules.PANEL_PADDING.dp)
                        .graphicsLayer { alpha = reveal.contentAlpha },
                    verticalArrangement = Arrangement.spacedBy(ExpressiveMenuDefaults.ItemGap),
                    content = content,
                )
            }
        }
    }
}

/**
 * One row of an [ExpressiveMenu].
 *
 * @param position place in the menu ([MenuItemPosition.of]); decides the concentric corners.
 * @param selected `null` for an action (overflow menus); `true` / `false` for an option of a
 *   single-choice list: the selected option is tonal, fully rounded and shows a check, and exposes
 *   its selected state to accessibility services.
 * @param destructive an irreversible action (delete): text, icon and state layers use the error colour.
 */
@Composable
fun ExpressiveMenuItem(
    text: String,
    onClick: () -> Unit,
    position: MenuItemPosition,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val isSelected = selected == true
    val corners = MenuShapeRules.itemCorners(position, isSelected, hovered || focused, pressed)

    val reduced = isReducedMotion()
    val dpSpec: FiniteAnimationSpec<Dp> =
        if (reduced) snap() else tween(MotionTokens.Duration.MenuItemMorph, easing = MotionTokens.Easing.MenuStandard)
    val colorSpec: FiniteAnimationSpec<Color> =
        if (reduced) snap() else tween(MotionTokens.Duration.MenuItemMorph, easing = MotionTokens.Easing.MenuStandard)
    val topStart by animateDpAsState(corners.topStart.dp, dpSpec, label = "menuItemTopStart")
    val topEnd by animateDpAsState(corners.topEnd.dp, dpSpec, label = "menuItemTopEnd")
    val bottomEnd by animateDpAsState(corners.bottomEnd.dp, dpSpec, label = "menuItemBottomEnd")
    val bottomStart by animateDpAsState(corners.bottomStart.dp, dpSpec, label = "menuItemBottomStart")
    val shape = RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)

    val containerTarget = when {
        !enabled -> colors.onSurface.copy(alpha = ExpressiveMenuDefaults.DisabledContainerAlpha)
        isSelected -> colors.secondaryContainer
        else -> colors.surfaceContainerHigh
    }
    val contentTarget = when {
        !enabled -> colors.onSurface.copy(alpha = ExpressiveMenuDefaults.DisabledContentAlpha)
        isSelected -> colors.onSecondaryContainer
        destructive -> colors.error
        else -> colors.onSurface
    }
    val container by animateColorAsState(containerTarget, colorSpec, label = "menuItemContainer")
    val content by animateColorAsState(contentTarget, colorSpec, label = "menuItemContent")
    // Hover 8 %, focus and press 10 % (Material state layers) in the colour of the text.
    val indication = ripple(
        color = when {
            isSelected -> colors.onSecondaryContainer
            destructive -> colors.error
            else -> colors.onSurface
        },
    )

    val focus = LocalMenuFocus.current
    val requester = remember { FocusRequester() }
    if (focus != null) {
        DisposableEffect(focus, isSelected) {
            focus.register(requester, isSelected)
            onDispose { focus.unregister(requester) }
        }
    }

    // An option of a single-choice list reads as a radio button with its selected state; an action
    // has no role (like Material's DropdownMenuItem), so TalkBack reads only its label. Never
    // Role.DropdownList: that names the anchor that opens a menu, not the rows inside it.
    val interactive = if (selected != null) {
        Modifier.selectable(
            selected = selected,
            interactionSource = interaction,
            indication = indication,
            enabled = enabled,
            role = Role.RadioButton,
            onClick = onClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = interaction,
            indication = indication,
            enabled = enabled,
            onClick = onClick,
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ExpressiveMenuDefaults.ItemMinHeight)
            .clip(shape)
            .background(container)
            .focusRequester(requester)
            .onPreviewKeyEvent { event ->
                // Space chooses like Enter; consumed on both edges so it never also scrolls.
                if (enabled && event.key == Key.Spacebar) {
                    if (event.type == KeyEventType.KeyUp) onClick()
                    true
                } else {
                    false
                }
            }
            .then(interactive)
            .padding(
                horizontal = ExpressiveMenuDefaults.ItemHorizontalPadding,
                vertical = ExpressiveMenuDefaults.ItemVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = content, modifier = Modifier.size(Dimens.icon))
            Spacer(Modifier.size(ExpressiveMenuDefaults.ItemIconGap))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (isSelected) {
            Spacer(Modifier.size(ExpressiveMenuDefaults.ItemIconGap))
            Icon(AppIcons.Check.filled, contentDescription = null, tint = content, modifier = Modifier.size(Dimens.icon))
        }
    }
}

/** TalkBack state text of a menu anchor: "Expanded" or "Collapsed" (localized). */
@Composable
fun menuAnchorStateDescription(expanded: Boolean): String =
    stringResource(if (expanded) R.string.component_menu_expanded else R.string.component_menu_collapsed)

/**
 * Accessibility of a button that opens an [ExpressiveMenu] (overflow buttons): its expanded /
 * collapsed state ([stateDescription], from [menuAnchorStateDescription]) and the expand / collapse
 * actions. Exposed dropdowns get this from their Material anchor already.
 */
fun Modifier.menuAnchorSemantics(
    expanded: Boolean,
    stateDescription: String,
    onExpandedChange: (Boolean) -> Unit,
): Modifier = semantics {
    this.stateDescription = stateDescription
    if (expanded) {
        collapse { onExpandedChange(false); true }
    } else {
        expand { onExpandedChange(true); true }
    }
}

/** Where the panel goes; computed in composition from the anchor, the window and the insets. */
private data class ResolvedPlacement(
    val anchor: IntRect?,
    val area: IntRect?,
    val direction: MenuDirection,
    val availableHeight: Int,
    val gap: Int,
)

private fun resolvePlacement(anchor: IntRect?, area: IntRect?, gap: Int, maxHeight: Int): ResolvedPlacement {
    if (anchor == null || area == null) return ResolvedPlacement(anchor, area, MenuDirection.Below, maxHeight, gap)
    val direction = MenuPlacement.direction(anchor, area, maxHeight)
    val height = MenuPlacement.availableHeight(anchor, area, direction, gap, maxHeight)
    return ResolvedPlacement(anchor, area, direction, height, gap)
}

/** Positions the popup with [MenuPlacement.position]; falls back to the popup's window when the area is unknown. */
private class MenuPositionProvider(private val placement: ResolvedPlacement) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val area = placement.area ?: IntRect(0, 0, windowSize.width, windowSize.height)
        return MenuPlacement.position(anchorBounds, popupContentSize, area, placement.direction, placement.gap, layoutDirection)
    }
}

/** Holds the anchor's coordinates without recomposing on every scroll; read when the menu opens. */
private class AnchorTracker {
    var coordinates: LayoutCoordinates? = null

    /** Last placement resolved while the menu was open. */
    var placement: ResolvedPlacement? = null

    fun bounds(): IntRect? {
        val current = coordinates?.takeIf { it.isAttached } ?: return null
        val origin = current.positionInWindow().round()
        return IntRect(origin, IntSize(current.size.width, current.size.height))
    }
}

/** The item that takes keyboard focus when the menu opens: the selected one, else the first. */
private class MenuFocus {
    private val items = mutableListOf<Pair<FocusRequester, Boolean>>()

    fun register(requester: FocusRequester, selected: Boolean) {
        unregister(requester)
        items += requester to selected
    }

    fun unregister(requester: FocusRequester) {
        items.removeAll { it.first == requester }
    }

    fun initial(): FocusRequester? = (items.firstOrNull { it.second } ?: items.firstOrNull())?.first
}

private val LocalMenuFocus = staticCompositionLocalOf<MenuFocus?> { null }
