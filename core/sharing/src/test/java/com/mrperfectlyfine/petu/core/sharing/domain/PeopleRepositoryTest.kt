package com.mrperfectlyfine.petu.core.sharing.domain

import android.app.Application
import android.content.Context
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.sharing.data.db.PeopleDao
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.sharing.data.model.deviceLabel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@Database(entities = [SavedPerson::class], version = 1, exportSchema = false)
abstract class PeopleTestDatabase : RoomDatabase() {
    abstract fun peopleDao(): PeopleDao
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class PeopleRepositoryTest {
    @Test fun matchingNamesKeepSeparateLabelsAndNicknamesResolveAmbiguity() {
        val first = SavedPerson("device-abcdef", "Friend", isSaved = true)
        val second = first.copy(deviceId = "device-123456", profileName = "friend")
        val both = listOf(first, second)
        assertEquals("Friend · Device abcdef", first.deviceLabel(both))
        assertEquals("friend · Device 123456", second.deviceLabel(both))
        assertEquals("Friend", first.deviceLabel(listOf(first, second.copy(nickname = "Work"))))
    }

    private val databases = mutableListOf<PeopleTestDatabase>()
    private val peerId = "00000000-0000-0000-0000-000000000001"
    private val ownId = "00000000-0000-0000-0000-000000000002"
    private fun pin(seed: Int) = java.util.Base64.getEncoder().encodeToString(ByteArray(91) { (it + seed).toByte() })
    private val peer = NearbyProfile(peerId, "Alice", publicKey = pin(1))

    private suspend fun fixture(): Pair<PeopleTestDatabase, PeopleRepository> {
        val context: Context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, PeopleTestDatabase::class.java).allowMainThreadQueries().build()
        databases.add(db)
        val profiles = mock<ProfileStore>()
        whenever(profiles.ensureDeviceId()).thenReturn(ownId)
        return db to PeopleRepository(db.peopleDao(), profiles, mock(), BackupStateGate(context))
    }

    @After fun close() { databases.forEach { it.close() } }

    @Test fun legacySavedPersonWithoutPinnedKeyMustBeReapproved() = runBlocking {
        val (db, repo) = fixture()
        db.peopleDao().upsertPerson(SavedPerson(peerId, peer.name, nickname = "Old friend", isSaved = true))
        repo.remember(peer)
        val seen = db.peopleDao().person(peerId)!!
        assertFalse(seen.isSaved)
        assertEquals(peer.publicKey, seen.publicKey)
        assertEquals("Old friend", seen.nickname)
    }

    @Test fun changedPinnedKeyDemotesSavedPersonUntilExplicitReapproval() = runBlocking {
        val (db, repo) = fixture()
        db.peopleDao().upsertPerson(SavedPerson(peerId, peer.name, nickname = "Friend", isSaved = true, publicKey = pin(9)))
        repo.remember(peer)
        assertFalse(db.peopleDao().person(peerId)!!.isSaved)
        assertEquals(peer.publicKey, db.peopleDao().person(peerId)!!.publicKey)
        repo.savePerson(peerId, "Friend")
        assertTrue(db.peopleDao().person(peerId)!!.isSaved)
    }

    @Test fun savingRequiresAKnownPinnedPeerAndDoesNotApproveTheLocalDevice() = runBlocking {
        val (db, repo) = fixture()
        assertTrue(runCatching { repo.savePerson(peerId, "Friend") }.isFailure)
        db.peopleDao().upsertPerson(SavedPerson(peerId, peer.name))
        assertTrue(runCatching { repo.savePerson(peerId, "Friend") }.isFailure)
        assertFalse(db.peopleDao().person(peerId)!!.isSaved)
        repo.remember(peer.copy(deviceId = ownId))
        assertNull(db.peopleDao().person(ownId))
        assertTrue(runCatching { repo.savePerson(ownId, "My phone") }.isFailure)
    }

    @Test fun rememberedDirectoryRetainsItsBoundWithoutReplacingSavedPins() = runBlocking {
        val (db, repo) = fixture()
        val people = (1..200).map { index -> SavedPerson(
            java.util.UUID(0, index.toLong()).toString(), "Person $index", isSaved = true, publicKey = pin(1),
        ) }
        db.peopleDao().insertPeople(people)
        repo.remember(peer.copy(deviceId = java.util.UUID(0, 201).toString()))
        assertEquals(200, db.peopleDao().peopleCount())
        assertEquals(people.first().publicKey, db.peopleDao().person(people.first().deviceId)?.publicKey)
    }
}
