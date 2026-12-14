package io.github.bruno0416.app.features.search.presentation.widgets

import io.github.bruno0416.app.shared.components.ActionPill
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.features.search.domain.ActiveTag

object ActiveTagTags {
    const val Chip = "search_active_tag"
    const val PausedNote = "search_suggestions_paused"
}

/**
 * The exact tag the search will use, as a removable chip, with the rule that words and an exact tag
 * are one criterion at a time: typing words replaces the tag, removing it returns to word search.
 */
@Composable
fun ActiveTagSection(tag: ActiveTag, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val name = tag.name.ifBlank { stringResource(R.string.search_active_tag_unnamed) }
    val removeLabel = stringResource(R.string.search_active_tag_remove_cd, name)
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin)) {
        ActionPill(
            label = stringResource(R.string.search_active_tag_label, name),
            onClick = onRemove,
            selected = true,
            leadingIcon = AppIcons.Tag.regular,
            trailingIcon = AppIcons.Close.regular,
            modifier = Modifier.testTag(ActiveTagTags.Chip).semantics { contentDescription = removeLabel },
        )
        Text(
            text = stringResource(R.string.search_active_tag_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Tag suggestions are paused after the provider's rate limit; typing and searching still work. */
@Composable
fun SuggestionsPausedNote(pausedMs: Long, modifier: Modifier = Modifier) {
    val seconds = ((pausedMs + MS_PER_SECOND - 1) / MS_PER_SECOND).toInt().coerceAtLeast(1)
    Text(
        text = stringResource(R.string.search_suggestions_paused, seconds),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin).testTag(ActiveTagTags.PausedNote),
    )
}

private const val MS_PER_SECOND = 1000L
