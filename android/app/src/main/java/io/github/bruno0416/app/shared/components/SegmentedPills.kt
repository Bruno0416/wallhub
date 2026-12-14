package io.github.bruno0416.app.shared.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.FullShape
import io.github.bruno0416.app.core.model.ThemeMode
import io.github.bruno0416.motion.SelectionMotion
import io.github.bruno0416.motion.SelectionSpan
import io.github.bruno0416.motion.animateSelectionPosition
import io.github.bruno0416.motion.isReducedMotion
import kotlin.math.roundToInt

/** Above this font scale the selection check is dropped so labels keep the width. */
private const val CompactFontScale = 1.15f

/**
 * Single-choice control drawn as separate pills (Figma): the selected pill is filled with the
 * primary colour and shows a check, the others are tonal. Labels are one line and ellipsise;
 * the check is dropped on large font scales so labels fit. Generic: it knows no feature.
 *
 * The selection indicator slides between pills on a spring when the selection changes (see the
 * position-driven overload).
 */
@Composable
fun <T> SegmentedPills(
    options: List<T>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
) {
    val selectedIndex = options.indexOfFirst(isSelected)
    val position by animateSelectionPosition(selectedIndex)
    SegmentedPills(
        options = options,
        selectedIndex = selectedIndex,
        selectionPosition = { position },
        onSelect = { onSelect(options[it]) },
        label = label,
        modifier = modifier,
        role = role,
    )
}

/**
 * Position-driven variant: [selectedIndex] is the discrete selection (semantics, ripple colour) and
 * [selectionPosition] the continuous one (`1.4f` = 40 % of the way from pill 1 to pill 2), e.g.
 * `pagerState::selectionPosition` so the indicator follows a pager under the finger. A single
 * primary indicator is drawn behind the pills at the interpolated bounds
 * ([SelectionMotion.span], stretching toward its target unless reduced motion is on); label and
 * check take the on-primary colour exactly where the indicator covers them, and the check grows in
 * with the selection weight. Frame-by-frame values are only read in layout and draw.
 */
@Composable
fun <T> SegmentedPills(
    options: List<T>,
    selectedIndex: Int,
    selectionPosition: () -> Float,
    onSelect: (Int) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
) {
    val count = options.size
    if (count == 0) return
    val showCheck = LocalDensity.current.fontScale <= CompactFontScale
    val stretch = SelectionMotion.stretch(isReducedMotion())
    val colors = MaterialTheme.colorScheme
    val gapPx = with(LocalDensity.current) { Dimens.space4.toPx() }
    var pillHeight by remember { mutableIntStateOf(0) }
    val hasSelection = selectedIndex in 0 until count
    // Logical span (from the start edge) of the indicator for segments of the given width.
    val indicator = { segmentWidth: Float ->
        val geometry = SegmentGeometry(count, segmentWidth, gapPx)
        SelectionMotion.span(selectionPosition(), count, stretch, geometry::start, geometry::end)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup()
            .drawBehind {
                val height = pillHeight.toFloat()
                if (height <= 0f) return@drawBehind
                val geometry = SegmentGeometry.fromTotal(count, size.width, gapPx)
                val rtl = layoutDirection == LayoutDirection.Rtl
                val top = (size.height - height) / 2f
                val radius = CornerRadius(height / 2f)
                for (i in 0 until count) {
                    val left = geometry.physicalStart(geometry.start(i), geometry.end(i), rtl)
                    drawRoundRect(colors.surfaceContainerHigh, Offset(left, top), Size(geometry.segmentWidth, height), radius)
                }
                if (hasSelection) {
                    val span = indicator(geometry.segmentWidth)
                    val left = geometry.physicalStart(span.start, span.end, rtl)
                    drawRoundRect(colors.primary, Offset(left, top), Size(span.width, height), radius)
                }
            },
        horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            Pill(
                text = label(option),
                selected = index == selectedIndex,
                role = role,
                checkWeight = { if (showCheck && hasSelection) SelectionMotion.weight(selectionPosition(), index) else 0f },
                coverage = { pillWidth, rtl ->
                    if (hasSelection) SegmentGeometry(count, pillWidth, gapPx).localSpan(index, indicator(pillWidth), rtl) else null
                },
                onHeight = { pillHeight = it },
                onClick = { onSelect(index) },
            )
        }
    }
}

