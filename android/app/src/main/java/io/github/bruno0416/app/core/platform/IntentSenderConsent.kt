package io.github.bruno0416.app.core.platform

import android.content.IntentSender
import androidx.activity.result.IntentSenderRequest
import io.github.bruno0416.app.core.downloads.ConsentRequest

/** Android implementation of [ConsentRequest]: a system consent dialog behind an [IntentSender]. */
class IntentSenderConsent(val intentSender: IntentSender) : ConsentRequest

/** Builds the launcher request for a consent created by the platform layer. */
fun ConsentRequest.toIntentSenderRequest(): IntentSenderRequest {
    require(this is IntentSenderConsent) { "Unsupported consent request: ${this::class.java.name}" }
    return IntentSenderRequest.Builder(intentSender).build()
}
