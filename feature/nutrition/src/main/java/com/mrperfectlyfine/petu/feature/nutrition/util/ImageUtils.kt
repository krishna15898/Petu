package com.mrperfectlyfine.petu.feature.nutrition.util

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

fun Bitmap.toJpegBytes(): ByteArray {
    val outputStream = ByteArrayOutputStream()
    this.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
    return outputStream.toByteArray()
}