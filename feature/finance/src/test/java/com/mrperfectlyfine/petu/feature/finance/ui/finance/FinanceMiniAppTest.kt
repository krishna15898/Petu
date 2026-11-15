package com.mrperfectlyfine.petu.feature.finance.ui.finance

import com.mrperfectlyfine.petu.feature.finance.domain.service.FinanceBackupContributor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.mockito.kotlin.mock
import javax.inject.Provider

class FinanceMiniAppTest {
    @Test
    fun `startup metadata does not construct backup dependencies`() {
        var requests = 0
        val contributor = mock<FinanceBackupContributor>()
        val app = FinanceMiniApp(Provider { requests++; contributor })

        assertEquals("finance", app.manifest.id)
        assertNotNull(app.dashboardCard)
        assertEquals(1, app.settingsEntries.size)
        assertNotNull(app.settingsEntries.single().content)
        assertEquals(1, app.notificationChannels.size)
        assertEquals(1, app.workers.size)
        assertEquals("finance.notification-retention", app.workers.single().uniqueName)
        assertEquals(0, requests)
        assertSame(contributor, app.backupContributor)
        assertEquals(1, requests)
    }
}
