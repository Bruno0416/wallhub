package io.github.bruno0416.app.core.platform

import android.system.ErrnoException
import android.system.OsConstants
import io.github.bruno0416.app.core.model.ErrorKind
import java.io.IOException

/**
 * Typed failure of a platform adapter. [kind] is the engine [ErrorKind] the data layer surfaces;
 * the message is a fixed, non-sensitive code (never a path, URI or secret).
 */
class PlatformException(val kind: ErrorKind, message: String, cause: Throwable? = null) :
    Exception(message, cause)

internal object FailureClassifier {
    /** Maps a storage failure to [ErrorKind.InsufficientSpace] or [ErrorKind.StorageFailure]. */
    fun classify(error: Throwable): ErrorKind {
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 8) {
            if (current is ErrnoException && current.errno == OsConstants.ENOSPC) return ErrorKind.InsufficientSpace
            if (current is IOException && isNoSpaceMessage(current.message)) return ErrorKind.InsufficientSpace
            current = current.cause
            depth++
        }
        return ErrorKind.StorageFailure
    }

    fun isNoSpaceMessage(message: String?): Boolean {
        val text = message ?: return false
        return text.contains("ENOSPC") || text.contains("No space left", ignoreCase = true)
    }
}
