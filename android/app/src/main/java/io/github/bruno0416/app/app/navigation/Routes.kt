package io.github.bruno0416.app.app.navigation

import androidx.navigation3.runtime.NavKey
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.explore.presentation.screen.RESULTS_HERO_ORIGIN
import kotlinx.serialization.Serializable

/**
 * Every destination of the app as a saveable Navigation 3 key. Features never see these types:
 * they expose a `XxxRoute(...)` with plain callbacks, and `AppEntries.kt` maps callbacks to
 * pushes of these keys.
 */

/** Which section of the Library tab opens first (drawer shortcuts choose it). */
@Serializable
enum class LibrarySection { Favourites, Collections, Downloads }

/** Tab root: the active provider's feed. */
@Serializable
data object Explore : NavKey

/** Tab root: favourites, collections and downloads. */
@Serializable
data class Library(val section: LibrarySection = LibrarySection.Favourites) : NavKey

/** Search form and results of the active provider. */
@Serializable
data object Search : NavKey

/**
 * Wallpapers of one fixed [query] of [providerId] (a tag, a colour, "similar to"), in Explore's
 * grid. [title] says what the results are of.
 */
@Serializable
data class WallpaperResults(val providerId: ProviderId, val query: SearchQuery, val title: String) : NavKey {
    /** Hero scope of these results' tiles. */
    val heroOrigin: String get() = RESULTS_HERO_ORIGIN
}

/** Wallpaper viewer; the summary lets the screen render before the detail call returns;
 * [origin] scopes the hero key to the tile it came from (see `HeroKeys`). */
@Serializable
data class WallpaperDetail(
    val summary: WallpaperSummary,
    val origin: String = "",
    /** Id in `AppContainer.sequences` of the session that opened it; after process death it no longer resolves and the detail shows its wallpaper alone. */
    val sequenceId: String? = null,
) : NavKey

@Serializable
data class CollectionDetail(val folderId: Long, val name: String) : NavKey

@Serializable
data object Settings : NavKey

@Serializable
data class ProviderSettings(val providerId: ProviderId) : NavKey

@Serializable
data object About : NavKey

@Serializable
data object Storage : NavKey

/** About > Privacy policy: the bundled policy as a reading page. */
@Serializable
data object PrivacyPolicy : NavKey

/** About > Open-source licences: every bundled component. */
@Serializable
data object OpenSourceLicences : NavKey

/** One component of the licence inventory, by [name] and [version]. */
@Serializable
data class LicenceDetail(val name: String, val version: String) : NavKey

/** Settings → Hidden tags: the list of tags whose wallpapers are left out of remote feeds. */
@Serializable
data object HiddenTags : NavKey

/** The two top-level tabs; each owns a back stack that survives switching tabs. */
enum class TopLevelTab(val root: NavKey) {
    Explore(io.github.bruno0416.app.app.navigation.Explore),
    Library(io.github.bruno0416.app.app.navigation.Library()),
    ;

    companion object {
        /** The tab whose root type [key] is, or null for pushed destinations. */
        fun rootOf(key: NavKey): TopLevelTab? = when (key) {
            is io.github.bruno0416.app.app.navigation.Explore -> Explore
            is io.github.bruno0416.app.app.navigation.Library -> Library
            else -> null
        }
    }
}
