package io.github.bruno0416.app.features.collections.presentation.widgets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.image.EngineAsyncImage
import io.github.bruno0416.app.core.image.EngineImage
import io.github.bruno0416.app.core.model.CoverThumb
import io.github.bruno0416.app.core.model.Folder
import io.github.bruno0416.app.core.model.ImageKind
import io.github.bruno0416.app.shared.components.HeroKeys
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenu
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenuItem
import io.github.bruno0416.app.shared.components.menu.MenuItemPosition
import io.github.bruno0416.motion.MotionTransitions
import io.github.bruno0416.motion.heroBounds
import io.github.bruno0416.motion.pressFeedback

private val CoverShape = RoundedCornerShape(Radii.xl)
private val CoverGap = 2.dp

/** Collection card: collage cover (most recent wallpapers), name and count. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionCard(
    folder: Folder,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val countText = pluralStringResource(R.plurals.library_wallpapers_count, folder.itemCount, folder.itemCount)
    val longClickLabel = stringResource(R.string.collections_card_actions)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = "${folder.name}, $countText" },
    ) {
        Box {
            CollectionCover(
                thumbs = folder.coverThumbs,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    // Follows the clickable's press (Press motion role, as on wallpaper tiles):
                    // delayed while a scroll may start, no scale under reduced motion.
                    .pressFeedback(interactionSource)
                    .heroBounds(
                        key = HeroKeys.collection(folder.id),
                        spec = MotionTransitions.collectionHero(),
                        cornerRadius = Radii.xl,
                        counterpartCornerRadius = 0.dp,
                    )
                    .clip(CoverShape)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick,
                        onLongClick = { menuOpen = true },
                        onLongClickLabel = longClickLabel,
                    ),
            )
            ExpressiveMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                ExpressiveMenuItem(
                    text = stringResource(R.string.collections_rename_action),
                    onClick = { menuOpen = false; onRename() },
                    position = MenuItemPosition.First,
                    leadingIcon = AppIcons.Edit.regular,
                )
                ExpressiveMenuItem(
                    text = stringResource(R.string.common_delete),
                    onClick = { menuOpen = false; onDelete() },
                    position = MenuItemPosition.Last,
                    leadingIcon = AppIcons.Delete.regular,
                    destructive = true,
                )
            }
        }
        Spacer(Modifier.height(Dimens.space8))
        Text(
            text = folder.name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Dimens.space4),
        )
        Text(
            text = countText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.space4),
        )
    }
}

/** One big thumbnail plus up to two small ones; a folder icon when the collection is empty. */
@Composable
fun CollectionCover(
    thumbs: List<CoverThumb>,
    modifier: Modifier = Modifier,
    placeholderSize: Dp = Dimens.iconFolderCard,
) {
    Box(modifier = modifier.background(AppTheme.colors.skeleton)) {
        when (thumbs.size) {
            0 -> Icon(
                imageVector = AppIcons.Folder.regular,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center).size(placeholderSize),
            )
            1 -> CoverImage(thumbs[0], Modifier.fillMaxSize())
            else -> Row(horizontalArrangement = Arrangement.spacedBy(CoverGap), modifier = Modifier.fillMaxSize()) {
                CoverImage(thumbs[0], Modifier.weight(BIG_WEIGHT).fillMaxHeight())
                Column(verticalArrangement = Arrangement.spacedBy(CoverGap), modifier = Modifier.weight(SMALL_WEIGHT).fillMaxHeight()) {
                    CoverImage(thumbs[1], Modifier.weight(1f).fillMaxWidth())
                    if (thumbs.size > 2) CoverImage(thumbs[2], Modifier.weight(1f).fillMaxWidth()) else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CoverImage(thumb: CoverThumb, modifier: Modifier) {
    EngineAsyncImage(
        image = EngineImage(thumb.providerId, thumb.url, ImageKind.Thumbnail),
        contentDescription = null,
        modifier = modifier,
    )
}

private const val BIG_WEIGHT = 0.65f
private const val SMALL_WEIGHT = 0.35f
