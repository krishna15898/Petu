package com.mrperfectlyfine.petu.core.sharing.ui

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.sharing.data.db.PeopleDao
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.sharing.domain.BluetoothAvailability
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyPeer
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingNetwork
import com.mrperfectlyfine.petu.core.sharing.domain.PeopleRepository
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class PeopleViewModelTest {
    private val ownId = "00000000-0000-0000-0000-000000000002"
    private val peerId = "00000000-0000-0000-0000-000000000001"
    private val people = MutableStateFlow(listOf(SavedPerson(
        peerId, "Alice", nickname = "Old nickname", isSaved = true, publicKey = "existing pinned key",
    )))
    private val profiles = MutableStateFlow(LocalProfile(deviceId = ownId))
    private val store = ViewModelStore()
    private val backupScheduler = mock<AutoBackupScheduler>()
    private val network = mock<NearbySharingNetwork>()
    private val attempts = mutableListOf<Pair<String, String>>()
    private var finishSave = CompletableDeferred<Unit>()
    private var failSave = false
    private val dao = object : PeopleDao by mock() {
        override fun observePeople() = people
        override suspend fun approve(deviceId: String, nickname: String) {
            attempts.add(deviceId to nickname)
            finishSave.await()
            check(!failSave) { "Synthetic storage failure" }
            people.value = people.value.map { if (it.deviceId == deviceId) it.copy(nickname = nickname) else it }
        }
    }

    private suspend fun model(): PeopleViewModel {
        val profileStore = mock<ProfileStore>()
        whenever(profileStore.profile).thenReturn(profiles)
        whenever(profileStore.ensureDeviceId()).thenReturn(ownId)
        whenever(network.nearbyPeers).thenReturn(MutableStateFlow(emptyList<NearbyPeer>()))
        whenever(network.status).thenReturn(MutableStateFlow("Nearby sharing is off"))
        whenever(network.wifiStatus).thenReturn(MutableStateFlow("Wi-Fi paused"))
        whenever(network.bluetoothStatus).thenReturn(MutableStateFlow(BluetoothAvailability.PAUSED))
        val gate = BackupStateGate(RuntimeEnvironment.getApplication())
        val repository = PeopleRepository(dao, profileStore, backupScheduler, gate)
        return PeopleViewModel(profileStore, repository, network, backupScheduler, ActionFeedback(), gate, mock()).also {
            store.put("people", it)
            idle()
        }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @After fun close() {
        store.clear()
        idle()
    }

    @Test fun delayedSaveClosesOnlyAfterPersistenceAndIgnoresDuplicateSave() = runBlocking {
        val model = model()
        val effects = mutableListOf<PeopleEffect>()
        val collection = launch(Dispatchers.Main.immediate) { model.effects.collect { effects.add(it) } }
        try {
            model.savePerson(peerId, "Changed nickname")
            model.savePerson(peerId, "Duplicate nickname")
            idle()
            assertTrue(model.state.value.busy)
            assertEquals(listOf(peerId to "Changed nickname"), attempts)
            assertEquals("Old nickname", people.value.single().nickname)
            assertTrue(effects.isEmpty())
            verify(network, never()).wakePending()

            finishSave.complete(Unit)
            idle()
            assertFalse(model.state.value.busy)
            assertEquals("Changed nickname", people.value.single().nickname)
            assertEquals(listOf(PeopleEffect.PersonSaved(peerId)), effects)
            verify(network, times(1)).wakePending()
            verify(backupScheduler, times(1)).requestBackup()
        } finally {
            collection.cancel()
            idle()
        }
    }

    @Test fun failedSaveRetainsErrorWithoutAutomaticReplayAndExplicitRetryEmitsSuccess() = runBlocking {
        failSave = true
        val model = model()
        val effects = mutableListOf<PeopleEffect>()
        val collection = launch(Dispatchers.Main.immediate) { model.effects.collect { effects.add(it) } }
        try {
            model.savePerson(peerId, "Retry nickname")
            idle()
            assertTrue(model.state.value.busy)
            assertTrue(effects.isEmpty())
            finishSave.complete(Unit)
            idle()
            assertFalse(model.state.value.busy)
            assertNotNull(model.state.value.error)
            assertEquals("Old nickname", people.value.single().nickname)
            assertTrue(effects.isEmpty())
            verify(network, never()).wakePending()
            verify(backupScheduler, never()).requestBackup()

            profiles.value = profiles.value.copy(name = "Updated profile")
            people.value = people.value.map { it.copy(profileName = "Updated peer profile") }
            idle()
            assertEquals(listOf(peerId to "Retry nickname"), attempts)
            assertNotNull(model.state.value.error)
            assertTrue(effects.isEmpty())

            model.onPersonEditorOpened()
            assertNull(model.state.value.error)
            failSave = false
            finishSave = CompletableDeferred()
            model.savePerson(peerId, "Retry nickname")
            idle()
            assertTrue(model.state.value.busy)
            assertEquals(listOf(peerId to "Retry nickname", peerId to "Retry nickname"), attempts)
            assertTrue(effects.isEmpty())
            finishSave.complete(Unit)
            idle()
            assertFalse(model.state.value.busy)
            assertNull(model.state.value.error)
            assertEquals("Retry nickname", people.value.single().nickname)
            assertEquals(listOf(PeopleEffect.PersonSaved(peerId)), effects)
            verify(network, times(1)).wakePending()
            verify(backupScheduler, times(1)).requestBackup()
        } finally {
            collection.cancel()
            idle()
        }
    }
}
