package com.mrperfectlyfine.petu.core.sharing.domain

import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.sharing.data.db.PeopleDao
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PeopleRepository @Inject constructor(
    private val dao: PeopleDao,
    private val profiles: ProfileStore,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val stateGate: BackupStateGate,
) {
    val people = dao.observePeople()

    suspend fun remember(profile: NearbyProfile) = stateGate.withStableState {
        profile.validate()
        if (profile.deviceId == profiles.ensureDeviceId()) return@withStableState
        if (dao.remember(profile, System.currentTimeMillis())) autoBackupScheduler.requestBackup()
    }

    internal suspend fun rememberAuthenticated(profile: NearbyProfile): Boolean = stateGate.withStableState {
        profile.validate()
        if (profile.deviceId == profiles.ensureDeviceId()) return@withStableState false
        val previouslySaved = savedPerson(profile.deviceId) != null
        dao.rememberAuthenticated(profile, System.currentTimeMillis()).also { admitted ->
            if (admitted && previouslySaved) autoBackupScheduler.requestBackup()
        }
    }

    suspend fun person(deviceId: String): SavedPerson? = dao.person(deviceId)
    suspend fun savedPerson(deviceId: String): SavedPerson? = person(deviceId)?.takeIf { it.isSaved }

    suspend fun savePerson(deviceId: String, nickname: String) = stateGate.withStableState {
        check(deviceId != profiles.ensureDeviceId()) { "This is your own device." }
        dao.approve(deviceId, normalizedNickname(nickname))
        autoBackupScheduler.requestBackup()
    }

    suspend fun renameSavedPerson(deviceId: String, nickname: String) = stateGate.withStableState {
        check(dao.renameSavedPerson(deviceId, normalizedNickname(nickname)) == 1) { "This person is no longer saved." }
        autoBackupScheduler.requestBackup()
    }

    suspend fun forgetPerson(deviceId: String) = stateGate.withStableState {
        dao.forgetPerson(deviceId)
        autoBackupScheduler.requestBackup()
    }

    /** The archive's legacy finance.savedPeople field remains its single authority. */
    suspend fun backupSnapshot(): List<SavedPerson> = stateGate.withStableState { dao.peopleSnapshot().filter { it.isSaved } }
    suspend fun restorePeople(people: List<SavedPerson>) = stateGate.withStableState { dao.replacePeople(people) }

    private fun normalizedNickname(nickname: String): String = nickname.trim().also { name ->
        require(name.length <= 40 && name.none(Char::isISOControl))
    }
}
