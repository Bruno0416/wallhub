package io.github.bruno0416.app.app.bootstrap

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Receives the browser's OAuth redirect (private-use scheme, ADR-0027), hands the URI to the
 * engine through [AppContainer.authorizationCallbacks] and returns to the app. It shows nothing,
 * keeps no state and never logs the URI (it carries the authorization code).
 */
class OAuthRedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString
        if (savedInstanceState == null && uri != null) {
            (application as App).container.authorizationCallbacks.deliver(uri)
        }
        // Back to the app; clearing the top closes the Custom Tab that sat above it.
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }
}
