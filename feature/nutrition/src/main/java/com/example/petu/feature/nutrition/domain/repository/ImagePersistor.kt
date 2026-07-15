package com.example.petu.feature.nutrition.domain.repository

import android.graphics.Bitmap

interface ImagePersistor {
    /**
     * Saves a bitmap to permanent storage.
     * @param imageBitmap The bitmap to save.
     * @return The filename of the saved image, or null on failure.
     */
    suspend fun saveImage(imageBitmap: Bitmap): String?
}