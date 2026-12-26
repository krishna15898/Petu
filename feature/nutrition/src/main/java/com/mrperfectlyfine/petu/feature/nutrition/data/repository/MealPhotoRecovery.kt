package com.mrperfectlyfine.petu.feature.nutrition.data.repository

import android.content.Context
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.feature.nutrition.data.db.LoggedMealDao
import com.mrperfectlyfine.petu.feature.nutrition.util.MealPhotoStaging
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.CancellationException

/** Resolve interrupted file-to-database handoffs on the process startup IO dispatcher. */
class MealPhotoRecovery @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val gate: BackupStateGate,
    private val meals: Provider<LoggedMealDao>,
) {
    suspend fun recover() {
        try {
            val pending = MealPhotoStaging.previousMarkers(context.noBackupFilesDir)
            if (pending.isEmpty()) return
            gate.withStableState {
                val retained = meals.get().referencedPhotoNames().mapTo(mutableSetOf()) { File(it).name }
                val images = File(context.filesDir, "images")
                for (marker in pending) {
                    val photo = MealPhotoStaging.destination(images, marker)
                    if (photo.name in retained || !photo.exists() || (photo.isFile && photo.delete())) {
                        marker.delete()
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            // A blocked restore or unreadable database must leave ownership undecided.
            PetuDiagnostics.failure("nutrition.images", "recovery_deferred", e)
        }
    }
}
