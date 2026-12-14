package io.github.bruno0416.app.shared.errors

import androidx.annotation.StringRes
import io.github.bruno0416.app.R
import io.github.bruno0416.app.core.model.ErrorKind

/** Localised sentence for an engine [ErrorKind]. Internal details never reach the UI. */
@StringRes
fun ErrorKind.messageRes(): Int = when (this) {
    ErrorKind.Offline -> R.string.downloads_error_offline
    ErrorKind.Timeout -> R.string.downloads_error_timeout
    ErrorKind.ConnectionFailure -> R.string.downloads_error_connection
    ErrorKind.RateLimited -> R.string.downloads_error_rate_limited
    ErrorKind.QuotaExhausted -> R.string.error_quota_exhausted
    ErrorKind.InvalidApiKey -> R.string.downloads_error_invalid_api_key
    ErrorKind.AuthenticationRequired -> R.string.downloads_error_auth_required
    ErrorKind.ContentRestricted -> R.string.downloads_error_restricted
    ErrorKind.NotFound -> R.string.downloads_error_not_found
    ErrorKind.InvalidResponse -> R.string.downloads_error_invalid_response
    ErrorKind.DatabaseFailure -> R.string.downloads_error_database
    ErrorKind.StorageFailure -> R.string.downloads_error_storage
    ErrorKind.InsufficientSpace -> R.string.downloads_error_insufficient_space
    ErrorKind.DownloadInterrupted -> R.string.downloads_error_interrupted
    ErrorKind.IntegrityFailure -> R.string.downloads_error_integrity
    ErrorKind.DownloadNotAuthorized -> R.string.error_download_not_authorized
    ErrorKind.UnsupportedCapability,
    ErrorKind.InvalidQuery,
    ErrorKind.InvalidInput,
    ErrorKind.AlreadyExists,
    ErrorKind.Cancelled,
    ErrorKind.Unexpected,
    -> R.string.downloads_error_unexpected
}
