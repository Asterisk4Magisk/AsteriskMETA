package features.mihomo.context

import data.AppProxyGroupBindingsJson
import org.junit.Assert.*
import org.junit.Test

class AppProxyGroupBindingTest {
    @Test fun replacingBindingKeepsOtherProfilesAndUsers() {
        val base = AppProxyGroupBinding(1, 0, "browser", "Group A")
        val otherProfile = base.copy(profileId = 2)
        val otherUser = base.copy(userSerial = 10)
        val changed = listOf(base, otherProfile, otherUser).withBinding(base.copy(groupName = "Group B"))
        assertEquals(3, changed.size)
        assertTrue(otherProfile in changed && otherUser in changed)
        assertEquals("Group B", changed.single { it.profileId == 1 && it.userSerial == 0L }.groupName)
    }

    @Test fun explicitDisableSurvivesPersistence() {
        val original = listOf(AppProxyGroupBinding(1, 0, "browser", null), AppProxyGroupBinding(2, 10, "browser", "AI"))
        assertEquals(original, AppProxyGroupBindingsJson.decode(AppProxyGroupBindingsJson.encode(original)))
    }

    @Test fun waitsForMatchingSnapshotThenAppliesOnlyOnce() {
        val gate = ProxyGroupPositionGate()
        val request = ProxyGroupPositionRequest(1, "AI")
        assertEquals(ProxyGroupPositionResult.Waiting, gate.resolve(request, 1, false, setOf("AI")))
        assertEquals(ProxyGroupPositionResult.Applied, gate.resolve(request, 1, true, setOf("AI")))
        assertEquals(ProxyGroupPositionResult.Waiting, gate.resolve(request, 1, true, setOf("AI")))
    }

    @Test fun touchBeforeDetectionOrLoadingCancelsLateResult() {
        val gate = ProxyGroupPositionGate()
        assertEquals(ProxyGroupPositionResult.Waiting, gate.resolve(null, 1, false, emptySet()))
        gate.userInteracted()
        assertEquals(ProxyGroupPositionResult.Waiting, gate.resolve(ProxyGroupPositionRequest(1, "AI"), 1, true, setOf("AI")))
    }

    @Test fun profileChangeCannotApplyOldRequest() {
        val gate = ProxyGroupPositionGate()
        assertEquals(ProxyGroupPositionResult.Cancelled, gate.resolve(ProxyGroupPositionRequest(1, "AI"), 2, true, setOf("AI")))
        assertTrue(gate.completed)
    }

    @Test fun missingGroupDoesNotTurnIntoFutureAutomaticNavigation() {
        val gate = ProxyGroupPositionGate()
        val request = ProxyGroupPositionRequest(1, "AI")
        assertEquals(ProxyGroupPositionResult.Missing, gate.resolve(request, 1, true, setOf("Other")))
        assertEquals(ProxyGroupPositionResult.Waiting, gate.resolve(request, 1, true, setOf("AI")))
    }
}
