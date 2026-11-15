package com.mrperfectlyfine.petu.feature.nutrition.util

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.InternalStorageImagePersistorImpl
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MealPhotoDecoderTest {
    private val context = RuntimeEnvironment.getApplication()
    private val colors = intArrayOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW)

    /** Synthetic labelled quadrants; EXIF is injected without changing the source pixels. */
    private fun photo(orientation: Int): File {
        val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        for (y in 0 until 40) for (x in 0 until 80) bitmap.setPixel(x, y, colors[(y / 20) * 2 + x / 40])
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 100, output)
        bitmap.recycle()
        val jpeg = output.toByteArray()
        val exif = byteArrayOf(0xff.toByte(), 0xe1.toByte(), 0, 34,
            69,120,105,102,0,0, 73,73,42,0,8,0,0,0, 1,0,18,1,3,0,1,0,0,0,
            orientation.toByte(),0,0,0,0,0,0,0)
        return File.createTempFile("meal-orientation-", ".jpg", context.cacheDir).apply {
            writeBytes(jpeg.take(2).toByteArray() + exif + jpeg.drop(2).toByteArray())
        }
    }
    private fun assertCorners(bitmap: Bitmap, indices: List<Int>) {
        val points = listOf(5 to 5, bitmap.width - 6 to 5, 5 to bitmap.height - 6,
            bitmap.width - 6 to bitmap.height - 6)
        points.zip(indices).forEach { (point, index) ->
            val actual = bitmap.getPixel(point.first, point.second)
            val expected = colors[index]
            assertTrue("Red $actual != $expected", kotlin.math.abs(Color.red(actual) - Color.red(expected)) < 20)
            assertTrue("Green $actual != $expected", kotlin.math.abs(Color.green(actual) - Color.green(expected)) < 20)
            assertTrue("Blue $actual != $expected", kotlin.math.abs(Color.blue(actual) - Color.blue(expected)) < 20)
        }
    }
    @Test fun allExifRotationsAndMirrorsAreAppliedExactlyOnceBeforeStorage() = runBlocking {
        val expected = listOf(listOf(0,1,2,3),listOf(1,0,3,2),listOf(3,2,1,0),listOf(2,3,0,1),
            listOf(0,2,1,3),listOf(2,0,3,1),listOf(3,1,2,0),listOf(1,3,0,2))
        val images = InternalStorageImagePersistorImpl(context, BackupStateGate(context))
        for (orientation in 1..8) {
            val source = photo(orientation)
            val before = source.readBytes()
            val bitmap = decodeMealBitmap(context, Uri.fromFile(source))
            assertEquals(if (orientation < 5) 80 else 40, bitmap.width)
            assertEquals(if (orientation < 5) 40 else 80, bitmap.height)
            assertCorners(bitmap, expected[orientation - 1])
            val name = images.saveImage(bitmap)!!
            val saved = decodeMealBitmap(context, Uri.fromFile(images.getImageFile(name)!!))
            assertEquals(bitmap.width, saved.width); assertEquals(bitmap.height, saved.height)
            assertCorners(saved, expected[orientation - 1])
            assertArrayEquals(before, source.readBytes())
            saved.recycle(); bitmap.recycle()
        }
    }
    @Test fun photoWritesNeverOverwriteAnEarlierImage() = runBlocking {
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val images = InternalStorageImagePersistorImpl(context, BackupStateGate(context))
        val names = (1..10).map { images.saveImage(bitmap)!! }
        assertEquals(10, names.toSet().size)
        assertTrue(names.all { images.getImageFile(it)?.isFile == true })
        bitmap.recycle()
    }
}
