package io.github.bruno0416.app.app.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Dimension tokens (Figma `variables.json`, collection "Dimension"), in dp. */
object Dimens {
    val space2: Dp = 2.dp
    val space4: Dp = 4.dp
    val space8: Dp = 8.dp
    val space12: Dp = 12.dp
    val space16: Dp = 16.dp
    val space20: Dp = 20.dp
    val space24: Dp = 24.dp
    val space28: Dp = 28.dp
    val space32: Dp = 32.dp
    val space40: Dp = 40.dp
    val space48: Dp = 48.dp
    val space56: Dp = 56.dp
    val space64: Dp = 64.dp

    val screenMargin: Dp = 16.dp

    val gutterComfortable: Dp = 8.dp
    val gutterStandard: Dp = 6.dp
    val gutterCompact: Dp = 4.dp

    val touchTarget: Dp = 48.dp
    val icon: Dp = 24.dp
    val iconSmall: Dp = 20.dp

    /** Folder/collection glyph in a list row or thumbnail (24 dp, same as [icon]). */
    val iconFolderRow: Dp = icon

    /** Folder/collection glyph standing in for a missing cover in a card. */
    val iconFolderCard: Dp = 40.dp

    /** Expressive shape behind the glyph of an empty/error state (`StateArtwork`). */
    val stateArt: Dp = 112.dp

    /** Glyph on the expressive shape of an empty/error state; leaves room for the shape's lobes. */
    val iconState: Dp = 48.dp

    /** Backdrop blur radius of controls floating over images. */
    val overlayBlur: Dp = 16.dp
    val listItemMinHeight: Dp = 72.dp
    val buttonHeight: Dp = 56.dp
    val searchBarHeight: Dp = 56.dp

    /**
     * Visible height of every compact pill in a row: filter and choice chips, dropdown anchors,
     * criterion and tag pills (36 dp, the approved detail tag pill). Every pill of a row grows by the
     * same amount with the font scale, because all of them use the same text style and inner padding;
     * the touch target stays [touchTarget].
     */
    val chipHeight: Dp = 36.dp

    /**
     * Visual gap between the stacked sections of Explore: search bar → filter chips → results.
     * Measured between visible edges (a chip's invisible touch-target padding counts inside it).
     */
    val exploreSectionGap: Dp = space8

    /** Gap between items of a grouped list (measured in `settings-overview.png`). */
    val groupItemGap: Dp = 2.dp

    /**
     * Horizontal inset of a section title relative to the start edge of the grouped surface (or
     * free content) below it: 0 dp. The screen column already applies [screenMargin], so the
     * title text, the grouped surfaces and any free text or button of the section all start on
     * the same line, 16 dp from the screen edge. One rule, no second indent.
     */
    val sectionHeaderInset: Dp = 0.dp

    /** Space above a section title (separates it from the previous section). */
    val sectionHeaderTop: Dp = space16

    /** Space between a section title and the first surface or line of its content. */
    val sectionHeaderBottom: Dp = space8

    /** Brand symbol tile in the About header. */
    val brandSymbol: Dp = 80.dp
}
