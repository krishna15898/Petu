package com.mrperfectlyfine.petu.feature.nutrition.ui.nutrition

import com.mrperfectlyfine.petu.feature.nutrition.domain.service.NutritionBackupContributor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.mockito.kotlin.mock
import javax.inject.Provider

class NutritionMiniAppTest {
    @Test
    fun `startup metadata does not construct backup dependencies`() {
        var requests = 0
        val contributor = mock<NutritionBackupContributor>()
        val app = NutritionMiniApp(Provider { requests++; contributor }, Provider { mock() })

        assertEquals("nutrition", app.manifest.id)
        assertNotNull(app.dashboardCard)
        assertEquals(1, app.settingsEntries.size)
        assertNotNull(app.settingsEntries.single().content)
        assertEquals(1, app.notificationChannels.size)
        assertEquals(0, app.workers.size)
        assertEquals(0, requests)
        assertSame(contributor, app.backupContributor)
        assertEquals(1, requests)
    }
}
