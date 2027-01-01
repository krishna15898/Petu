package com.mrperfectlyfine.petu.core.sharing.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import kotlinx.coroutines.flow.Flow

@Dao
interface PeopleDao {
    @Query("SELECT * FROM saved_people ORDER BY isSaved DESC, nickname COLLATE NOCASE, profileName COLLATE NOCASE")
    fun observePeople(): Flow<List<SavedPerson>>
    @Query("SELECT * FROM saved_people WHERE deviceId = :deviceId") suspend fun person(deviceId: String): SavedPerson?
    @Query("SELECT * FROM saved_people") suspend fun peopleSnapshot(): List<SavedPerson>
    @Query("SELECT COUNT(*) FROM saved_people") suspend fun peopleCount(): Int
    @Upsert suspend fun upsertPerson(person: SavedPerson)
    @Query("UPDATE saved_people SET nickname = :nickname, isSaved = 1 WHERE deviceId = :deviceId")
    suspend fun savePerson(deviceId: String, nickname: String): Int
    @Query("UPDATE saved_people SET nickname = :nickname WHERE deviceId = :deviceId AND isSaved = 1")
    suspend fun renameSavedPerson(deviceId: String, nickname: String): Int
    // Keep the device ID used by existing splits and settlements when revoking approval.
    @Query("UPDATE saved_people SET nickname = '', isSaved = 0 WHERE deviceId = :deviceId") suspend fun forgetPerson(deviceId: String)
    @Query("DELETE FROM saved_people") suspend fun deleteAllPeople()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPeople(people: List<SavedPerson>)
    @Transaction suspend fun replacePeople(people: List<SavedPerson>) { deleteAllPeople(); insertPeople(people) }

    @Transaction
    suspend fun remember(profile: NearbyProfile, now: Long): Boolean {
        val old = person(profile.deviceId)
        if (old == null && peopleCount() >= 200) return false
        val stillApproved = old?.isSaved == true && old.publicKey != null && old.publicKey == profile.publicKey
        upsertPerson(old?.copy(
            profileName = profile.name, photoBase64 = profile.photoBase64, lastSeenAt = now,
            publicKey = profile.publicKey, isSaved = stillApproved,
        ) ?: SavedPerson(
            profile.deviceId, profile.name, photoBase64 = profile.photoBase64,
            lastSeenAt = now, publicKey = profile.publicKey,
        ))
        return old?.isSaved == true
    }

    @Transaction
    suspend fun rememberAuthenticated(profile: NearbyProfile, now: Long): Boolean {
        val old = person(profile.deviceId)
        // A different key must be approved from scratch. Keep an existing pin until
        // the user explicitly removes that person.
        if (old?.isSaved == true && old.publicKey != null && old.publicKey != profile.publicKey) return false
        if (old == null && peopleCount() >= 200) return false
        remember(profile, now)
        return true
    }

    @Transaction
    suspend fun approve(deviceId: String, nickname: String) {
        val person = checkNotNull(person(deviceId)) { "Find this person nearby before saving." }
        check(!person.publicKey.isNullOrBlank()) { "This device must reconnect before it can be saved." }
        check(savePerson(deviceId, nickname) == 1) { "Find this person nearby before saving." }
    }
}
