package io.github.bruno0416.app.app.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Radius tokens (Figma `variables.json`, radius group in "Dimension"). */
object Radii {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val lgIncreased: Dp = 20.dp
    val xl: Dp = 28.dp
    val xlIncreased: Dp = 32.dp
    val xxl: Dp = 48.dp
    val groupOuter: Dp = 24.dp
    val groupInner: Dp = 4.dp
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(Radii.xs),
    small = RoundedCornerShape(Radii.sm),
    medium = RoundedCornerShape(Radii.md),
    large = RoundedCornerShape(Radii.lg),
    largeIncreased = RoundedCornerShape(Radii.lgIncreased),
    extraLarge = RoundedCornerShape(Radii.xl),
    extraLargeIncreased = RoundedCornerShape(Radii.xlIncreased),
    extraExtraLarge = RoundedCornerShape(Radii.xxl),
)

/** Position of an item inside a grouped list; decides which corners are outer (24dp) or inner (4dp). */
enum class GroupPosition {
    Single, First, Middle, Last;

    val shape: Shape
        get() = when (this) {
            Single -> RoundedCornerShape(Radii.groupOuter)
            First -> RoundedCornerShape(Radii.groupOuter, Radii.groupOuter, Radii.groupInner, Radii.groupInner)
            Middle -> RoundedCornerShape(Radii.groupInner)
            Last -> RoundedCornerShape(Radii.groupInner, Radii.groupInner, Radii.groupOuter, Radii.groupOuter)
        }

    companion object {
        fun of(index: Int, count: Int): GroupPosition = when {
            count <= 1 -> Single
            index <= 0 -> First
            index >= count - 1 -> Last
            else -> Middle
        }
    }
}

/** Fully rounded shape (chips, favourite button, tonal icon circles). */
val FullShape: Shape = CircleShape

/** Shape of outlined text fields (Figma: 16dp radius). */
val TextFieldShape: Shape = RoundedCornerShape(Radii.lg)
