package data.backup

import app.AppState
import app.MihomoProfileState
import features.mihomo.context.AppProxyGroupBinding
import org.junit.Assert.*
import org.junit.Test

class AppProxyGroupBackupTest {
    @Test fun restorePreservesProfileAndUserScopes() {
        val bindings = listOf(AppProxyGroupBinding(1, 0, "browser", "AI"),
            AppProxyGroupBinding(2, 0, "browser", "Video"), AppProxyGroupBinding(1, 10, "browser", null))
        val state = AppState(mihomoProfiles = listOf(MihomoProfileState(1, "A"), MihomoProfileState(2, "B")),
            enableAppProxyGroupSelection = true, appProxyGroupBindings = bindings)
        val file = state.toAppBackupFile(1, "test", 1, emptyMap())
        val restored = decodeAppBackup(encodeAppBackup(file)).toRestorePreview().restoredState
        assertEquals(bindings, restored.appProxyGroupBindings)
        assertTrue(restored.enableAppProxyGroupSelection)
    }

    @Test fun deletedProfilesAreNotExportedAsDanglingBindings() {
        val file = AppState(appProxyGroupBindings = listOf(AppProxyGroupBinding(5, 0, "browser", "AI")))
            .toAppBackupFile(1, "test", 1, emptyMap())
        assertTrue(file.data.appProxyGroupBindings.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class) fun duplicateKeysAreRejectedOnRestore() {
        val binding = AppProxyGroupBinding(1, 0, "browser", "AI")
        AppBackupData(mihomoProfiles = listOf(AppBackupMihomoProfile(id = 1)),
            appProxyGroupBindings = listOf(binding, binding.copy(groupName = "Video"))).validateForRestore()
    }

    @Test fun backupsWithoutFeatureFieldsKeepFeatureDisabled() {
        val backup = decodeAppBackup("""{"format":"asteriskmeta-backup","version":1,"data":{}}""")
        val restored = backup.toRestorePreview().restoredState
        assertFalse(restored.enableAppProxyGroupSelection)
        assertTrue(restored.appProxyGroupBindings.isEmpty())
    }
}
