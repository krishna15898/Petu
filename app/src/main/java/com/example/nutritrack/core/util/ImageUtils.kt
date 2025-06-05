package com.example.nutritrack.core.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ImageUtils {

    fun createImageFile(context: Context, fileExtension: String = ".jpg"): File {
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val imageFileName = "JPEG_${timeStamp}_"
        val storageDir: File? = context.getExternalFilesDir("images") // Or getExternalCacheDir(), or internal storage

        if (storageDir != null && !storageDir.exists()) {
            storageDir.mkdirs()
        }
        return File.createTempFile(
            imageFileName, /* prefix */
            fileExtension,  /* suffix */
            storageDir      /* directory */
        )
    }

    fun getImagePath(context: Context, fileName: String): String {
        val storageDir: File? = context.getExternalFilesDir("images")
        return File(storageDir, fileName).absolutePath
    }
}
