package engine.mihomo.runtime

import app.modes.RunModeBpf2Socks
import app.modes.RunModeTproxy
import app.modes.RunModeTun
import app.modes.RunModeTun2Socks
import app.modes.RunModeVpnService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class MihomoRuntimeBackendTest {
    private val rootModes = listOf(RunModeTproxy, RunModeTun, RunModeTun2Socks, RunModeBpf2Socks)

    @Test fun coldRootUsesExistingApiBeforeLoadingStandby() = runBlocking {
        for (mode in rootModes) {
            assertEquals(MihomoRuntimeBackend.Api, resolveMihomoInteractiveBackend(mode, MihomoRuntimeBackend.Bridge) { true })
        }
    }

    @Test fun apiProbeLeavesCallerThreadAndReturnsToIt() = runBlocking {
        val caller = Thread.currentThread()
        val backend = resolveMihomoInteractiveBackend(RunModeBpf2Socks, MihomoRuntimeBackend.Bridge) {
            assertNotSame(caller, Thread.currentThread())
            true
        }
        assertEquals(MihomoRuntimeBackend.Api, backend)
        assertSame(caller, Thread.currentThread())
    }

    @Test fun stoppedRootKeepsStandbyWhenApiIsUnavailable() = runBlocking {
        for (mode in rootModes) {
            assertEquals(MihomoRuntimeBackend.Bridge, resolveMihomoInteractiveBackend(mode, MihomoRuntimeBackend.Bridge) { false })
        }
    }

    @Test fun knownApiDoesNotProbeOrFallBackToStandby() = runBlocking {
        for (mode in rootModes + RunModeVpnService) {
            assertEquals(MihomoRuntimeBackend.Api, resolveMihomoInteractiveBackend(mode, MihomoRuntimeBackend.Api) {
                error("An active service already owns the core")
            })
        }
    }

    @Test fun stoppedVpnDoesNotProbeRootController() = runBlocking {
        assertEquals(MihomoRuntimeBackend.Bridge, resolveMihomoInteractiveBackend(RunModeVpnService, MihomoRuntimeBackend.Bridge) {
            error("VPN must not probe a ROOT controller")
        })
    }
}
