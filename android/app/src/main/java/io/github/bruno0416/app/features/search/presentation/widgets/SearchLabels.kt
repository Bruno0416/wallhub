package io.github.bruno0416.app.features.search.presentation.widgets

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.shared.components.ErrorUiKind

@StringRes
internal fun SortKey.labelRes(): Int = when (this) {
    SortKey.Relevance -> R.string.search_sort_relevance
    SortKey.DateAdded -> R.string.search_sort_date_added
    SortKey.Views -> R.string.search_sort_views
    SortKey.Favorites -> R.string.search_sort_favourites
    SortKey.Toplist -> R.string.search_sort_toplist
    SortKey.Random -> R.string.search_sort_random
    SortKey.HighestRated -> R.string.search_sort_highest_rated
    SortKey.Downloads -> R.string.search_sort_downloads
    SortKey.Oldest -> R.string.search_sort_oldest
}

internal fun SortKey.icon(): ImageVector = when (this) {
    SortKey.Relevance -> AppIcons.Search.regular
    SortKey.DateAdded -> AppIcons.Date.regular
    SortKey.Views -> AppIcons.Views.regular
    SortKey.Favorites -> AppIcons.Favourite.regular
    SortKey.Toplist -> AppIcons.Toplist.regular
    SortKey.Random -> AppIcons.Random.regular
    SortKey.HighestRated -> AppIcons.HighestRated.regular
    SortKey.Downloads -> AppIcons.Download.regular
    SortKey.Oldest -> AppIcons.Date.regular
}

@StringRes
internal fun TimeRange.labelRes(): Int = when (this) {
    TimeRange.Day -> R.string.search_range_day
    TimeRange.ThreeDays -> R.string.search_range_three_days
    TimeRange.Week -> R.string.search_range_week
    TimeRange.Month -> R.string.search_range_month
    TimeRange.ThreeMonths -> R.string.search_range_three_months
    TimeRange.SixMonths -> R.string.search_range_six_months
    TimeRange.Year -> R.string.search_range_year
}

@StringRes
internal fun WallpaperCategory.labelRes(): Int = when (this) {
    WallpaperCategory.General -> R.string.search_category_general
    WallpaperCategory.Anime -> R.string.search_category_anime
    WallpaperCategory.People -> R.string.search_category_people
}

@StringRes
internal fun ContentRating.labelRes(): Int = when (this) {
    ContentRating.Safe -> R.string.search_rating_safe
    ContentRating.Sketchy -> R.string.search_rating_sketchy
    ContentRating.Restricted -> R.string.search_rating_mature
}

@StringRes
internal fun OrientationFilter.labelRes(): Int = when (this) {
    OrientationFilter.Portrait -> R.string.search_orientation_portrait
    OrientationFilter.Landscape -> R.string.search_orientation_landscape
    OrientationFilter.Square, OrientationFilter.Any -> R.string.search_orientation_any
}

@StringRes
internal fun FileType.labelRes(): Int = when (this) {
    FileType.Png -> R.string.search_file_type_png
    FileType.Jpeg -> R.string.search_file_type_jpg
}

internal fun ErrorKind.toUiKind(): ErrorUiKind = when (this) {
    ErrorKind.Offline, ErrorKind.Timeout, ErrorKind.ConnectionFailure -> ErrorUiKind.Offline
    ErrorKind.RateLimited -> ErrorUiKind.RateLimited
    ErrorKind.InvalidApiKey, ErrorKind.AuthenticationRequired -> ErrorUiKind.AuthRequired
    else -> ErrorUiKind.Generic
}

@Composable
internal fun SortKey.label(): String = stringResource(labelRes())
