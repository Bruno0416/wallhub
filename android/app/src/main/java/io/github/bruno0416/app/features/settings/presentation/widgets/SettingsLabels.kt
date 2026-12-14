package io.github.bruno0416.app.features.settings.presentation.widgets

import androidx.annotation.StringRes
import io.github.bruno0416.app.R
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.DuplicatePolicy
import io.github.bruno0416.app.core.model.GridDensity

@StringRes
fun GridDensity.labelRes(): Int = when (this) {
    GridDensity.Compact -> R.string.settings_grid_compact
    GridDensity.Comfortable -> R.string.settings_grid_comfortable
    GridDensity.Large -> R.string.settings_grid_large
}

@StringRes
fun GridDensity.descriptionRes(): Int = when (this) {
    GridDensity.Compact -> R.string.settings_grid_compact_desc
    GridDensity.Comfortable -> R.string.settings_grid_comfortable_desc
    GridDensity.Large -> R.string.settings_grid_large_desc
}

@StringRes
fun DuplicatePolicy.labelRes(): Int = when (this) {
    DuplicatePolicy.Skip -> R.string.settings_duplicates_skip
    DuplicatePolicy.KeepBoth -> R.string.settings_duplicates_keep_both
}

@StringRes
fun DuplicatePolicy.descriptionRes(): Int = when (this) {
    DuplicatePolicy.Skip -> R.string.settings_duplicates_skip_desc
    DuplicatePolicy.KeepBoth -> R.string.settings_duplicates_keep_both_desc
}

@StringRes
fun DefaultOrientation.labelRes(): Int = when (this) {
    DefaultOrientation.Portrait -> R.string.settings_orientation_portrait
    DefaultOrientation.Landscape -> R.string.settings_orientation_landscape
    DefaultOrientation.Square -> R.string.settings_orientation_square
    DefaultOrientation.Any -> R.string.settings_orientation_any
    DefaultOrientation.FitScreen -> R.string.settings_orientation_fit
}

/** User-facing name of a content rating ("Mature" is the adult tier). */
@StringRes
fun ContentRating.labelRes(): Int = when (this) {
    ContentRating.Safe -> R.string.settings_rating_safe
    ContentRating.Sketchy -> R.string.settings_rating_sketchy
    ContentRating.Restricted -> R.string.settings_rating_mature
}

/** Languages offered in the picker: `null` follows the system. */
val LanguageTags: List<String?> = listOf(null, "en", "es")

/** Endonym of a language tag; `null` is resolved by the caller (localised "System"). */
fun languageName(tag: String?): String? = when (tag) {
    "en" -> "English"
    "es" -> "Español"
    else -> null
}
