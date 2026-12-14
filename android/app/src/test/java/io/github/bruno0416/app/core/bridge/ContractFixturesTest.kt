package io.github.bruno0416.app.core.bridge

import io.github.bruno0416.app.core.model.*
import java.io.File
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Decodes and re-encodes every golden fixture written by the Rust test
 * `rust/crates/engine_jni/tests/fixtures.rs`. A Rust field change not mirrored in `core/model`
 * fails here: decoding is strict (unknown keys fail) and the re-encoded JSON must equal the file.
 */
class ContractFixturesTest {
    private val strict = Json {
        encodeDefaults = true
        explicitNulls = true
        ignoreUnknownKeys = false
    }

    private val dir = File(
        System.getProperty("contract.fixtures.dir")
            ?: error("contract.fixtures.dir is not set (see android/app/build.gradle.kts)"),
    )

    /** Fixture type name (file name up to the first dot) to its Kotlin serializer. */
    private val serializers: Map<String, KSerializer<*>> = mapOf(
        "WallpaperKey" to WallpaperKey.serializer(),
        "WallpaperSummary" to WallpaperSummary.serializer(),
        "SearchQuery" to SearchQuery.serializer(),
        "ScreenSpec" to ScreenSpec.serializer(),
        "Preferences" to Preferences.serializer(),
        "ProviderSettings" to ProviderSettings.serializer(),
        "ProviderInfo" to ProviderInfo.serializer(),
        "ProviderDescriptor" to ProviderDescriptor.serializer(),
        "Capabilities" to Capabilities.serializer(),
        "FeedHandle" to FeedHandle.serializer(),
        "FeedPage" to FeedPage.serializer(),
        "WallpaperDetail" to WallpaperDetail.serializer(),
        "Folder" to Folder.serializer(),
        "LibraryItem" to LibraryItem.serializer(),
        "SearchHistoryEntry" to SearchHistoryEntry.serializer(),
        "DownloadRecord" to DownloadRecord.serializer(),
        "CommitRequest" to CommitRequest.serializer(),
        "DownloadEvent" to DownloadEvent.serializer(),
        "CacheStats" to CacheStats.serializer(),
        "ColorMatch" to ColorMatch.serializer(),
        "FitResult" to FitResult.serializer(),
        "CoreInfo" to CoreInfo.serializer(),
        "InitConfig" to EngineConfig.serializer(),
        "ErrorKind" to ErrorKind.serializer(),
        "DownloadState" to DownloadState.serializer(),
        "SortKey" to SortKey.serializer(),
        "TimeRange" to TimeRange.serializer(),
        "FitClass" to FitClass.serializer(),
        "ColorMatchQuality" to ColorMatchQuality.serializer(),
        "ThemePreference" to ThemePreference.serializer(),
        "GridDensity" to GridDensity.serializer(),
        "DuplicatePolicy" to DuplicatePolicy.serializer(),
        "LibrarySort" to LibrarySort.serializer(),
        "ImageKind" to ImageKind.serializer(),
        "FilterSupport" to FilterSupport.serializer(),
        "PaginationKind" to PaginationKind.serializer(),
        "AuthMode" to AuthMode.serializer(),
        "OrientationFilter" to OrientationFilter.serializer(),
        "FileType" to FileType.serializer(),
        "SortOrder" to SortOrder.serializer(),
        "WallpaperCategory" to WallpaperCategory.serializer(),
        "ContentRating" to ContentRating.serializer(),
        "DownloadEventKind" to DownloadEventKind.serializer(),
        "Catalog" to Catalog.serializer(),
        "DefaultOrientation" to DefaultOrientation.serializer(),
        "DuplicateSource" to DuplicateSource.serializer(),
        "QuotaStatus" to QuotaStatus.serializer(),
        "TagSuggestion" to TagSuggestion.serializer(),
        "SavedSearch" to SavedSearch.serializer(),
        "ProviderSession" to ProviderSession.serializer(),
        "DuplicateHint" to DuplicateHint.serializer(),
        "Attribution" to Attribution.serializer(),
        "LicenseInfo" to LicenseInfo.serializer(),
        "LicenseKind" to LicenseKind.serializer(),
        "ToneClass" to ToneClass.serializer(),
        "PaletteMatch" to PaletteMatch.serializer(),
        "SavedPalette" to SavedPalette.serializer(),
        "HiddenTag" to HiddenTag.serializer(),
        "HiddenTagDraft" to HiddenTagDraft.serializer(),
        "ExclusionStatus" to ExclusionStatus.serializer(),
        "ExclusionMode" to ExclusionMode.serializer(),
        "TagRef" to TagRef.serializer(),
        "DownloadAuthorization" to DownloadAuthorization.serializer(),
        "DownloadAvailability" to DownloadAvailability.serializer(),
        "OAuthClientConfig" to OAuthClientConfig.serializer(),
        "OAuthState" to OAuthState.serializer(),
        "OAuthStatus" to OAuthStatus.serializer(),
        "OAuthStart" to OAuthStart.serializer(),
        "OAuthTokens" to OAuthTokens.serializer(),
        "OAuthPendingFlow" to OAuthPendingFlow.serializer(),
        "AccountProviderInfo" to AccountProviderInfo.serializer(),
        "EngineEvent" to AccountEvent.serializer(),
    )

