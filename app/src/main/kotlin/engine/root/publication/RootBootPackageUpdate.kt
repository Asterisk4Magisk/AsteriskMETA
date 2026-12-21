// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.root.publication

import android.content.Context
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import system.AndroidRootShellGateway
import utils.writeAtomically

/** Refresh APK paths after an update without compiling or restarting the running configuration. */
internal suspend fun refreshRootBootPackagePaths(context: Context) {
    val layout = context.rootRuntimeLayout()
    val configFile = File(layout.asteriskdConfigPath)
    val startupFile = File(layout.startupScriptPath)
    if (!configFile.isFile || !startupFile.isFile) return
    val original = Json.parseToJsonElement(configFile.readText()) as? JsonObject ?: return
    val paths = listOf(layout.mihomoCorePath, layout.bpfMatcherPath, layout.bpf2socksPath, layout.hevSocks5TunnelPath)
        .associateBy { File(it).name }
    val updated = original.withUpdatedRootExecutablePaths(paths)
    val startup = RootBootPublicationCommand.buildStartupScript(layout)
    if (updated == original && startupFile.readText() == startup) return
    require(File(layout.asteriskdPath).canExecute()) { "Installed asteriskd is unavailable" }
    if (updated != original) writeAtomically(configFile) { it.write(updated.toString().toByteArray()) }
    val result = AndroidRootShellGateway().exec(RootBootPublicationCommand.buildInstallation(layout))
    check(result.errno == 0) { "Failed to update ROOT boot executable paths" }
}

internal fun JsonObject.withUpdatedRootExecutablePaths(paths: Map<String, String>): JsonObject {
    require((this["owner"] as? JsonPrimitive)?.contentOrNull == "asteriskmeta") { "Foreign ROOT boot owner" }
    fun executable(value: JsonElement?): JsonElement? {
        val old = (value as? JsonPrimitive)?.contentOrNull ?: return value
        if (!old.startsWith("/data/app/")) return value
        val installed = paths[File(old).name] ?: error("Unknown ROOT boot executable")
        return JsonPrimitive(installed)
    }
    return JsonObject(toMutableMap().apply {
        executable(get("coreExecutablePath"))?.let { put("coreExecutablePath", it) }
        for (key in listOf("matcher", "helper")) {
            val section = get(key) as? JsonObject ?: continue
            put(key, JsonObject(section.toMutableMap().apply {
                executable(get("executablePath"))?.let { put("executablePath", it) }
            }))
        }
    })
}
