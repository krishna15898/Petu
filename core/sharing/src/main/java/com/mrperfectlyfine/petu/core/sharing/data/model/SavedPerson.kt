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

/** Labels are local. Never combine approvals or balances on the strength of a name. */
fun SavedPerson.deviceLabel(people: List<SavedPerson>): String {
    val collision = people.any {
        it.deviceId != deviceId && it.displayName.trim().equals(displayName.trim(), ignoreCase = true)
    }
    return if (collision) "$displayName · Device ${deviceId.takeLast(6)}" else displayName
}
