package io.github.bruno0416.app.shared.errors

import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.shared.components.ErrorUiKind

/** Maps an engine error to the user-facing category shown by `ErrorState`. */
fun ErrorKind.toErrorUiKind(): ErrorUiKind = when (this) {
    ErrorKind.Offline, ErrorKind.Timeout, ErrorKind.ConnectionFailure -> ErrorUiKind.Offline
    ErrorKind.RateLimited -> ErrorUiKind.RateLimited
    ErrorKind.AuthenticationRequired, ErrorKind.InvalidApiKey -> ErrorUiKind.AuthRequired
    ErrorKind.NotFound -> ErrorUiKind.NotFound
    else -> ErrorUiKind.Generic
}