    private fun fixtures(): List<File> =
        (dir.listFiles { f -> f.extension == "json" } ?: emptyArray()).sortedBy { it.name }

    @Test
    fun fixturesExist() {
        assertTrue("no fixtures in $dir", fixtures().size > 20)
    }

    @Test
    fun everyFixtureHasAKotlinMirror() {
        val unmapped = fixtures().map { it.name.substringBefore('.') }
            .filter { it != "Envelope" && it !in serializers }
        assertEquals("fixtures without a Kotlin model: $unmapped", emptyList<String>(), unmapped)
    }

    @Test
    fun everyFixtureDecodesAndReEncodesIdentically() {
        for (file in fixtures()) {
            val type = file.name.substringBefore('.')
            if (type == "Envelope") continue
            val base = serializers.getValue(type)
            @Suppress("UNCHECKED_CAST")
            val serializer: KSerializer<Any?> =
                (if (file.name.contains(".all.")) ListSerializer(base) else base) as KSerializer<Any?>
            val original: JsonElement = strict.parseToJsonElement(file.readText())
            val decoded = strict.decodeFromJsonElement(serializer, original)
            val reEncoded = strict.encodeToJsonElement(serializer, decoded)
            assertEquals("fixture ${file.name}", original, reEncoded)
        }
    }

    @Test
    fun envelopeFixturesDecodeThroughTheClientDecoder() {
        val ok = Envelope.decode(File(dir, "Envelope.ok.json").readText(), CoreInfo.serializer(), strict)
        assertEquals(CoreInfo(1, 0), ok)
        val cancelled = runCatching {
            Envelope.decode(File(dir, "Envelope.err.json").readText(), CoreInfo.serializer(), strict)
        }.exceptionOrNull() as BridgeException
        assertEquals(ErrorKind.Cancelled, cancelled.kind)
        val retry = runCatching {
            Envelope.decode(File(dir, "Envelope.retry.json").readText(), CoreInfo.serializer(), strict)
        }.exceptionOrNull() as BridgeException
        assertEquals(ErrorKind.RateLimited, retry.kind)
        assertEquals(5000L, retry.retryAfterMs)
    }

    @Test
    fun everyKotlinEnumVariantIsCoveredByAnAllFixture() {
        // Adding a Rust variant makes the .all fixture drift; adding only a Kotlin one is caught
        // here because the lists must match exactly.
        val kotlinEntries = mapOf(
            "ErrorKind" to ErrorKind.entries.map { it.name },
            "DownloadState" to DownloadState.entries.map { it.name },
            "SortKey" to SortKey.entries.map { it.name },
            "TimeRange" to TimeRange.entries.map { it.name },
            "FitClass" to FitClass.entries.map { it.name },
            "FilterSupport" to FilterSupport.entries.map { it.name },
            "DownloadEventKind" to DownloadEventKind.entries.map { it.name },
            "ContentRating" to ContentRating.entries.map { it.name },
            "AuthMode" to AuthMode.entries.map { it.name },
            "ImageKind" to ImageKind.entries.map { it.name },
            "Catalog" to Catalog.entries.map { it.name },
            "DefaultOrientation" to DefaultOrientation.entries.map { it.name },
            "DuplicateSource" to DuplicateSource.entries.map { it.name },
            "LicenseKind" to LicenseKind.entries.map { it.name },
            "ToneClass" to ToneClass.entries.map { it.name },
            "PaletteMatch" to PaletteMatch.entries.map { it.name },
            "DownloadAuthorization" to DownloadAuthorization.entries.map { it.name },
            "DownloadAvailability" to DownloadAvailability.entries.map { it.name },
            "OAuthState" to OAuthState.entries.map { it.name },
        )
        for ((type, names) in kotlinEntries) {
            val raw = strict.parseToJsonElement(File(dir, "$type.all.json").readText())
            val fromFile = (raw as kotlinx.serialization.json.JsonArray).map {
                (it as kotlinx.serialization.json.JsonPrimitive).content
            }
            assertEquals(type, fromFile, names)
        }
    }
}
