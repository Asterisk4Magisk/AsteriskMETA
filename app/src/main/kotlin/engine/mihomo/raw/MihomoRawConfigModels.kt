// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.mihomo.raw

import engine.mihomo.MihomoControlConfig

internal data class RawConfigField<T>(
    val value: T? = null,
    val path: String,
    val problem: String? = null,
)

internal data class MihomoRawApiConfig(
    val control: MihomoControlConfig,
    val hasSecret: Boolean,
)

internal data class MihomoRawControllerConfig(
    val externalController: String = "",
    val externalControllerTls: String = "",
    val externalControllerUnix: String = "",
    val secret: String = "",
)

internal data class MihomoRawSocksInbound(
    val port: Int,
    val path: String,
)

internal data class MihomoRawTunInbound(
    val device: String,
    val stack: String,
    val congestionController: String = "",
    val mtu: Int,
    val ipv4Address: String,
    val ipv6Address: String? = null,
    val path: String,
)

internal data class MihomoRawDnsHijack(
    val dnsEnabled: Boolean,
    val proven: Boolean,
    val bridgeProven: Boolean,
    val matchedRule: String? = null,
    val outbound: String? = null,
)

internal data class MihomoRawConfigSnapshot(
    val sourceSha256: String,
    val mode: RawConfigField<String>,
    val logLevel: RawConfigField<String>,
    val ipv6: RawConfigField<Boolean>,
    val geodataMode: RawConfigField<Boolean>,
    val geodataLoader: RawConfigField<String>,
    val snifferEnabled: RawConfigField<Boolean>,
    val dnsEnabled: RawConfigField<Boolean>,
    val api: RawConfigField<MihomoRawApiConfig>,
    val tproxyPort: RawConfigField<Int>,
    val socksInbound: RawConfigField<MihomoRawSocksInbound>,
    val tunInbound: RawConfigField<MihomoRawTunInbound>,
    val dnsHijack: RawConfigField<MihomoRawDnsHijack>,
    val controller: MihomoRawControllerConfig = MihomoRawControllerConfig(),
)

internal fun MihomoRawConfigSnapshot?.runtimeIpv6Enabled(applicationValue: Boolean): Boolean =
    if (this == null) applicationValue else ipv6.value == true

internal data class MihomoRawConfigParseResult(
    val snapshot: MihomoRawConfigSnapshot? = null,
    val error: String? = null,
)

internal enum class RawConfigReadiness {
    Ready,
    Degraded,
    Blocked,
}

internal data class RawConfigIssue(
    val readiness: RawConfigReadiness,
    val fieldPath: String,
    val reason: String,
)

internal data class MihomoRawConfigCheckResult(
    val readiness: RawConfigReadiness,
    val issues: List<RawConfigIssue>,
) {
    val canStart: Boolean
        get() = readiness != RawConfigReadiness.Blocked
}
