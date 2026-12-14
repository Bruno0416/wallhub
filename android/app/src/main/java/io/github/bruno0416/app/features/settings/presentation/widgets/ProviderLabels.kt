package io.github.bruno0416.app.features.settings.presentation.widgets

import androidx.annotation.StringRes
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.features.settings.domain.ProviderReadiness
import io.github.bruno0416.fluent.icons.IconPair
import java.net.URI

/** Short status of a provider ("Ready", "API key required"…). */
@StringRes
fun ProviderReadiness.labelRes(): Int = when (this) {
    ProviderReadiness.Ready -> R.string.provider_status_ready
    ProviderReadiness.KeyOptional -> R.string.provider_status_key_optional
    ProviderReadiness.SetupNeeded -> R.string.provider_status_setup_needed
}

/** One-line explanation of a status, for the provider screen. */
@StringRes
fun ProviderReadiness.descriptionRes(): Int = when (this) {
    ProviderReadiness.Ready -> R.string.provider_status_ready_body
    ProviderReadiness.KeyOptional -> R.string.provider_status_key_optional_body
    ProviderReadiness.SetupNeeded -> R.string.provider_status_setup_needed_body
}

/** Leading icon of the status row. */
fun ProviderReadiness.icon(): IconPair = when (this) {
    ProviderReadiness.Ready -> AppIcons.Success
    ProviderReadiness.KeyOptional -> AppIcons.ApiKey
    ProviderReadiness.SetupNeeded -> AppIcons.Warning
}

/** What the provider's terms allow for the original file. */
@StringRes
fun DownloadAuthorization.labelRes(): Int = when (this) {
    DownloadAuthorization.Authorized -> R.string.provider_download_authorized
    DownloadAuthorization.DisplayOnly -> R.string.provider_download_display_only
    DownloadAuthorization.PendingPermission -> R.string.provider_download_pending
    DownloadAuthorization.PerItem -> R.string.provider_download_per_item
}

fun DownloadAuthorization.icon(): IconPair = when (this) {
    DownloadAuthorization.Authorized -> AppIcons.Download
    DownloadAuthorization.DisplayOnly -> AppIcons.ViewOnly
    DownloadAuthorization.PendingPermission -> AppIcons.Clock
    DownloadAuthorization.PerItem -> AppIcons.Download
}

/** What a personal key does for a provider; picks the copy of the key panel. */
enum class KeyPurpose {
    /** Optional, and it unlocks ratings that need an account. */
    UnlocksRatings,

    /** Optional; the provider works fully without it. */
    Optional,

    /** Mandatory: nothing is browsable without it. */
    Required,
}

/** Null when the provider takes no key (none, or an account instead). */
fun ProviderDescriptor.keyPurpose(): KeyPurpose? = when (auth) {
    AuthMode.None, AuthMode.OAuthAccount -> null
    AuthMode.RequiredApiKey -> KeyPurpose.Required
    AuthMode.OptionalApiKey -> when {
        capabilities.ratings.any { it.requiresAuth } -> KeyPurpose.UnlocksRatings
        else -> KeyPurpose.Optional
    }
}

/** Page where the user gets a key: the declared help page, else the provider's website. */
fun ProviderDescriptor.keySourceUrl(): String = keyHelpUrl ?: websiteUrl

/** Host of [url] without "www." ("example.com"), or [url] itself when it has no host. */
fun displayHost(url: String): String {
    val host = runCatching { URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: return url
    return host.removePrefix("www.")
}
