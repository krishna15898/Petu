package com.mrperfectlyfine.petu.feature.nutrition.domain.repository

import android.graphics.Bitmap
import java.io.File

interface ImagePersistor {
    /** Saves a bitmap to permanent app-private storage. */
    suspend fun saveImage(imageBitmap: Bitmap): String?

    /** Resolves a previously-persisted image without leaking Context/filesDir to UI code. */
    fun getImageFile(filename: String): File?
}
