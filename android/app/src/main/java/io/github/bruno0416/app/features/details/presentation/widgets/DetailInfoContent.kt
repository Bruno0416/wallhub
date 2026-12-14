package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.image.EngineAsyncImage
import io.github.bruno0416.app.core.image.EngineImage
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.DuplicateSource
import io.github.bruno0416.app.core.model.FitClass
import io.github.bruno0416.app.core.model.Tag
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.details.presentation.state.DetailUiState
import io.github.bruno0416.app.features.details.presentation.state.MetadataState
import io.github.bruno0416.app.shared.components.SectionHeader
import io.github.bruno0416.app.shared.formatting.formatCompactCount
import io.github.bruno0416.app.shared.formatting.formatDate
import io.github.bruno0416.app.shared.formatting.formatFileSize
import io.github.bruno0416.app.shared.formatting.formatResolution

/** Callbacks of the info sheet. */
class DetailInfoActions(
    val onOpenSource: (String?) -> Unit,
    val onCopyLink: () -> Unit,
    /** Searches the tag (name and provider id) in the wallpaper's provider; null keeps tags as labels. */
    val onOpenTag: ((Tag) -> Unit)?,
    val onRetryMetadata: () -> Unit,
    /** Hides the tag from this provider's feeds; null offers no hide action. */
    val onHideTag: ((Tag) -> Unit)? = null,
    /**
     * Searches the wallpaper's provider by the selected colours (`0xRRGGBB`, one for a colour
     * search, 2 to 5 for a palette search); null keeps the swatches as plain labels.
     */
    val onFindColours: ((List<Int>) -> Unit)? = null,
    /** Selects or deselects a swatch for [onFindColours]. */
    val onToggleColour: (Int) -> Unit = {},
    /** Opens wallpapers similar to this one; null hides the action. */
    val onOpenSimilar: (() -> Unit)? = null,
    /** Opens a wallpaper of the library (a duplicate hint). */
    val onOpenWallpaper: (WallpaperSummary) -> Unit = {},
)

