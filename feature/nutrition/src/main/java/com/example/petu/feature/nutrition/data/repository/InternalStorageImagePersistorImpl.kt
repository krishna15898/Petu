package com.example.petu.feature.nutrition.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.example.petu.feature.nutrition.domain.repository.ImagePersistor
import com.example.petu.core.common.PetuDiagnostics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

class InternalStorageImagePersistorImpl @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ImagePersistor {

    override suspend fun saveImage(imageBitmap: Bitmap): String? {
        // All file operations should happen on the IO dispatcher
        return withContext(Dispatchers.IO) {
            val filename = "meal_${System.currentTimeMillis()}.jpg"
            try {
                val imagesDir = File(context.filesDir, "images")
                if (!imagesDir.exists()) {
                    imagesDir.mkdir()
                }
                val file = File(imagesDir, filename)
                val outputStream = FileOutputStream(file)
                imageBitmap.compress(Bitmap.CompressFormat.JPEG, 90, outputStream)
                outputStream.flush()
                outputStream.close()
                filename // Return the filename on success
            } catch (e: Exception) {
                PetuDiagnostics.failure("nutrition.images", "save_failed", e)
                null // Return null on failure
            }
        }
    }
}