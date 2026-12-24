// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings

import app.AppState
import app.modes.MihomoTunStackMips
import app.modes.RunModeBpf2Socks
import app.modes.RunModeTproxy
import app.modes.RunModeTun2Socks
import app.modes.RunModeVpnService
import app.modes.usesRootSocksBridge
import engine.mihomo.DefaultMihomoTunCongestionController
import engine.mihomo.DefaultMihomoSnifferHttpPorts
import engine.mihomo.DefaultMihomoSnifferQuicPorts
import engine.mihomo.DefaultMihomoSnifferTlsPorts
import engine.mihomo.MihomoDnsModeRedirHost
import engine.mihomo.MihomoFindProcessModeStrict
import engine.mihomo.DefaultMihomoGeodataLoader
import engine.mihomo.MihomoSnifferProtocolOverrideFollowGlobal
import engine.mihomo.raw.usesRawMihomoConfig

internal val AppState.showMihomoTunStackSettings: Boolean
    get() = runMode != RunModeTun2Socks && !(runMode == RunModeVpnService && enableVpnHevTun)

internal data class TunSettingsDraft(
    val tunStack: Int = MihomoTunStackMips,
    val congestionController: String = DefaultMihomoTunCongestionController,
    val mtu: String = "",
    val vpnDns: String = "",
    val ipv4Cidr: String = "",
    val ipv6Cidr: String = "",
)

internal fun AppState.toTunSettingsDraft(): TunSettingsDraft {
    return TunSettingsDraft(
        tunStack = mihomoTunStack,
        congestionController = mihomoTunCongestionController,
        mtu = tunMtu,
        vpnDns = tunVpnDns,
        ipv4Cidr = tunIpv4Cidr,
        ipv6Cidr = tunIpv6Cidr,
    )
}

internal data class LocalProxySettingsDraft(
    val transparentProxyPort: String = "",
    val bpf2SocksBridgePort: String = "",
    val socks5ProxyPort: String = "",
    val port: String = "",
    val enableDynamicPort: Boolean = false,
    val listenAllInterfaces: Boolean = false,
    val username: String = "",
    val password: String = "",
)

internal fun AppState.toLocalProxySettingsDraft(): LocalProxySettingsDraft {
    return LocalProxySettingsDraft(
        transparentProxyPort = transparentProxyPort,
        bpf2SocksBridgePort = bpf2SocksBridgePort,
        socks5ProxyPort = socks5ProxyPort,
        port = localProxyPort,
        enableDynamicPort = enableDynamicLocalProxyPort,
        listenAllInterfaces = localProxyListenAllInterfaces,
        username = localProxyUsername,
        password = localProxyPassword,
    )
}

internal fun AppState.withLocalProxySettings(draft: LocalProxySettingsDraft, editedRunMode: Int): AppState {
    if (runMode != editedRunMode) return this
    val updated = if (proxyRunning) this else copy(
        transparentProxyPort = if (runMode == RunModeTproxy) draft.transparentProxyPort.trim() else transparentProxyPort,
        bpf2SocksBridgePort = if (runMode == RunModeBpf2Socks) draft.bpf2SocksBridgePort.trim() else bpf2SocksBridgePort,
        socks5ProxyPort = if (runMode.usesRootSocksBridge()) draft.socks5ProxyPort.trim() else socks5ProxyPort,
    )
    if (usesRawMihomoConfig()) return updated
    return updated.copy(
        localProxyPort = draft.port.trim(),
        enableDynamicLocalProxyPort = draft.enableDynamicPort,
        localProxyListenAllInterfaces = draft.listenAllInterfaces,
        localProxyUsername = draft.username.trim(),
        localProxyPassword = draft.password,
    )
}