/**
 * One pill: transparent target over the row's backdrop. The content is drawn in the unselected
 * colour, then repainted on-primary (`SrcIn`) where [coverage] says the indicator lies, so label,
 * check and ripple always contrast with what is behind them, also mid-gesture.
 */
@Composable
private fun RowScope.Pill(
    text: String,
    selected: Boolean,
    role: Role,
    checkWeight: () -> Float,
    coverage: (pillWidth: Float, rtl: Boolean) -> ClosedFloatingPointRange<Float>?,
    onHeight: (Int) -> Unit,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .heightIn(min = Dimens.space40)
            .onSizeChanged { onHeight(it.height) }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val range = coverage(size.width, layoutDirection == LayoutDirection.Rtl) ?: return@drawWithContent
                if (range.endInclusive <= range.start) return@drawWithContent
                drawRoundRect(
                    color = colors.onPrimary,
                    topLeft = Offset(range.start, 0f),
                    size = Size(range.endInclusive - range.start, size.height),
                    cornerRadius = CornerRadius(size.height / 2f),
                    blendMode = BlendMode.SrcIn,
                )
            }
            .clip(FullShape)
            .selectable(selected = selected, role = role, onClick = onClick)
            .padding(horizontal = Dimens.space8),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CheckMark(checkWeight)
            Text(
                text = text,
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
        }
    }
}

/** The selection check, grown in (width, scale, alpha) by [weight] without recomposing. */
@Composable
private fun CheckMark(weight: () -> Float) {
    Row(
        modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val k = weight()
            layout((placeable.width * k).roundToInt(), placeable.height) {
                if (k > 0f) {
                    placeable.placeRelativeWithLayer(0, 0) {
                        alpha = k
                        scaleX = k
                        scaleY = k
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                }
            }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.Check.regular,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimens.iconSmall),
        )
        Spacer(Modifier.width(Dimens.space8))
    }
}

/**
 * Pure geometry of [count] equal segments of [segmentWidth] separated by [gap], measured from the
 * start edge (logical coordinates). Converts to physical x for right-to-left layouts.
 */
internal class SegmentGeometry(val count: Int, val segmentWidth: Float, val gap: Float) {
    val total: Float get() = count * segmentWidth + (count - 1) * gap

    fun start(index: Int): Float = index * (segmentWidth + gap)

    fun end(index: Int): Float = start(index) + segmentWidth

    /** Physical left edge of the logical range [start, end] inside the whole control. */
    fun physicalStart(start: Float, end: Float, rtl: Boolean): Float = if (rtl) total - end else start

    /**
     * Part of [span] (logical, whole control) inside segment [index], in that segment's own
     * physical coordinates (0 = its left edge). Empty ranges mean no overlap.
     */
    fun localSpan(index: Int, span: SelectionSpan, rtl: Boolean): ClosedFloatingPointRange<Float> {
        val from = (span.start - start(index)).coerceIn(0f, segmentWidth)
        val to = (span.end - start(index)).coerceIn(0f, segmentWidth)
        return if (rtl) (segmentWidth - to)..(segmentWidth - from) else from..to
    }

    companion object {
        /** Geometry whose segments and gaps fill [total] exactly. */
        fun fromTotal(count: Int, total: Float, gap: Float): SegmentGeometry =
            SegmentGeometry(count, (total - gap * (count - 1)) / count, gap)
    }
}

@Preview(name = "Segmented pills light", showBackground = true)
@Composable
private fun SegmentedPillsPreviewLight() = SegmentedPillsPreview(ThemeMode.Light)

@Preview(name = "Segmented pills dark", showBackground = true)
@Composable
private fun SegmentedPillsPreviewDark() = SegmentedPillsPreview(ThemeMode.Dark)

@Composable
private fun SegmentedPillsPreview(mode: ThemeMode) {
    val options = listOf("Favourites", "Collections", "Downloads")
    AppTheme(themeMode = mode) {
        Surface {
            Column(Modifier.padding(Dimens.screenMargin)) {
                SegmentedPills(options, selectedIndex = 0, selectionPosition = { 0f }, onSelect = {}, label = { it })
                Spacer(Modifier.height(Dimens.space8))
                // Held between two pills: the indicator stretches and the labels split their colour.
                SegmentedPills(options, selectedIndex = 1, selectionPosition = { 1.45f }, onSelect = {}, label = { it })
            }
        }
    }
}
