package io.github.bruno0416.app.features.settings.data

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import io.github.bruno0416.app.features.settings.domain.AuthorizationBrowser

/**
 * Opens the authorization page in a Custom Tab (the user's browser, never a WebView: RFC 8252),
 * so the app never sees the password. Falls back to any browser when Custom Tabs are missing.
 *
 * The tab is launched from the resumed [activity] when there is one: it then sits on top of the
 * app in the same task, and the redirect activity's `CLEAR_TOP | SINGLE_TOP` return closes it and
 * reuses the existing `MainActivity`. Only without an activity is a new task needed.
 */
class CustomTabsAuthorizationBrowser(
    private val context: Context,
    private val activity: () -> Activity? = { null },
) : AuthorizationBrowser {
    override fun open(url: String): Boolean {
        val uri = url.toUri()
        if (uri.scheme != "https") return false
        val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
        val host = activity()
        if (host == null) tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            tab.launchUrl(host ?: context, uri)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
