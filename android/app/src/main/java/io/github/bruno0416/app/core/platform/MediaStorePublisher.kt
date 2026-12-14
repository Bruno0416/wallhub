package io.github.bruno0416.app.core.platform

import android.app.RecoverableSecurityException
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.bruno0416.app.core.model.ErrorKind
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Outcome of [MediaStorePublisher.delete]. */
sealed interface DeleteResult {
    data object Deleted : DeleteResult

    /** The row no longer exists (already deleted by the user or another app). */
    data object NotFound : DeleteResult

    /**
     * The file is not owned by this app (or ownership was lost, for example after reinstall). The
     * UI launches [intentSender] with `StartIntentSenderForResult` and treats RESULT_OK as deleted.
     */
    class NeedsUserConsent(val intentSender: IntentSender) : DeleteResult

    /** Delete refused and no consent flow is available. */
    data object Denied : DeleteResult
}

/**
 * Publishes verified downloads to the shared gallery and manages the published files.
 * Needs no storage permission on API 29+ (scoped storage, files owned by the app).
 */
interface MediaStorePublisher {
    /**
     * Copies [tempFile] byte for byte into `Pictures/<folder>/[displayName]` with IS_PENDING set
     * during the copy, so other apps never see a partial file. Returns the content Uri string.
     * @throws PlatformException with [ErrorKind.InsufficientSpace], [ErrorKind.StorageFailure] or
     * [ErrorKind.InvalidInput].
     */
    suspend fun publish(tempFile: File, displayName: String, mime: String): String

    /** True when [uri] resolves to a published (not pending) MediaStore row. Never throws. */
    suspend fun exists(uri: String): Boolean

    /** Deletes a file this app published. See [DeleteResult]. Never throws for permission errors. */
    suspend fun delete(uri: String): DeleteResult

    /** Chooser intent that views [uri] in another app (read grant, NEW_TASK). */
    fun openIntent(uri: String, mime: String): Intent

    /** Starts [openIntent]. False when no app can handle it. */
    fun open(uri: String, mime: String): Boolean
}

/** [folder] is the Pictures sub-folder, `BuildConfig.PRODUCT_NAME`, supplied by the composition root. */
class AndroidMediaStorePublisher(
    private val context: Context,
    private val folder: String,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : MediaStorePublisher {

    private val resolver get() = context.contentResolver

    override suspend fun publish(tempFile: File, displayName: String, mime: String): String =
        withContext(io) {
            if (displayName.isBlank() || '/' in displayName || !mime.startsWith("image/")) {
                throw PlatformException(ErrorKind.InvalidInput, "invalid_input")
            }
            if (!tempFile.isFile) throw PlatformException(ErrorKind.StorageFailure, "temp_file_missing")
            findOwnedIdentical(displayName, mime, tempFile.length())?.let { return@withContext it }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$folder")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = try {
                resolver.insert(collection, values)
            } catch (e: Exception) {
                throw PlatformException(FailureClassifier.classify(e), "insert_failed", e)
            } ?: throw PlatformException(ErrorKind.StorageFailure, "insert_failed")
            try {
                resolver.openOutputStream(uri, "w")?.use { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out, COPY_BUFFER) }
                } ?: throw IOException("cannot open output")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri.toString()
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw PlatformException(FailureClassifier.classify(e), "copy_failed", e)
            }
        }

    /**
     * A finished file of this app with the same name, type and size in the app folder, if any. A
     * re-download that would only create a "name (1)" twin reuses it instead (the duplicate
     * policy renames deliberate copies, so an identical name means the same wallpaper). Without a
     * storage permission MediaStore lists only files this install owns, so files left by a previous
     * install stay invisible and still get a twin; that limit is documented in `android-platform.md`.
     */
    private fun findOwnedIdentical(displayName: String, mime: String, size: Long): String? = try {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val path = "${Environment.DIRECTORY_PICTURES}/$folder/"
        val selection = "${MediaStore.Images.Media.DISPLAY_NAME} = ? AND " +
            "${MediaStore.Images.Media.RELATIVE_PATH} = ? AND " +
            "${MediaStore.Images.Media.MIME_TYPE} = ? AND ${MediaStore.Images.Media.SIZE} = ? AND " +
            "${MediaStore.Images.Media.IS_PENDING} = 0"
        resolver.query(
            collection,
            arrayOf(MediaStore.Images.Media._ID),
            selection,
            arrayOf(displayName, path, mime, size.toString()),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) ContentUris.withAppendedId(collection, cursor.getLong(0)).toString() else null
        }
    } catch (e: SecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    override suspend fun exists(uri: String): Boolean = withContext(io) {
        try {
            resolver.query(Uri.parse(uri), arrayOf(MediaStore.MediaColumns.IS_PENDING), null, null, null)
                ?.use { it.moveToFirst() && it.getInt(0) == 0 } ?: false
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    override suspend fun delete(uri: String): DeleteResult = withContext(io) {
        val target = Uri.parse(uri)
        try {
            if (resolver.delete(target, null, null) > 0) DeleteResult.Deleted else DeleteResult.NotFound
        } catch (e: RecoverableSecurityException) {
            // API 29 (and 30+ in some states): the system supplies a consent dialog.
            DeleteResult.NeedsUserConsent(e.userAction.actionIntent.intentSender)
        } catch (e: SecurityException) {
            // Newer releases also throw for rows that no longer exist.
            if (!rowExists(target)) {
                DeleteResult.NotFound
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    DeleteResult.NeedsUserConsent(
                        MediaStore.createDeleteRequest(resolver, listOf(target)).intentSender,
                    )
                }.getOrDefault(DeleteResult.Denied)
            } else {
                DeleteResult.Denied
            }
        } catch (e: IllegalArgumentException) {
            DeleteResult.NotFound
        }
    }

    private fun rowExists(uri: Uri): Boolean = try {
        resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.moveToFirst() } ?: false
    } catch (e: RuntimeException) {
        false
    }

    override fun openIntent(uri: String, mime: String): Intent {
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uri), mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(view, null).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
    }

    override fun open(uri: String, mime: String): Boolean = try {
        context.startActivity(openIntent(uri, mime))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    private companion object {
        const val COPY_BUFFER = 64 * 1024
    }
}
