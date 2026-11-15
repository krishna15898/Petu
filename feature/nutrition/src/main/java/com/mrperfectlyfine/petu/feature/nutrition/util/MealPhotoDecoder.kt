package com.mrperfectlyfine.petu.feature.nutrition.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri

/** ImageDecoder applies EXIF rotation and mirroring once, before pixels are stored as a JPEG. */
internal fun decodeMealBitmap(context: Context, uri: Uri): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        val scale = minOf(1f, 1600f / maxOf(info.size.width, info.size.height).coerceAtLeast(1))
        decoder.setTargetSize(
            (info.size.width * scale).toInt().coerceAtLeast(1),
            (info.size.height * scale).toInt().coerceAtLeast(1),
        )
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