/**
 * Body of the details sheet: provider and uploader, the fit on this screen, facts from the summary
 * at once, the source's credits and licence when it publishes them, tones, the selectable palette,
 * then tags from the detail request (own loading and error state), and the provider links.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailInfoContent(
    state: DetailUiState,
    actions: DetailInfoActions,
    modifier: Modifier = Modifier,
) {
    val summary = state.summary
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(DetailTags.InfoSheet)
            .verticalScroll(rememberScrollState())
            .padding(bottom = Dimens.space24),
    ) {
        Text(
            text = stringResource(R.string.details_info),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8),
        )
        AttributionBlock(state)
        // The fit comes right after the provider: it answers "will it look good on my screen?".
        state.fit?.let { FitCard(it) }
        if (state.duplicates.isNotEmpty()) DuplicatesNotice(state, actions)
        FactsRow(summary)
        state.attribution?.let { CreditsSection(it, onOpenLink = { url -> actions.onOpenSource(url) }) }
        if (state.tones.isNotEmpty()) TonesSection(state.tones)
        if (state.colours.isNotEmpty()) {
            PaletteSection(
                colours = state.colours,
                estimated = state.coloursEstimated,
                selected = state.selectedColours,
                limit = state.colourLimit,
                onToggle = actions.onToggleColour,
                onFindSimilar = actions.onFindColours,
            )
        }
        if (state.showsTags) TagsSection(state, actions)
        summary.sourceUrl?.takeIf { it.isNotEmpty() }?.let { source ->
            Text(
                text = stringResource(R.string.details_source) + ": " + source,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { actions.onOpenSource(source) }
                    .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space12),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin, vertical = Dimens.space12),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = { actions.onOpenSource(null) }, modifier = Modifier.weight(1f)) {
                Icon(AppIcons.OpenSource.regular, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.details_open_source, state.providerName),
                    modifier = Modifier.padding(start = Dimens.space8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = actions.onCopyLink) {
                Icon(AppIcons.Copy.regular, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.details_copy_link), modifier = Modifier.padding(start = Dimens.space8))
            }
        }
        // Saving is not offered for this source: say why next to its page.
        downloadBlockedReasonRes(state.downloadAccess)?.let { reason ->
            Text(
                text = stringResource(reason),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Dimens.screenMargin).padding(bottom = Dimens.space8),
            )
        }
        actions.onOpenSimilar?.takeIf { state.canSearchSimilar }?.let { openSimilar ->
            OutlinedButton(
                onClick = openSimilar,
                modifier = Modifier.padding(horizontal = Dimens.screenMargin).testTag(DetailTags.Similar),
            ) {
                Icon(AppIcons.Search.regular, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.details_similar), modifier = Modifier.padding(start = Dimens.space8))
            }
        }
        Text(
            text = stringResource(R.string.details_provider_id, state.providerName, summary.key.externalId),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.screenMargin),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun Long.toQuantity(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

@Composable
private fun FactsRow(summary: WallpaperSummary) {
    val facts = buildList {
        // Unknown sizes (0 x 0) and file sizes are not facts: they are left out, never shown as 0.
        if (summary.width > 0 && summary.height > 0) {
            add(AppIcons.Resolution.filled to formatResolution(summary.width, summary.height))
        }
        val type = fileTypeLabel(summary.mime)
        val size = summary.fileSize?.takeIf { it > 0 }?.let { formatFileSize(it) }
        val typeAndSize = listOfNotNull(type, size).joinToString(" · ")
        if (typeAndSize.isNotEmpty()) add(AppIcons.Image.filled to typeAndSize)
        val rating = stringResource(summary.rating.labelRes())
        val ratingAndCategory = listOfNotNull(rating, summary.category?.let { stringResource(it.labelRes()) }).joinToString(" · ")
        add(AppIcons.ContentRating.filled to ratingAndCategory)
        summary.views?.let {
            add(AppIcons.Views.filled to pluralStringResource(R.plurals.details_views_count, it.toQuantity(), formatCompactCount(it)))
        }
        summary.favorites?.let {
            add(
                AppIcons.Favourite.filled to
                    pluralStringResource(R.plurals.details_favourites_count, it.toQuantity(), formatCompactCount(it)),
            )
        }
        summary.createdAt?.let { add(AppIcons.Date.filled to stringResource(R.string.details_added_on, formatDate(it))) }
    }
    FlowRow(
        modifier = Modifier.padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space16),
        verticalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        facts.forEach { (icon, text) -> Fact(icon, text) }
    }
}

@Composable
private fun Fact(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Provider of origin, uploader and source when present, and the provider's content notice. */
@Composable
private fun AttributionBlock(state: DetailUiState) {
    val uploader = (state.metadata as? MetadataState.Loaded)?.detail?.uploader?.takeIf { it.isNotEmpty() }
    Column(
        modifier = Modifier.padding(horizontal = Dimens.screenMargin).testTag(DetailTags.Attribution),
        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        Text(
            text = stringResource(R.string.details_from_provider, state.providerName),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        uploader?.let {
            Text(
                text = stringResource(R.string.details_uploaded_by, it),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.contentNotice?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Quiet notice that a byte-identical file is already in the library; tapping a hint opens it. Nothing is hidden or merged. */
@Composable
private fun DuplicatesNotice(state: DetailUiState, actions: DetailInfoActions) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space12)
            .testTag(DetailTags.Duplicates),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(vertical = Dimens.space8)) {
            Text(
                text = stringResource(R.string.details_duplicates_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = Dimens.space16, vertical = Dimens.space4),
            )
            state.duplicates.forEach { hint ->
                val source = stringResource(hint.source.labelRes())
                val provider = hint.summary.key.providerId.replaceFirstChar { it.uppercase() }
                val description = stringResource(R.string.details_duplicate_cd, source, provider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { actions.onOpenWallpaper(hint.summary) }
                        .semantics { contentDescription = description }
                        .padding(horizontal = Dimens.space16, vertical = Dimens.space4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
                ) {
                    EngineAsyncImage(
                        image = EngineImage.thumbnailOf(hint.summary),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp).clip(MaterialTheme.shapes.small),
                    )
                    Text(
                        text = stringResource(R.string.details_duplicate_source, source, provider),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@StringRes
internal fun DuplicateSource.labelRes(): Int = when (this) {
    DuplicateSource.Favorite -> R.string.details_duplicate_favourites
    DuplicateSource.Folder -> R.string.details_duplicate_collection
    DuplicateSource.Download -> R.string.details_duplicate_downloads
}

/** Short file-type label from a MIME type: `image/jpeg` is `JPEG`, `image/png` is `PNG`. */
fun fileTypeLabel(mime: String?): String? = mime?.substringAfter('/', "")?.takeIf { it.isNotEmpty() }?.uppercase()

@StringRes
internal fun ContentRating.labelRes(): Int = when (this) {
    ContentRating.Safe -> R.string.details_rating_safe
    ContentRating.Sketchy -> R.string.details_rating_sketchy
    ContentRating.Restricted -> R.string.details_rating_restricted
}

@StringRes
internal fun WallpaperCategory.labelRes(): Int = when (this) {
    WallpaperCategory.General -> R.string.details_category_general
    WallpaperCategory.Anime -> R.string.details_category_anime
    WallpaperCategory.People -> R.string.details_category_people
}

@StringRes
internal fun FitClass.labelRes(): Int = when (this) {
    FitClass.Perfect -> R.string.details_fit_perfect
    FitClass.Excellent -> R.string.details_fit_excellent
    FitClass.Compatible -> R.string.details_fit_compatible
    FitClass.Flexible -> R.string.details_fit_flexible
    FitClass.Any -> R.string.details_fit_any
}
