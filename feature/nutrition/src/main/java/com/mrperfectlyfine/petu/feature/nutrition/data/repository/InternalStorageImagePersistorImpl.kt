package com.mrperfectlyfine.petu.feature.nutrition.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.ImagePersistor
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InternalStorageImagePersistorImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val backupStateGate: BackupStateGate,
) : ImagePersistor {

    override suspend fun saveImage(imageBitmap: Bitmap): String? = backupStateGate.withStableState {
        withContext(Dispatchers.IO) {
        val filename = "meal_${UUID.randomUUID()}.jpg"
        try {
            val imagesDir = imagesDir().apply { mkdirs() }
            val file = File(imagesDir, filename)
            FileOutputStream(file).use { output ->
                imageBitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
                output.flush()
            }
            filename
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            PetuDiagnostics.failure("nutrition.images", "save_failed", e)
            null
        }
        }
    }

    override fun getImageFile(filename: String): File? {
        if (filename.isBlank() || filename != File(filename).name) return null
        return File(imagesDir(), filename).takeIf { it.isFile }
    }

    private fun imagesDir(): File = File(context.filesDir, "images")
}
