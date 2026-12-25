// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.mihomo.raw

import android.content.Context
import app.AppState
import engine.mihomo.mihomoProfileContentStore
import engine.mihomo.prepareRawMihomoProfile
import engine.mihomo.selectedMihomoProfileOrNull
import engine.proxy.LocalProxyOptions
import engine.proxy.ProxyEngineStartRequest
import engine.proxy.flowMetadataOptions
import engine.proxy.flowMetadataPort
import engine.proxy.toLocalProxyOptionsOrNull
import utils.sha256Hex
import java.io.File
import java.io.IOException

internal fun AppState.usesRawMihomoConfig(): Boolean =
    selectedMihomoProfileOrNull()?.disableOverrides == true

internal fun readRawLocalProxyOptions(path: String): LocalProxyOptions? = try {
    MihomoRawConfigParser.parse(File(path).readBytes()).snapshot?.toLocalProxyOptionsOrNull()
} catch (_: IOException) {
    null
}

internal fun Context.loadSelectedRawConfig(appState: AppState): MihomoRawConfigParseResult? {
    val profile = appState.selectedMihomoProfileOrNull()?.takeIf { it.disableOverrides } ?: return null
    return MihomoRawConfigParser.parse(mihomoProfileContentStore().readBytes(profile))
}

internal class MihomoRawConfigStartupException(message: String) : IllegalStateException(message)

/** Derive daemon settings and the core payload from the same raw YAML revision. */
internal fun ProxyEngineStartRequest.prepareRawProfile(context: Context): ProxyEngineStartRequest {
    val profile = appState.selectedMihomoProfileOrNull()?.takeIf { it.disableOverrides } ?: return this
    val source = context.mihomoProfileContentStore().readBytes(profile)
    val root = MihomoRawConfigParser.load(source)
    val snapshot = parseRawSnapshot(root, source.sha256Hex())
    val check = snapshot.check(
        runMode = appState.runMode,
        vpnUsesHev = appState.enableVpnHevTun,
        dnsHijackRequested = appState.enableLocalDns,
    )
    if (!check.canStart) {
        val details = check.issues
            .filter { it.readiness == RawConfigReadiness.Blocked }
            .joinToString("; ") { issue -> "${issue.fieldPath}: ${issue.reason}" }
        throw MihomoRawConfigStartupException(
            "${profile.name} (${appState.runMode}): $details",
        )
    }
    val bridge = appState.flowMetadataPort()?.let(context::flowMetadataOptions)
    return copy(rawConfig = snapshot, preparedMihomoProfile = prepareRawMihomoProfile(source, bridge) { root })
}
