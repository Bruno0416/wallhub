package io.github.bruno0416.app.shared.components.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.image.EngineAsyncImage
import io.github.bruno0416.app.core.image.EngineImage
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.shared.components.AppModalBottomSheet
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.isKnownSize
import io.github.bruno0416.app.shared.formatting.formatResolution

/** Test tags of the wallpaper context menu. */
object WallpaperMenuTags {
    const val Sheet = "wallpaper-menu"
    const val Open = "wallpaper-menu-open"
    const val Favourite = "wallpaper-menu-favourite"
    const val Collection = "wallpaper-menu-collection"
    const val Save = "wallpaper-menu-save"
    const val Share = "wallpaper-menu-share"
    const val CopyLink = "wallpaper-menu-copy"
    const val OpenSite = "wallpaper-menu-site"
}

/** What each row of the wallpaper menu does. The host closes the sheet after every action. */
class WallpaperMenuActions(
    val onOpen: () -> Unit,
    val onToggleFavourite: () -> Unit,
    val onAddToCollection: () -> Unit,
    val onSave: () -> Unit,
    val onShare: () -> Unit,
    val onCopyLink: () -> Unit,
    val onOpenSite: () -> Unit,
)

/**
 * Context menu of a wallpaper (long press on a tile): a small header with the thumbnail and the
 * provider of origin, then the actions in two groups. Provider-agnostic: the host passes the
 * display name, the sheet never inspects the provider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperMenuSheet(
    summary: WallpaperSummary,
    providerName: String,
    isFavourite: Boolean,
    actions: WallpaperMenuActions,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    canSave: Boolean = true,
) {
    val sheetDescription = stringResource(R.string.menu_sheet_cd)
    val openLabel = stringResource(R.string.menu_open)
    val favouriteLabel = stringResource(if (isFavourite) R.string.menu_favourite_remove else R.string.menu_favourite_add)
    val collectionLabel = stringResource(R.string.menu_add_to_collection)
    val saveLabel = stringResource(R.string.menu_save)
    val shareLabel = stringResource(R.string.menu_share)
    val copyLabel = stringResource(R.string.menu_copy_link)
    val siteLabel = stringResource(R.string.menu_open_site, providerName)
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag(WallpaperMenuTags.Sheet).semantics { contentDescription = sheetDescription },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.screenMargin)
                .padding(bottom = Dimens.space16),
        ) {
            Header(summary, providerName)
            ExpressiveListSection(title = null) {
                item(
                    headline = openLabel,
                    leadingIcon = AppIcons.Fullscreen,
                    onClick = actions.onOpen,
                    modifier = Modifier.testTag(WallpaperMenuTags.Open),
                )
                item(
                    headline = favouriteLabel,
                    leadingIcon = AppIcons.Favourite,
                    onClick = actions.onToggleFavourite,
                    modifier = Modifier.testTag(WallpaperMenuTags.Favourite),
                )
                item(
                    headline = collectionLabel,
                    leadingIcon = AppIcons.Collections,
                    onClick = actions.onAddToCollection,
                    modifier = Modifier.testTag(WallpaperMenuTags.Collection),
                )
                if (canSave) {
                    item(
                        headline = saveLabel,
                        leadingIcon = AppIcons.Download,
                        onClick = actions.onSave,
                        modifier = Modifier.testTag(WallpaperMenuTags.Save),
                    )
                }
            }
            Column(Modifier.padding(top = Dimens.space12)) {
                ExpressiveListSection(title = null) {
                    item(
                        headline = shareLabel,
                        leadingIcon = AppIcons.Share,
                        onClick = actions.onShare,
                        modifier = Modifier.testTag(WallpaperMenuTags.Share),
                    )
                    item(
                        headline = copyLabel,
                        leadingIcon = AppIcons.Copy,
                        onClick = actions.onCopyLink,
                        modifier = Modifier.testTag(WallpaperMenuTags.CopyLink),
                    )
                    item(
                        headline = siteLabel,
                        leadingIcon = AppIcons.OpenSource,
                        onClick = actions.onOpenSite,
                        modifier = Modifier.testTag(WallpaperMenuTags.OpenSite),
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(summary: WallpaperSummary, providerName: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.space8),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EngineAsyncImage(
            image = EngineImage.thumbnailOf(summary),
            contentDescription = null,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(Radii.md)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.menu_from_provider, providerName),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isKnownSize(summary.width, summary.height)) {
                Text(
                    text = formatResolution(summary.width, summary.height),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
