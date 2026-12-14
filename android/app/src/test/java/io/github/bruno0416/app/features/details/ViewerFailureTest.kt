package io.github.bruno0416.app.features.details

import io.github.bruno0416.app.features.details.domain.DownloadAccess
import io.github.bruno0416.app.features.details.presentation.widgets.ViewerFailure
import io.github.bruno0416.app.features.details.presentation.widgets.viewerFailureOf
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which failure the viewer shows when the picture does not load. */
class ViewerFailureTest {
    @Test
    fun aRetiredProviderShowsTheCalmStateWithoutRetry() {
        // DownloadAccess.of maps "resolved, not in the provider list" to Unavailable.
        assertEquals(ViewerFailure.ProviderUnavailable, viewerFailureOf(DownloadAccess.of(resolved = true, provider = null)))
        assertEquals(ViewerFailure.ProviderUnavailable, viewerFailureOf(DownloadAccess.Unavailable))
    }

    @Test
    fun everyActiveProviderKeepsTheRetryableError() {
        for (access in DownloadAccess.entries - DownloadAccess.Unavailable) {
            assertEquals("$access", ViewerFailure.Retryable, viewerFailureOf(access))
        }
    }

    @Test
    fun aProviderStillBeingReadIsNotTreatedAsRetired() {
        assertEquals(ViewerFailure.Retryable, viewerFailureOf(DownloadAccess.of(resolved = false, provider = null)))
    }
}
