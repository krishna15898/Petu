package com.mrperfectlyfine.petu.core.sharing.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** The physical table remains in the legacy Finance database during extraction. */
@Serializable
@Entity(tableName = "saved_people")
data class SavedPerson(
    @PrimaryKey val deviceId: String,
    val profileName: String,
    val nickname: String = "",
    val photoBase64: String? = null,
    val isSaved: Boolean = false,
    val lastSeenAt: Long = 0,
    val publicKey: String? = null,
) {
    val displayName: String get() = nickname.ifBlank { profileName }
}
