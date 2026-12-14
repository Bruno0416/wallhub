package io.github.bruno0416.app.shared.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ThemeMode
import io.github.bruno0416.motion.isReducedMotion

/** Full-width primary action: 56dp tall, fills the available width. Apply to a Material `Button`. */
fun Modifier.fullWidthButton(): Modifier = fillMaxWidth().heightIn(min = Dimens.buttonHeight)

/** Title row of a bottom sheet: optional drag handle on top, then the title and an optional action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    showDragHandle: Boolean = true,
    action: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (showDragHandle) {
            BottomSheetDefaults.DragHandle()
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.touchTarget)
                .padding(horizontal = Dimens.screenMargin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            action?.invoke(this)
        }
    }
}

/**
 * Heading for a block of content on a full-bleed screen (for example a colour row). It applies
 * the [Dimens.screenMargin] itself, so its text lines up with content that is inset by the same
 * margin. On a grouped (settings-style) screen whose column already applies the margin, use
 * [ListSectionTitle] instead.
 */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        action?.invoke(this)
    }
}

/** Count pill. Values above [max] show as "99+". Hidden when [count] is zero or less. */
@Composable
fun CountBadge(
    count: Int,
    modifier: Modifier = Modifier,
    max: Int = 99,
    contentDescription: String? = null,
) {
    if (count <= 0) return
    val text = formatBadgeCount(count, max)
    Badge(
        modifier = modifier.semantics { if (contentDescription != null) this.contentDescription = contentDescription },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall)
    }
}

internal fun formatBadgeCount(count: Int, max: Int): String = if (count > max) "$max+" else count.toString()

/**
 * Expressive loading indicator. It falls back to a [CircularProgressIndicator] when the system
 * has animations turned off, because the expressive indicator is morph-based and motion-heavy.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = Dimens.space48,
) {
    val description = stringResource(R.string.common_cd_loading)
    val animationsOff = isReducedMotion()
    Box(
        modifier = modifier.semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (animationsOff) {
            CircularProgressIndicator(modifier = Modifier.size(size))
        } else {
            LoadingIndicator(modifier = Modifier.size(size))
        }
    }
}

@Preview(name = "Simple components light")
@Composable
private fun SimpleComponentsPreviewLight() = SimpleComponentsPreview(dark = false)

@Preview(name = "Simple components dark")
@Composable
private fun SimpleComponentsPreviewDark() = SimpleComponentsPreview(dark = true)

@Composable
private fun SimpleComponentsPreview(dark: Boolean) {
    AppTheme(themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light) {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space16)) {
                SheetHeader(title = "Sort by")
                SectionHeader(text = "Colours") { CountBadge(count = 120) }
                AppLoadingIndicator()
            }
        }
    }
}
