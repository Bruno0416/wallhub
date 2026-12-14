package io.github.bruno0416.app.core.platform

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle

/** Opens web links in the user's browser. Only http(s) is ever launched. */
interface ExternalLinks {
    /** True when a browser was started; false for a rejected URL or when no app can handle it. */
    fun open(url: String): Boolean
}

class AndroidExternalLinks(private val context: Context) : ExternalLinks {
    override fun open(url: String): Boolean {
        if (!isWebUrl(url)) return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    companion object {
        /** Pure check: absolute http or https URL with a host. */
        fun isWebUrl(url: String): Boolean {
            val uri = try {
                java.net.URI(url.trim())
            } catch (e: java.net.URISyntaxException) {
                return false
            }
            return (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) && !uri.host.isNullOrEmpty()
        }
    }
}

/** Copies plain text (links) to the system clipboard. */
interface ClipboardHelper {
    fun copy(label: String, text: String): Boolean
}

class AndroidClipboardHelper(context: Context) : ClipboardHelper {
    private val manager = context.applicationContext.getSystemService(ClipboardManager::class.java)

    override fun copy(label: String, text: String): Boolean {
        val clip = ClipData.newPlainText(label, text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // A public URL is not sensitive: let the system show the preview.
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)
            }
        }
        return try {
            manager.setPrimaryClip(clip)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
