package com.mrperfectlyfine.petu.feature.period.ui.period

import com.mrperfectlyfine.petu.feature.period.domain.service.PeriodBackupContributor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.mockito.kotlin.mock
import javax.inject.Provider

class PeriodMiniAppTest {
    @Test
    fun `startup metadata does not construct backup dependencies`() {
        var requests = 0
        val contributor = mock<PeriodBackupContributor>()
        val app = PeriodMiniApp(Provider { requests++; contributor })

        assertEquals("period", app.manifest.id)
        assertNotNull(app.dashboardCard)
        assertEquals(1, app.settingsEntries.size)
        assertNotNull(app.settingsEntries.single().content)
        assertEquals(0, app.notificationChannels.size)
        assertEquals(0, app.workers.size)
        assertEquals(0, requests)
        assertSame(contributor, app.backupContributor)
        assertEquals(1, requests)
    }
}
