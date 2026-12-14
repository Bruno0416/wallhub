package io.github.bruno0416.app.features.hiddentags.presentation.widgets

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.hiddentags.HIDDEN_TAGS_MAX
import io.github.bruno0416.app.core.hiddentags.HIDDEN_TAG_MAX_CHARS
import io.github.bruno0416.app.core.hiddentags.HiddenTagError
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsUiState

@StringRes
private fun HiddenTagError.messageRes(): Int = when (this) {
    HiddenTagError.Empty -> R.string.hidden_tags_error_empty
    HiddenTagError.TooLong -> R.string.hidden_tags_error_too_long
    HiddenTagError.LeadingOperator -> R.string.hidden_tags_error_leading_operator
    HiddenTagError.Invalid -> R.string.hidden_tags_error_invalid
    HiddenTagError.Duplicate -> R.string.hidden_tags_error_duplicate
    HiddenTagError.Full -> R.string.hidden_tags_error_full
    HiddenTagError.NotFound -> R.string.hidden_tags_error_not_found
    HiddenTagError.Failed -> R.string.hidden_tags_error_failed
}

/** Localised message of a hidden-tag error (the limit messages carry their limit). */
fun HiddenTagError.message(resources: Resources): String = when (this) {
    HiddenTagError.TooLong -> resources.getString(messageRes(), HIDDEN_TAG_MAX_CHARS)
    HiddenTagError.Full -> resources.getString(messageRes(), HIDDEN_TAGS_MAX)
    else -> resources.getString(messageRes())
}

/** [message] from a composable. */
@Composable
fun hiddenTagErrorText(error: HiddenTagError): String = error.message(LocalResources.current)

/** "All providers" for an unscoped entry, else the provider's display name. */
@Composable
fun hiddenTagScopeLabel(providerId: ProviderId?, state: HiddenTagsUiState): String =
    providerId?.let(state::scopeName) ?: stringResource(R.string.hidden_tags_scope_all)
