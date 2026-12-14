package io.github.bruno0416.app.core.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** Opens Android's own settings pages for this app. */
interface SystemSettings {
    /** The system "App info" page of this app; false when the device offers none. */
    fun openAppDetails(): Boolean
}

class AndroidSystemSettings(private val context: Context) : SystemSettings {
    override fun openAppDetails(): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
