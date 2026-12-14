package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.github.bruno0416.app.features.details.domain.DownloadAccess
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenu
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenuItem
import io.github.bruno0416.app.shared.components.menu.MenuItemPosition
import io.github.bruno0416.app.shared.components.menu.menuAnchorSemantics
import io.github.bruno0416.app.shared.components.menu.menuAnchorStateDescription
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.downloads.DownloadPhase
import io.github.bruno0416.app.core.downloads.DownloadUi
import io.github.bruno0416.app.shared.components.FavouriteToggle
import io.github.bruno0416.app.shared.components.overlayButtonGlass
import io.github.bruno0416.app.shared.errors.messageRes
import io.github.bruno0416.motion.animateProgress

/** Gradient behind the top controls so they stay legible on any wallpaper. */
@Composable
fun TopScrim(modifier: Modifier = Modifier) {
    val base = AppTheme.colors.imageScrim
    Box(
        modifier
            .fillMaxWidth()
            .height(120.dp)
            .background(Brush.verticalGradient(listOf(base.copy(alpha = 0.55f), Color.Transparent))),
    )
}

/** Gradient behind the caption and toolbar. */
@Composable
fun BottomScrim(modifier: Modifier = Modifier) {
    val base = AppTheme.colors.imageScrim
    Box(
        modifier
            .fillMaxWidth()
            .height(240.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, base.copy(alpha = 0.7f)))),
    )
}

/** Back and overflow buttons on dark translucent circles (on-image colour). */
@Composable
fun DetailTopBar(
    hazeState: HazeState,
    providerName: String,
    onBack: () -> Unit,
    onOpenSource: () -> Unit,
    onCopyLink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = Dimens.space8, vertical = Dimens.space8),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ImageCircleButton(hazeState, AppIcons.Back.regular, stringResource(R.string.details_back), onBack, Modifier.testTag(DetailTags.Back))
        var menu by remember { mutableStateOf(false) }
        Box {
            ImageCircleButton(
                hazeState,
                AppIcons.More.regular,
                stringResource(R.string.details_more),
                { menu = true },
                Modifier.testTag(DetailTags.More).menuAnchorSemantics(menu, menuAnchorStateDescription(menu)) { menu = it },
            )
            ExpressiveMenu(expanded = menu, onDismissRequest = { menu = false }) {
                ExpressiveMenuItem(
                    text = stringResource(R.string.details_open_source, providerName),
                    onClick = {
                        menu = false
                        onOpenSource()
                    },
                    position = MenuItemPosition.First,
                    leadingIcon = AppIcons.OpenSource.regular,
                )
                ExpressiveMenuItem(
                    text = stringResource(R.string.details_copy_link),
                    onClick = {
                        menu = false
                        onCopyLink()
                    },
                    position = MenuItemPosition.Last,
                    leadingIcon = AppIcons.Copy.regular,
                )
            }
        }
    }
}

@Composable
private fun ImageCircleButton(
    hazeState: HazeState,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = Color.Transparent,
            contentColor = AppTheme.colors.onImage,
        ),
        // Blurred tonal glass over the picture, no border: its faint sheen keeps the circle visible
        // over the black stage around the image, its tint keeps the glyph legible over white.
        modifier = modifier.overlayButtonGlass(hazeState),
    ) {
        Icon(imageVector = icon, contentDescription = description)
    }
}

/** What the bottom chrome can ask for. */
class DetailToolbarActions(
    val onShowInfo: () -> Unit,
    /** Returns whether the tap was accepted (false while an earlier change is still saving). */
    val onToggleFavourite: () -> Boolean,
    val onAddToCollection: () -> Unit,
    val onDownloadClick: () -> Unit,
    val onCancelDownload: () -> Unit,
    /** Opens the wallpaper's page at its provider (the alternative when saving is not allowed). */
    val onOpenSource: () -> Unit = {},
)

/**
 * What the primary action of the toolbar is: the download action, or, when the provider's terms do
 * not allow saving, a link to the wallpaper's page at [providerName] with the reason.
 */
class DetailPrimaryAction(
    val showsDownload: Boolean,
    val access: DownloadAccess,
    val providerName: String,
)

