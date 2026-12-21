package engine.root.publication

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class RootBootPackageUpdateTest {
    @Test fun updatesExecutablePathsWithoutChangingCoreSettings() {
        val original = Json.parseToJsonElement("""{
            "owner":"asteriskmeta",
            "coreExecutablePath":"/data/app/old/lib/arm64/libcore.so",
            "coreConfigPath":"/data/user/0/app/files/config.yaml",
            "core":{"secret":"test-secret","port":9090},
            "helper":{"executablePath":"/data/app/old/lib/arm64/libhelper.so","port":1000},
            "matcher":null
        }""") as JsonObject
        val updated = original.withUpdatedRootExecutablePaths(mapOf(
            "libcore.so" to "/data/app/new/lib/arm64/libcore.so",
            "libhelper.so" to "/data/app/new/lib/arm64/libhelper.so",
        ))
        assertEquals(JsonPrimitive("/data/app/new/lib/arm64/libcore.so"), updated["coreExecutablePath"])
        assertEquals(original["core"], updated["core"])
        assertEquals(original["coreConfigPath"], updated["coreConfigPath"])
        assertEquals(JsonPrimitive("/data/app/new/lib/arm64/libhelper.so"), (updated["helper"] as JsonObject)["executablePath"])
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsForeignConfiguration() {
        (Json.parseToJsonElement("""{"owner":"asteriskbox"}""") as JsonObject)
            .withUpdatedRootExecutablePaths(emptyMap())
    }

    @Test fun leavesCustomPathsUnchanged() {
        val original = Json.parseToJsonElement("""{
            "owner":"asteriskmeta","coreExecutablePath":"/custom/core","helper":null
        }""") as JsonObject
        assertEquals(original, original.withUpdatedRootExecutablePaths(emptyMap()))
    }
}
