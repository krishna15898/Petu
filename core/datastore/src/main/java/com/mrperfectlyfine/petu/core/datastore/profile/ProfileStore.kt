package com.mrperfectlyfine.petu.core.datastore.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class LocalProfile(
    val deviceId: String = "",
    val name: String = "Petu user",
    val photoBase64: String? = null,
    val nearbyEnabled: Boolean = false,
)

@Singleton
class ProfileStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    factory: DataStoreFactory,
) {
    private val store = factory.forFeature("profile")

    val profile: Flow<LocalProfile> = store.data.map { prefs ->
        val id = prefs[DEVICE_ID] ?: ""
        LocalProfile(
            deviceId = id,
            name = prefs[NAME] ?: "Petu user",
            photoBase64 = prefs[PHOTO],
            nearbyEnabled = prefs[NEARBY] ?: false,
        )
    }

    suspend fun snapshot(): LocalProfile {
        ensureDeviceId()
        return profile.first()
    }

    // "device_id" is the historical wire and backup name for the portable profile UUID.
    // It identifies a person in ledgers, never authenticates an installation.
    suspend fun ensureDeviceId(): String {
        val current = store.data.first()[DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val created = UUID.randomUUID().toString()
        store.edit { prefs ->
            if (prefs[DEVICE_ID].isNullOrBlank()) prefs[DEVICE_ID] = created
        }
        return store.data.first()[DEVICE_ID] ?: created
    }

    suspend fun installationId(): String {
        ensureDeviceId()
        val prefs = store.data.first()
        return prefs[INSTALLATION_ID] ?: checkNotNull(prefs[DEVICE_ID])
    }

    suspend fun restoreProfileId(id: String) {
        require(UUID.fromString(id).toString() == id)
        ensureDeviceId()
        store.edit { prefs ->
            // Before the first migration, the original profile UUID also identified this install.
            if (prefs[INSTALLATION_ID] == null) prefs[INSTALLATION_ID] = checkNotNull(prefs[DEVICE_ID])
            prefs[DEVICE_ID] = id
        }
    }

    suspend fun saveProfile(name: String, photoBase64: String?) {
        val cleaned = name.trim()
        require(cleaned.isNotBlank() && cleaned.length <= 40 && cleaned.none(Char::isISOControl))
        require(photoBase64 == null || photoBase64.length <= MAX_PHOTO_BASE64)
        ensureDeviceId()
        store.edit { prefs ->
            prefs[NAME] = cleaned
            if (photoBase64 == null) prefs.remove(PHOTO) else prefs[PHOTO] = photoBase64
        }
    }

    suspend fun setNearbyEnabled(enabled: Boolean) {
        ensureDeviceId()
        store.edit { it[NEARBY] = enabled }
    }

    suspend fun preparePhoto(uri: Uri): String = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val scale = (192f / maxOf(info.size.width, info.size.height).coerceAtLeast(1)).coerceAtMost(1f)
            decoder.setTargetSize(
                maxOf(1, (info.size.width * scale).toInt()),
                maxOf(1, (info.size.height * scale).toInt()),
            )
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        try {
            val edge = minOf(decoded.width, decoded.height)
            val cropped = Bitmap.createBitmap(
                decoded,
                (decoded.width - edge) / 2,
                (decoded.height - edge) / 2,
                edge,
                edge,
            )
            try {
                val scaled = Bitmap.createScaledBitmap(cropped, 128, 128, true)
                try {
                    val bytes = ByteArrayOutputStream().use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                        out.toByteArray()
                    }
                    require(bytes.size <= MAX_PHOTO_BYTES)
                    Base64.getEncoder().encodeToString(bytes)
                } finally {
                    if (scaled !== cropped) scaled.recycle()
                }
            } finally {
                if (cropped !== decoded) cropped.recycle()
            }
        } finally {
            decoded.recycle()
        }
    }

    companion object {
        const val MAX_PHOTO_BYTES = 24_576
        const val MAX_PHOTO_BASE64 = 32_768
        private val INSTALLATION_ID = stringPreferencesKey("installation_id")
        private val DEVICE_ID = stringPreferencesKey("device_id")
        private val NAME = stringPreferencesKey("name")
        private val PHOTO = stringPreferencesKey("photo_base64")
        private val NEARBY = booleanPreferencesKey("nearby_enabled")
    }
}
