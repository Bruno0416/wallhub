package io.github.bruno0416.app.app.bootstrap

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import io.github.bruno0416.app.features.settings.domain.RedirectReceiver

/**
 * Enables [OAuthRedirectActivity] only while an authorization is pending. The manifest declares
 * it disabled (and variants where no sign-in can exist do not declare it at all); the setting persists across process death, so a redirect that arrives after the
 * process was killed still reaches this build. Debug, review and release builds share the
 * redirect scheme: only the build waiting for a redirect answers it, so another installed build
 * cannot consume it silently (and no chooser appears).
 */
class OAuthRedirectReceiver(private val context: Context) : RedirectReceiver {
    override fun setEnabled(enabled: Boolean) {
        val component = ComponentName(context, OAuthRedirectActivity::class.java)
        val wanted = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        val pm = context.packageManager
        try {
            if (pm.getComponentEnabledSetting(component) == wanted) return
            pm.setComponentEnabledSetting(component, wanted, PackageManager.DONT_KILL_APP)
        } catch (e: IllegalArgumentException) {
            // The variant has no redirect activity (no sign-in can exist there): nothing to enable.
            Log.w(TAG, "OAuth redirect activity not declared in this build", e)
        }
    }

    private companion object {
        const val TAG = "OAuthRedirect"
    }
}