internal data class DnsSettingsDraft(
    val enableLocalDns: Boolean = true,
    val overrideDns: Boolean = true,
    val dnsPreferH3: Boolean = false,
    val dnsUseHosts: Boolean = true,
    val dnsUseSystemHosts: Boolean = true,
    val dnsRespectRules: Boolean = false,
    val dnsEnhancedMode: Int = MihomoDnsModeRedirHost,
    val dnsStoreFakeIp: Boolean = true,
    val dnsFakeIpRange: String = "",
    val dnsFakeIpFilter: List<String> = emptyList(),
    val dnsDefaultNameserver: List<String> = emptyList(),
    val dnsNameserver: List<String> = emptyList(),
    val dnsNameserverPolicy: List<String> = emptyList(),
    val dnsProxyServerNameserver: List<String> = emptyList(),
    val dnsFallback: List<String> = emptyList(),
    val dnsFallbackFilterGeoip: Boolean = true,
    val dnsFallbackFilterGeoipCode: String = "",
    val dnsFallbackFilterGeosite: List<String> = emptyList(),
    val dnsFallbackFilterIpcidr: List<String> = emptyList(),
    val dnsFallbackFilterDomain: List<String> = emptyList(),
    val dnsHosts: List<String> = emptyList(),
)

internal fun AppState.toDnsSettingsDraft(): DnsSettingsDraft {
    return DnsSettingsDraft(
        enableLocalDns = enableLocalDns,
        overrideDns = overrideDns,
        dnsPreferH3 = dnsPreferH3,
        dnsUseHosts = dnsUseHosts,
        dnsUseSystemHosts = dnsUseSystemHosts,
        dnsRespectRules = dnsRespectRules,
        dnsEnhancedMode = dnsEnhancedMode,
        dnsStoreFakeIp = dnsStoreFakeIp,
        dnsFakeIpRange = dnsFakeIpRange,
        dnsFakeIpFilter = dnsFakeIpFilter,
        dnsDefaultNameserver = dnsDefaultNameserver,
        dnsNameserver = dnsNameserver,
        dnsNameserverPolicy = dnsNameserverPolicy,
        dnsProxyServerNameserver = dnsProxyServerNameserver,
        dnsFallback = dnsFallback,
        dnsFallbackFilterGeoip = dnsFallbackFilterGeoip,
        dnsFallbackFilterGeoipCode = dnsFallbackFilterGeoipCode,
        dnsFallbackFilterGeosite = dnsFallbackFilterGeosite,
        dnsFallbackFilterIpcidr = dnsFallbackFilterIpcidr,
        dnsFallbackFilterDomain = dnsFallbackFilterDomain,
        dnsHosts = dnsHosts,
    )
}

internal data class SnifferSettingsDraft(
    val overrideSniffer: Boolean = true,
    val enableSniffer: Boolean = true,
    val enableSnifferOverrideDestination: Boolean = true,
    val snifferForceDnsMapping: Boolean = true,
    val snifferParsePureIp: Boolean = true,
    val snifferHttpPorts: List<String> = DefaultMihomoSnifferHttpPorts,
    val snifferTlsPorts: List<String> = DefaultMihomoSnifferTlsPorts,
    val snifferQuicPorts: List<String> = DefaultMihomoSnifferQuicPorts,
    val snifferHttpOverrideDestinationMode: Int = MihomoSnifferProtocolOverrideFollowGlobal,
    val snifferTlsOverrideDestinationMode: Int = MihomoSnifferProtocolOverrideFollowGlobal,
    val snifferQuicOverrideDestinationMode: Int = MihomoSnifferProtocolOverrideFollowGlobal,
    val snifferForceDomain: List<String> = emptyList(),
    val snifferSkipDomain: List<String> = emptyList(),
    val snifferSkipSrcAddress: List<String> = emptyList(),
    val snifferSkipDstAddress: List<String> = emptyList(),
)

