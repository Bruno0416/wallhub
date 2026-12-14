package io.github.bruno0416.app.features.library

import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** Runs `viewModelScope` work eagerly on the test thread. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryMainDispatcherRule : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(UnconfinedTestDispatcher())

    override fun finished(description: Description) = Dispatchers.resetMain()
}

fun testSummary(id: String, provider: String = "wallhaven") = WallpaperSummary(
    key = WallpaperKey(provider, id),
    width = 1080,
    height = 1920,
    rating = ContentRating.Safe,
    thumbUrl = "https://example.test/t/$id.jpg",
    previewUrl = "https://example.test/p/$id.jpg",
    originalUrl = "https://example.test/o/$id.jpg",
    pageUrl = "https://example.test/w/$id",
)

fun testItem(id: String, favourite: Boolean = true, addedAt: Long = 0) =
    LibraryItem(summary = testSummary(id), isFavorite = favourite, addedAt = addedAt)
