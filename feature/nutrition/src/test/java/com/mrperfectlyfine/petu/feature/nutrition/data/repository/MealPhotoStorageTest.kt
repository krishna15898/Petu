package com.mrperfectlyfine.petu.feature.nutrition.data.repository

import android.content.Context
import android.graphics.Bitmap
import androidx.room.Room
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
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

    @Test fun cancellationDuringPromotionDoesNotLeaveAnUnclaimedPhoto() = runBlocking {
        val store = InternalStorageImagePersistorImpl(context, BackupStateGate(context))
        val bitmap = mock<Bitmap>()
        val saving = async(start = CoroutineStart.LAZY) { store.saveImage(bitmap) }
        whenever(bitmap.compress(any(), any(), any())).thenAnswer {
            it.getArgument<OutputStream>(2).write(1)
            saving.cancel()
            true
        }
        saving.join()
        assertTrue(saving.isCancelled)
        assertTrue(File(context.filesDir, "images").list().orEmpty().isEmpty())
    }

    @Test fun interruptedHandoffsRespectBothTablesAndDeferOnReadFailure() = runBlocking {
        val gate = BackupStateGate(context)
        val images = File(context.filesDir, "images").apply { mkdirs() }
        fun savePending(entry: File): File {
            val marker = MealPhotoStaging.marker(context.noBackupFilesDir, entry)
            marker.parentFile!!.mkdirs()
            check(marker.createNewFile())
            return MealPhotoStaging.destination(images, entry).apply { writeText("synthetic") }
        }
        fun old() = savePending(File("petu_capture_${UUID.randomUUID()}_${UUID.randomUUID()}.jpg"))
        val logged = old()
        val saved = old()
        val abandoned = old()
        val current = savePending(MealPhotoStaging.newFile(context.cacheDir))
        val unrelated = File(images, "meal_${UUID.randomUUID()}.jpg").apply { writeText("retained") }
        MealPhotoRecovery(context, gate) { error("Synthetic database failure") }.recover()
        assertTrue(abandoned.exists())
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        try {
            db.loggedMealDao().insertLoggedMeal(LoggedMeal(foodName = "Logged", imageFileName = logged.name,
                timestamp = 1234, nutrients = emptyList()))
            db.savedMealDao().insertSavedMeal(SavedMeal(name = "Saved", imageUrl = saved.name,
                nutrients = emptyList(), calories = 0.0, protein = 0.0, carbs = 0.0, fat = 0.0))
            val recovery = MealPhotoRecovery(context, gate) { db.loggedMealDao() }
            repeat(2) { recovery.recover() }
            assertTrue(listOf(logged, saved, current, unrelated).all { it.isFile })
            assertFalse(abandoned.exists())
            assertTrue(MealPhotoStaging.previousMarkers(context.noBackupFilesDir).isEmpty())
        } finally {
            db.close()
        }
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