/**
 * Caption ("3840 × 2160 · General"), the wavy download progress while a download runs, the failure
 * reason, and the floating toolbar: Info, Favourite, Add to collection and the tonal download
 * action.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DetailBottomChrome(
    caption: String,
    favourite: Boolean,
    download: DownloadUi,
    actions: DetailToolbarActions,
    modifier: Modifier = Modifier,
    primary: DetailPrimaryAction = DetailPrimaryAction(showsDownload = true, access = DownloadAccess.Allowed, providerName = ""),
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space16),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        DownloadProgressLine(download)
        if (download.phase == DownloadPhase.Failed) {
            Text(
                text = stringResource(
                    R.string.details_download_failed,
                    stringResource((download.error ?: ErrorKind.Unexpected).messageRes()),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.onImage,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (!primary.showsDownload) {
            downloadBlockedReasonRes(primary.access)?.let { reason ->
                Text(
                    text = stringResource(reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = AppTheme.colors.onImage,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(DetailTags.DownloadBlockedReason),
                )
            }
        }
        // An unknown size leaves no caption when there is no category either.
        if (caption.isNotEmpty()) {
            Text(
                text = caption,
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.onImage,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(DetailTags.Caption),
            )
        }
        HorizontalFloatingToolbar(expanded = true, modifier = Modifier.testTag(DetailTags.Toolbar)) {
            IconButton(onClick = actions.onShowInfo, modifier = Modifier.testTag(DetailTags.Info)) {
                Icon(AppIcons.Info.regular, contentDescription = stringResource(R.string.details_info))
            }
            // The shared toggle on a surface: no container in either state, coral filled heart when on.
            FavouriteToggle(
                checked = favourite,
                onCheckedChange = { actions.onToggleFavourite() },
                hazeState = null,
                modifier = Modifier.testTag(DetailTags.Favourite),
            )
            IconButton(onClick = actions.onAddToCollection, modifier = Modifier.testTag(DetailTags.Collection)) {
                Icon(AppIcons.Collections.regular, contentDescription = stringResource(R.string.details_collection_add))
            }
            if (primary.showsDownload) {
                DownloadActionButton(
                    ui = download,
                    onClick = actions.onDownloadClick,
                    onCancel = actions.onCancelDownload,
                    enabled = primary.access != DownloadAccess.Resolving || download.phase != DownloadPhase.Idle,
                )
            } else {
                OpenSourceButton(providerName = primary.providerName, onClick = actions.onOpenSource)
            }
        }
    }
}

/** Why saving is not offered, for providers whose terms refuse it; null when nothing needs saying. */
@StringRes
fun downloadBlockedReasonRes(access: DownloadAccess): Int? = when (access) {
    DownloadAccess.PendingPermission -> R.string.details_download_pending_permission
    DownloadAccess.DisplayOnly -> R.string.details_download_display_only
    DownloadAccess.ItemNotOffered -> R.string.details_download_item_not_offered
    DownloadAccess.Unavailable, DownloadAccess.Allowed, DownloadAccess.Resolving -> null
}

/**
 * The toolbar's primary action when saving is not allowed: the wallpaper's page at its provider.
 * The visible label is short ("Open page") so it fits beside three icon buttons on a phone with any
 * provider name; the accessible name starts with that label and adds the provider ("Open page on
 * <provider>"), so voice control users can say what they see (WCAG 2.5.3).
 */
@Composable
private fun OpenSourceButton(providerName: String, onClick: () -> Unit) {
    val description = stringResource(R.string.details_open_page_on, providerName)
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.testTag(DetailTags.OpenSource).semantics { contentDescription = description },
    ) {
        Icon(AppIcons.OpenSource.regular, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Text(
            text = stringResource(R.string.details_open_page),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = ButtonDefaults.IconSpacing).clearAndSetSemantics {},
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DownloadProgressLine(download: DownloadUi) {
    val modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.space8)
    // On-image roles: the line sits on the dark scrim over the picture in every theme.
    val onImage = AppTheme.colors.onImage
    val onImageTrack = onImage.copy(alpha = 0.24f)
    when (download.phase) {
        DownloadPhase.Downloading -> {
            val progress = download.progress
            if (progress != null) {
                val animated by animateProgress(progress)
                LinearWavyProgressIndicator(progress = { animated }, modifier = modifier, color = onImage, trackColor = onImageTrack)
            } else {
                LinearWavyProgressIndicator(modifier = modifier, color = onImage, trackColor = onImageTrack)
            }
        }
        DownloadPhase.Queued, DownloadPhase.Saving -> LinearWavyProgressIndicator(modifier = modifier, color = onImage, trackColor = onImageTrack)
        else -> Unit
    }
}
