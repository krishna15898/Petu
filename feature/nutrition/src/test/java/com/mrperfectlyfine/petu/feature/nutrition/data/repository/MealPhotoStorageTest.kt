package com.mrperfectlyfine.petu.feature.nutrition.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.util.MealPhotoStaging
import java.io.File
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class MealPhotoStorageTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test fun startupCleansOnlyStaleOwnedPhotos() {
        val cache = context.cacheDir
        val old = listOf("petu_1700000000000.jpg", "petu_capture_${UUID.randomUUID()}.jpg",
            "petu_capture_${UUID.randomUUID()}_${UUID.randomUUID()}.jpg").map { File(cache, it) }
        val keep = listOf(MealPhotoStaging.newFile(cache), File(cache, "petu_capture_gallery.jpg"),
            File(cache, "unrelated.jpg"), File(cache, "petu_1.jpg"))
        (old + keep).forEach { it.writeText("synthetic") }
        MealPhotoStaging.cleanAbandoned(cache)
        assertTrue(old.none { it.exists() })
        assertTrue(keep.all { it.readText() == "synthetic" })
    }

    @Test fun failedOrEmptyCompressionPublishesNothing() = runBlocking {
        val store = InternalStorageImagePersistorImpl(context, BackupStateGate(context))
        val bitmap = mock<Bitmap>()
        whenever(bitmap.compress(any(), any(), any())).thenAnswer {
            it.getArgument<OutputStream>(2).write(1)
            false
        }.thenReturn(true)
        val before = context.cacheDir.list().orEmpty().toSet()
        assertNull(store.saveImage(bitmap))
        assertNull(store.saveImage(bitmap))
        assertTrue(File(context.filesDir, "images").list().orEmpty().isEmpty())
        assertEquals(before, context.cacheDir.list().orEmpty().toSet())
    }

    @Test fun completedEncodingMovesOutOfCache() = runBlocking {
        val store = InternalStorageImagePersistorImpl(context, BackupStateGate(context))
        val bitmap = mock<Bitmap>()
        whenever(bitmap.compress(any(), any(), any())).thenAnswer {
            it.getArgument<OutputStream>(2).write(byteArrayOf(1, 2, 3))
            true
        }
        val filename = requireNotNull(store.saveImage(bitmap))
        assertArrayEquals(byteArrayOf(1, 2, 3), requireNotNull(store.getImageFile(filename)).readBytes())
        assertTrue(context.cacheDir.list().orEmpty().none { it.startsWith("petu_capture_") })
    }
}
