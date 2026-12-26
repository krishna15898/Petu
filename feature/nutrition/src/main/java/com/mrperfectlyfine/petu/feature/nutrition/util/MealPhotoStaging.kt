package com.mrperfectlyfine.petu.feature.nutrition.util

import java.io.File
import java.util.UUID

/** Process startup runs on IO and can race the first capture. Never sweep this process's files. */
object MealPhotoStaging {
    private val prefix = "petu_capture_${UUID.randomUUID()}_"
    private const val UUID_PATTERN = "[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}"
    private val owned = Regex("petu_(?:[0-9]{13}|capture_(?:${UUID_PATTERN}_)?$UUID_PATTERN)[.]jpg")

    internal fun newFile(cache: File) = File(cache, "$prefix${UUID.randomUUID()}.jpg")

    // Outside cache so a low-storage cache eviction cannot erase a pending handoff.
    internal fun marker(root: File, staged: File) = File(File(root, "meal_photo_pending"), staged.name)
    internal fun destination(images: File, entry: File) = File(images, "meal_" + entry.name.substringAfterLast('_'))

    internal fun previousMarkers(root: File) = File(root, "meal_photo_pending").listFiles().orEmpty().filter {
        it.isFile && !it.name.startsWith(prefix) && markerName.matches(it.name)
    }

    private val markerName = Regex("petu_capture_${UUID_PATTERN}_$UUID_PATTERN[.]jpg")

    fun cleanAbandoned(cache: File) {
        cache.listFiles().orEmpty().forEach { file ->
            if (!file.name.startsWith(prefix) && owned.matches(file.name) && file.isFile) file.delete()
        }
    }
}
