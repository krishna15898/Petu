package com.example.petu.core.sharing.domain

import com.example.petu.core.common.PetuDiagnostics
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NearbyProbeDiagnosticsTest {
    @Test fun probeFailureLogsStageAndClassWithoutSensitiveMessageOrStackTrace() {
        ShadowLog.clear()
        val error = SocketTimeoutException("private profile, peer address, payload and token")
        error.initCause(IllegalStateException("private nested cause"))

        PetuDiagnostics.failure("nearby", "probe_read", error)

        val entry = ShadowLog.getLogsForTag("Petu").single()
        assertEquals("nearby|probe_read|errorType=SocketTimeoutException", entry.msg)
        assertNull(entry.throwable)
    }
}
