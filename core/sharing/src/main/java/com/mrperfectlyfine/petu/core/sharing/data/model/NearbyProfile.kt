package com.mrperfectlyfine.petu.core.sharing.data.model

import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.security.DeviceIdentityCrypto
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
data class NearbyProfile(
    val deviceId: String,
    val name: String,
    val photoBase64: String? = null,
    val publicKey: String,
) {
    fun validate() {
        require(UUID.fromString(deviceId).toString() == deviceId)
        require(name.isNotBlank() && name.length <= 40 && name.none(Char::isISOControl))
        require(photoBase64 == null || photoBase64.length <= ProfileStore.MAX_PHOTO_BASE64)
        require(DeviceIdentityCrypto.isPlausiblePublicKey(publicKey))
    }
}

fun LocalProfile.toNearbyProfile(publicKey: String) =
    NearbyProfile(deviceId = deviceId, name = name, photoBase64 = photoBase64, publicKey = publicKey)
