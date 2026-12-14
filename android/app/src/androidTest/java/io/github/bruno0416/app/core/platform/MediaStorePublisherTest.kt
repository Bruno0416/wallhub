package io.github.bruno0416.app.core.platform

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bruno0416.app.core.model.ErrorKind
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class MediaStorePublisherTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val publisher = AndroidMediaStorePublisher(context, folder = "PlatformTest")
    private val published = mutableListOf<String>()
    private lateinit var temp: File
    private val bytes = ByteArray(300_000) { (it % 251).toByte() }

    @Before
    fun setUp() {
        temp = File(context.cacheDir, "pub_${System.nanoTime()}.jpg").apply { writeBytes(bytes) }
    }

    @After
    fun tearDown() {
        runBlocking { published.forEach { publisher.delete(it) } }
        temp.delete()
    }

    @Test
    fun publishExistsDelete() = runBlocking {
        val uri = publisher.publish(temp, "platform_${System.nanoTime()}.jpg", "image/jpeg")
        published += uri
        assertTrue(publisher.exists(uri))
        val copied = context.contentResolver.openInputStream(Uri.parse(uri))!!.use { it.readBytes() }
        assertArrayEquals("bytes copied as-is", bytes, copied)
        context.contentResolver.query(
            Uri.parse(uri),
            arrayOf(MediaStore.MediaColumns.IS_PENDING, MediaStore.MediaColumns.RELATIVE_PATH),
            null,
            null,
            null,
        )!!.use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
            assertTrue(it.getString(1).startsWith("Pictures/PlatformTest"))
        }
        assertEquals(DeleteResult.Deleted, publisher.delete(uri))
        assertFalse(publisher.exists(uri))
        assertEquals(DeleteResult.NotFound, publisher.delete(uri))
    }

    @Test
    fun republishingIdenticalFileReusesTheRowInsteadOfCreatingATwin() = runBlocking {
        val name = "platform_${System.nanoTime()}.jpg"
        val first = publisher.publish(temp, name, "image/jpeg")
        published += first
        val second = publisher.publish(temp, name, "image/jpeg")
        assertEquals("same name, type and size: the existing row is reused", first, second)

        // A different size is another file: it is published as its own row.
        val other = File(context.cacheDir, "pub_other_${System.nanoTime()}.jpg").apply { writeBytes(bytes.copyOf(1_000)) }
        try {
            val third = publisher.publish(other, name, "image/jpeg")
            published += third
            assertFalse(first == third)
        } finally {
            other.delete()
        }
    }

    @Test
    fun pendingRowDoesNotCountAsPublished() = runBlocking {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "pending_${System.nanoTime()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PlatformTest")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = context.contentResolver.insert(collection, values)!!
        try {
            assertFalse("pending row must be hidden", publisher.exists(uri.toString()))
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test
    fun missingTempFileIsTypedStorageFailure() = runBlocking {
        try {
            publisher.publish(File(context.cacheDir, "nope.jpg"), "x.jpg", "image/jpeg")
            fail()
        } catch (e: PlatformException) {
            assertEquals(ErrorKind.StorageFailure, e.kind)
        }
    }

    @Test
    fun invalidNameIsInvalidInput() = runBlocking {
        try {
            publisher.publish(temp, "../x.jpg", "image/jpeg")
            fail()
        } catch (e: PlatformException) {
            assertEquals(ErrorKind.InvalidInput, e.kind)
        }
    }

    @Test
    fun openIntentViewsWithReadGrant() {
        val chooser = publisher.openIntent("content://media/external/images/media/1", "image/jpeg")
        @Suppress("DEPRECATION")
        val inner = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_VIEW, inner.action)
        assertTrue(inner.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }
}
