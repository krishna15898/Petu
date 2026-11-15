package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NutritionAnalysisNotificationTest {
    @Test fun deletingMealClearsBothNotificationsWithoutTouchingAnotherMeal() {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("fixture", "Fixture", NotificationManager.IMPORTANCE_DEFAULT))
        fun post(id: Int) = manager.notify(id, Notification.Builder(context, "fixture").setContentTitle("Synthetic meal").build())
        val foreground = NutritionLocalAnalysisScheduler.foregroundNotificationId(7)
        val result = NutritionLocalAnalysisScheduler.resultNotificationId(7)
        val other = NutritionLocalAnalysisScheduler.foregroundNotificationId(8)
        listOf(foreground, result, other).forEach(::post)
        NutritionLocalAnalysisScheduler(context, mock(), BackupStateGate(context)).cancel(7, null)
        assertEquals(listOf(other), manager.activeNotifications.map { it.id })
    }
}
