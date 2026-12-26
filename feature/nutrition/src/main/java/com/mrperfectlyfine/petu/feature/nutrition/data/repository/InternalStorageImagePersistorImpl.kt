package com.mrperfectlyfine.petu.feature.nutrition.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.ImagePersistor
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import com.mrperfectlyfine.petu.feature.nutrition.util.MealPhotoStaging
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InternalStorageImagePersistorImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val backupStateGate: BackupStateGate,
) : ImagePersistor {

    override suspend fun saveImage(imageBitmap: Bitmap): String? = backupStateGate.withStableState {
        var promoted: File? = null
        try {
            withContext(Dispatchers.IO) {
                val staged = MealPhotoStaging.newFile(context.cacheDir)
                val marker = MealPhotoStaging.marker(context.noBackupFilesDir, staged)
                val file = MealPhotoStaging.destination(imagesDir(), staged)
                try {
                    staged.outputStream().use { output ->
                        if (!imageBitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
                            throw IOException("Meal photo encoding failed")
                        }
                    }
                    imagesDir().mkdirs()
                    marker.parentFile!!.mkdirs()
                    if (staged.length() == 0L || file.exists() || !marker.createNewFile()) {
                        throw IOException("Meal photo storage failed")
                    }
                    if (!staged.renameTo(file)) {
                        marker.delete()
                        throw IOException("Meal photo promotion failed")
                    }
                    promoted = file
                    file.name
                } finally {
                    staged.delete()
                }
            }
        } catch (cancelled: CancellationException) {
            // Prompt cancellation can discard the IO result before any caller sees it.
            withContext(NonCancellable + Dispatchers.IO) { promoted?.delete() }
            throw cancelled
        } catch (e: Exception) {
            PetuDiagnostics.failure("nutrition.images", "save_failed", e)
            null
        }
    }

    override fun getImageFile(filename: String): File? {
        if (filename.isBlank() || filename != File(filename).name) return null
        return File(imagesDir(), filename).takeIf { it.isFile }
    }

    private fun imagesDir(): File = File(context.filesDir, "images")
}