internal fun AppState.toSnifferSettingsDraft(): SnifferSettingsDraft {
    return SnifferSettingsDraft(
        overrideSniffer = overrideSniffer,
        enableSniffer = enableSniffer,
        enableSnifferOverrideDestination = enableSnifferOverrideDestination,
        snifferForceDnsMapping = snifferForceDnsMapping,
        snifferParsePureIp = snifferParsePureIp,
        snifferHttpPorts = snifferHttpPorts,
        snifferTlsPorts = snifferTlsPorts,
        snifferQuicPorts = snifferQuicPorts,
        snifferHttpOverrideDestinationMode = snifferHttpOverrideDestinationMode,
        snifferTlsOverrideDestinationMode = snifferTlsOverrideDestinationMode,
        snifferQuicOverrideDestinationMode = snifferQuicOverrideDestinationMode,
        snifferForceDomain = snifferForceDomain,
        snifferSkipDomain = snifferSkipDomain,
        snifferSkipSrcAddress = snifferSkipSrcAddress,
        snifferSkipDstAddress = snifferSkipDstAddress,
    )
}

internal data class OtherSettingsDraft(
    val enableGeodataMode: Boolean = false,
    val mihomoGeodataLoader: Int = DefaultMihomoGeodataLoader,
    val mihomoFindProcessMode: Int = MihomoFindProcessModeStrict,
    val mihomoControlPort: String = "",
    val mihomoControlPortFixed: Boolean = false,
    val mihomoControlSecret: String = "",
    val mihomoControlListenAllInterfaces: Boolean = false,
    val mihomoControlCorsAllowOrigins: List<String> = emptyList(),
    val mihomoControlCorsAllowPrivateNetwork: Boolean = true,
    val overrideMihomoExternalUi: Boolean = false,
    val mihomoExternalUi: String = "",
    val mihomoExternalUiUrl: String = "",
    val mihomoExternalUiName: String = "",
)

internal fun AppState.toOtherSettingsDraft(): OtherSettingsDraft {
    return OtherSettingsDraft(
        enableGeodataMode = enableGeodataMode,
        mihomoGeodataLoader = mihomoGeodataLoader,
        mihomoFindProcessMode = mihomoFindProcessMode,
        mihomoControlPort = mihomoControlPort,
        mihomoControlPortFixed = mihomoControlPortFixed,
        mihomoControlSecret = mihomoControlSecret,
        mihomoControlListenAllInterfaces = mihomoControlListenAllInterfaces,
        mihomoControlCorsAllowOrigins = mihomoControlCorsAllowOrigins,
        mihomoControlCorsAllowPrivateNetwork = mihomoControlCorsAllowPrivateNetwork,
        overrideMihomoExternalUi = overrideMihomoExternalUi,
        mihomoExternalUi = mihomoExternalUi,
        mihomoExternalUiUrl = mihomoExternalUiUrl,
        mihomoExternalUiName = mihomoExternalUiName,
    )
}

/** An unfixed port stays as resolved: the sheet only shows it. */
internal fun AppState.withOtherSettings(draft: OtherSettingsDraft): AppState {
    return copy(
        enableGeodataMode = draft.enableGeodataMode,
        mihomoGeodataLoader = draft.mihomoGeodataLoader,
        mihomoFindProcessMode = draft.mihomoFindProcessMode,
        mihomoControlPort = if (draft.mihomoControlPortFixed) draft.mihomoControlPort else mihomoControlPort,
        mihomoControlPortFixed = draft.mihomoControlPortFixed,
        mihomoControlSecret = draft.mihomoControlSecret,
        mihomoControlListenAllInterfaces = draft.mihomoControlListenAllInterfaces,
        mihomoControlCorsAllowOrigins = draft.mihomoControlCorsAllowOrigins,
        mihomoControlCorsAllowPrivateNetwork = draft.mihomoControlCorsAllowPrivateNetwork,
        overrideMihomoExternalUi = draft.overrideMihomoExternalUi,
        mihomoExternalUi = draft.mihomoExternalUi,
        mihomoExternalUiUrl = draft.mihomoExternalUiUrl,
        mihomoExternalUiName = draft.mihomoExternalUiName,
    )
}

