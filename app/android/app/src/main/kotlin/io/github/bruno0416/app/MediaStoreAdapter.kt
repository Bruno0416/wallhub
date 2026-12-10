package io.github.bruno0416.app

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Minimal Android storage adapter for downloads (docs/architecture/android-integration.md).
 *
 * Rust streams and verifies the original into a private temp file; this adapter publishes it to
 * MediaStore `Pictures/<app_name>` with IS_PENDING so other apps only see complete files. Needs no
 * storage permission on API 29+ (scoped storage, files owned by the app). Bytes are copied as-is.
 */
class MediaStoreAdapter(private val context: Context) : MethodChannel.MethodCallHandler {
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "publishImage" -> io.execute {
                val outcome = runCatching {
                    publish(
                        call.argument<String>("tempPath") ?: throw IllegalArgumentException("tempPath"),
                        call.argument<String>("displayName") ?: throw IllegalArgumentException("displayName"),
                        call.argument<String>("mime") ?: throw IllegalArgumentException("mime"),
                    )
                }
                main.post {
                    outcome.fold(
                        { uri -> result.success(uri.toString()) },
                        { e -> result.error(errorCode(e), e.javaClass.simpleName, null) },
                    )
                }
            }
            "exists" -> io.execute {
                val uri = call.argument<String>("uri")
                val exists = uri != null && exists(Uri.parse(uri))
                main.post { result.success(exists) }
            }
            "open" -> {
                val uri = call.argument<String>("uri")
                val mime = call.argument<String>("mime") ?: "image/*"
                if (uri == null) {
                    result.error("invalid_input", "uri", null)
                    return
                }
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse(uri), mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    result.success(true)
                } catch (e: android.content.ActivityNotFoundException) {
                    result.success(false)
                }
            }
            else -> result.notImplemented()
        }
    }

    private fun publish(tempPath: String, displayName: String, mime: String): Uri {
        val source = File(tempPath)
        if (!source.isFile) throw IOException("temp file missing")
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/${context.getString(R.string.app_name)}")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("insert failed")
        try {
            resolver.openOutputStream(uri, "w")?.use { out ->
                source.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
            } ?: throw IOException("cannot open output")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun exists(uri: Uri): Boolean = try {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)
            ?.use { it.moveToFirst() } ?: false
    } catch (e: SecurityException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    }

    private fun errorCode(e: Throwable): String {
        val message = e.message.orEmpty()
        return when {
            message.contains("ENOSPC") || message.contains("No space", ignoreCase = true) -> "insufficient_space"
            e is IllegalArgumentException -> "invalid_input"
            else -> "storage_failure"
        }
    }

    private companion object {
        const val CHANNEL = "media_store"
    }
}
