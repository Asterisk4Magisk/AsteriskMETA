package system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForegroundAppTransitionTest {
    private val self = "app.proxy"
    private val panel = "features.ProxyPanel"
    private fun event(pkg: String, type: ForegroundEventType, time: Long, name: String = "Screen") =
        ForegroundAppEvent(pkg, name, type, time)
    private fun resumed(time: Long = 20_000L) = event(self, ForegroundEventType.Resumed, time, panel)
    private fun resolve(vararg events: ForegroundAppEvent, opened: Long = 19_990L) =
        resolveForegroundAppTransition(events.toList(), self, panel, opened)

    @Test fun longRunningAppNeedsOnlyItsNewPauseEvent() {
        assertEquals("browser", resolve(event("browser", ForegroundEventType.Paused, 19_980), resumed()))
    }

    @Test fun serverCanReportResumeBeforeClientOnCreate() {
        assertEquals("browser", resolve(event("browser", ForegroundEventType.Paused, 19_970), resumed(19_980)))
    }

    @Test fun noPanelResumeMeansNoGuess() {
        assertNull(resolve(event("browser", ForegroundEventType.Paused, 19_980)))
    }

    @Test fun stoppedSourceCanStillBeRecognized() {
        assertEquals("browser", resolve(event("browser", ForegroundEventType.Paused, 19_980),
            event("browser", ForegroundEventType.Stopped, 19_985), resumed()))
    }

    @Test fun interveningActivityBreaksHandoff() {
        assertNull(resolve(event("browser", ForegroundEventType.Paused, 19_980),
            event("permission", ForegroundEventType.Resumed, 19_985), resumed()))
    }

    @Test fun lockEventBreaksHandoff() {
        assertNull(resolve(event("browser", ForegroundEventType.Paused, 19_980),
            event("", ForegroundEventType.Barrier, 19_985), resumed()))
    }

    @Test fun oldPanelSessionCannotSupplySourceForNewOpening() {
        assertNull(resolve(event("browser", ForegroundEventType.Paused, 19_970), resumed(19_980),
            event(self, ForegroundEventType.Paused, 19_985, panel)))
    }

    @Test fun launcherIsNotSkippedToFindPreviousBusinessApp() {
        assertEquals("launcher", resolve(event("browser", ForegroundEventType.Paused, 19_950),
            event("launcher", ForegroundEventType.Resumed, 19_960),
            event("launcher", ForegroundEventType.Paused, 19_980), resumed()))
    }

    @Test fun openingFromOwnMainScreenDoesNotReuseAnOlderApp() {
        assertNull(resolve(event(self, ForegroundEventType.Paused, 19_980), resumed()))
    }

    @Test fun staleSourceIsNotRecoveredByExpandingHistory() {
        assertNull(resolve(event("browser", ForegroundEventType.Paused, 9_900), resumed()))
    }
}
