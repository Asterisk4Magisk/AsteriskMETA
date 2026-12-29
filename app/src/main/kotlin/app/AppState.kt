// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package app

import engine.network.withoutIpv6FakeIpPool

import app.modes.ColorModeSystem
import app.modes.LanguageModeSystem
import app.modes.MainSwitchLocationNavigationBar
import app.modes.QuickSettingsTileLongPressOpenApp
import app.modes.NavigationBarStyleClassic
import app.modes.NetworkActivityStyleDotted
import app.modes.MihomoModeRule
import app.modes.MihomoProxyGroupLayoutTabs
import app.modes.MihomoProxyLayoutAuto
import app.modes.MihomoProxySortDefault
import app.modes.MihomoTunStackMips
import engine.mihomo.DefaultMihomoTunCongestionController
import app.modes.ProxyAppListModeGlobal
import app.modes.RunModeVpnService
import app.modes.supportsAppListEnhancement
import app.modes.isRootRunMode
import engine.proxy.DefaultRootSocks5Port
import engine.root.RootModeEngine
import engine.vpn.VpnDefaults
import engine.mihomo.DefaultMihomoDnsDefaultNameserver
import engine.mihomo.DefaultMihomoDnsFakeIpFilter
import engine.mihomo.DefaultMihomoDnsFakeIpRange
import engine.mihomo.DefaultMihomoDnsFallback
import engine.mihomo.DefaultMihomoDnsFallbackFilterDomain
import engine.mihomo.DefaultMihomoDnsFallbackFilterIpcidr
import engine.mihomo.DefaultMihomoDnsNameserver
import engine.mihomo.DefaultMihomoDnsNameserverPolicy
import engine.mihomo.DefaultMihomoDnsProxyServerNameserver
import engine.mihomo.DefaultMihomoControlPort
import engine.mihomo.DefaultMihomoSnifferHttpPorts
import engine.mihomo.DefaultMihomoSnifferQuicPorts
import engine.mihomo.DefaultMihomoSnifferTlsPorts
import engine.mihomo.MihomoFindProcessModeStrict
import engine.mihomo.DefaultMihomoGeodataLoader
import engine.mihomo.MihomoDnsModeFakeIp
import engine.mihomo.MihomoDnsModeRedirHost
import engine.mihomo.MihomoSnifferProtocolOverrideFollowGlobal
import features.mihomo.context.AppProxyGroupBinding
import features.resources.ResourceFileSourceMetaCubeXGithub
import features.settings.servicecontrol.ServiceControlSettings
import features.settings.AutoSwitchSettings
import features.settings.DefaultConnectionTestConcurrent
import features.settings.DefaultConnectionTestTimeoutMillis
import features.settings.DefaultConnectionTestOverrideUnifiedDelay
import features.settings.DefaultConnectionTestUrl

data class AppState(
    val colorMode: Int = ColorModeSystem,
    val languageMode: Int = LanguageModeSystem,
    val seedIndex: Int = 0,
    val networkActivityStyle: Int = NetworkActivityStyleDotted,
    val hideRecentTasks: Boolean = false,
    val allowScreenshots: Boolean = true,
    val hideLauncherIcon: Boolean = false,
    val autoHideNavigationBar: Boolean = false,
    val navigationBarStyle: Int = NavigationBarStyleClassic,
    val mainSwitchLocation: Int = MainSwitchLocationNavigationBar,
    val quickSettingsTileLongPress: Int = QuickSettingsTileLongPressOpenApp,

    val mihomoProfiles: List<MihomoProfileState> = DefaultMihomoProfiles,
    val nextMihomoProfileId: Int = 1,
    val selectedMihomoProfileId: Int = DefaultMihomoProfileId,
    val mihomoOverrideScripts: List<MihomoOverrideScriptState> = emptyList(),
    val nextMihomoOverrideScriptId: Int = 1,

    val runMode: Int = RunModeVpnService,
    val mihomoMode: Int = MihomoModeRule,
    val mihomoProxyInterruptConnections: Boolean = false,
    val mihomoProxyExcludeNotSelectable: Boolean = false,
    val mihomoProxyLayout: Int = MihomoProxyLayoutAuto,
    val mihomoProxyGroupLayout: Int = MihomoProxyGroupLayoutTabs,
    val mihomoProxySort: Int = MihomoProxySortDefault,
    val enableAppProxyGroupSelection: Boolean = false,
    val appProxyGroupBindings: List<AppProxyGroupBinding> = emptyList(),
    val autoSwitch: AutoSwitchSettings = AutoSwitchSettings(),
    val mihomoTunStack: Int = MihomoTunStackMips,
    val mihomoTunCongestionController: String = DefaultMihomoTunCongestionController,
    val mihomoControlPort: String = DefaultMihomoControlPort.toString(),
    val mihomoControlSecret: String = "",
    /** Keeps [mihomoControlPort] as typed: a conflict fails the start instead of picking another port. */
    val mihomoControlPortFixed: Boolean = false,
    val mihomoControlListenAllInterfaces: Boolean = false,
    /** Empty keeps Mihomo's default, which allows every origin. */
    val mihomoControlCorsAllowOrigins: List<String> = emptyList(),
    val mihomoControlCorsAllowPrivateNetwork: Boolean = true,
    /** Off keeps the profile's external-ui keys. */
    val overrideMihomoExternalUi: Boolean = false,
    val mihomoExternalUi: String = "",
    val mihomoExternalUiUrl: String = "",
    val mihomoExternalUiName: String = "",
    val enableLocalDns: Boolean = true,

    val localProxyPort: String = VpnDefaults.LOCAL_PROXY_PORT.toString(),
    val enableDynamicLocalProxyPort: Boolean = false,
    val localProxyListenAllInterfaces: Boolean = false,
    val localProxyUsername: String = "",
    val localProxyPassword: String = "",
    val enableVpnPrivateAddressBypass: Boolean = false,
    val enableVpnAppBypass: Boolean = false,
    val enableVpnAppendHttpProxy: Boolean = false,
    val enableVpnHevTun: Boolean = false,

    /**
     * Starts the VPN Service by itself after boot, and restores it after an app update. VPN
     * Service mode only: ROOT modes bring their own boot entry ([enableRootBootScript]).
     */
    val enableAutoConnect: Boolean = false,
    val tunMtu: String = VpnDefaults.MTU.toString(),
    val tunVpnDns: String = VpnDefaults.IPV4_DNS,
    val tunIpv4Cidr: String = VpnDefaults.IPV4_CIDR,
    val tunIpv6Cidr: String = VpnDefaults.IPV6_CIDR,

    val proxyRunning: Boolean = false,

    val connectionTestUrl: String = DefaultConnectionTestUrl,
    val connectionTestConcurrent: Int = DefaultConnectionTestConcurrent,
    val connectionTestTimeoutMillis: Int = DefaultConnectionTestTimeoutMillis,
    /** True forces `unified-delay: true`; false preserves the profile or override script value. */
    val overrideUnifiedDelay: Boolean = DefaultConnectionTestOverrideUnifiedDelay,
    val coreLogLevel: Int = 3,
    val enableGeodataMode: Boolean = false,
    val enableTrafficStatsNotification: Boolean = false,
    val enableBroadcastControl: Boolean = false,
    val mihomoGeodataLoader: Int = DefaultMihomoGeodataLoader,
    val mihomoFindProcessMode: Int = MihomoFindProcessModeStrict,
    val enableResourceAutoUpdate: Boolean = false,
    val resourceAutoUpdateInterval: String = "24",
    val resourceFileSource: Int = ResourceFileSourceMetaCubeXGithub,
    val customResourceFileGeoIpUrl: String = "",
    val customResourceFileGeoSiteUrl: String = "",
    val customResourceFileMmdbUrl: String = "",
    val customResourceFileCountryMmdbUrl: String = "",
    val customResourceFileAsnUrl: String = "",
    val customResourceFileDirectCidrIpv4Url: String = "",
    val customResourceFileDirectCidrIpv6Url: String = "",
    /** Off keeps the profile's sniffer block. */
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

    val enableIpv6: Boolean = false,
    val enableIpv6Prefer: Boolean = false,

    val overrideDns: Boolean = true,
    val dnsPreferH3: Boolean = false,
    val dnsUseHosts: Boolean = true,
    val dnsUseSystemHosts: Boolean = true,
    val dnsRespectRules: Boolean = false,
    val dnsEnhancedMode: Int = MihomoDnsModeRedirHost,
    val dnsStoreFakeIp: Boolean = true,
    val dnsFakeIpRange: String = DefaultMihomoDnsFakeIpRange,
    val dnsFakeIpFilter: List<String> = DefaultMihomoDnsFakeIpFilter,
    val dnsDefaultNameserver: List<String> = DefaultMihomoDnsDefaultNameserver,
    val dnsNameserver: List<String> = DefaultMihomoDnsNameserver,
    val dnsNameserverPolicy: List<String> = DefaultMihomoDnsNameserverPolicy,
    val dnsProxyServerNameserver: List<String> = DefaultMihomoDnsProxyServerNameserver,
    val dnsFallback: List<String> = DefaultMihomoDnsFallback,
    val dnsFallbackFilterGeoip: Boolean = true,
    val dnsFallbackFilterGeoipCode: String = "CN",
    val dnsFallbackFilterGeosite: List<String> = emptyList(),
    val dnsFallbackFilterIpcidr: List<String> = DefaultMihomoDnsFallbackFilterIpcidr,
    val dnsFallbackFilterDomain: List<String> = DefaultMihomoDnsFallbackFilterDomain,
    val dnsHosts: List<String> = emptyList(),

    val transparentProxyPort: String = RootModeEngine.DefaultTproxyPort.toString(),
    val enableRootBootScript: Boolean = false,
    val enableAppListEnhancement: Boolean = false,
    val enableRootEbpfRules: Boolean = false,
    val enableRootEbpfDirectCidrBypass: Boolean = false,
    val enableRootSleepSupport: Boolean = false,
    val enableRootFakeIcmp: Boolean = false,
    val enableRootIpv6Disabler: Boolean = false,
    val socks5ProxyPort: String = DefaultRootSocks5Port.toString(),
    val bpf2SocksBridgePort: String = RootModeEngine.DefaultBpf2SocksBridgePort.toString(),

    val serviceControl: ServiceControlSettings = ServiceControlSettings(),

    val tunSharedNetworkInterfaces: List<String> = emptyList(),
    val tunBypassRuleSetTags: List<String> = emptyList(),
    val externalInterfaces: List<String> = emptyList(),
    val ignoredInterfaces: List<String> = emptyList(),
    val privateAddressCidrs: List<String> = emptyList(),

    val proxyAppListMode: Int = ProxyAppListModeGlobal,
    val proxyAppListSelectedApps: List<String> = emptyList(),
)

val AppState.rootIpv6DataPathEnabled: Boolean
    get() = enableIpv6 || (enableLocalDns && !enableRootIpv6Disabler)

val AppState.effectiveFakeIpEnabled: Boolean
    get() = enableLocalDns && dnsEnhancedMode == MihomoDnsModeFakeIp

val AppState.requiresGlobalProxyAppMode: Boolean
    get() = runMode.isRootRunMode() && effectiveFakeIpEnabled &&
        !(enableAppListEnhancement && runMode.supportsAppListEnhancement())

internal fun AppState.withCompatibleProxyAppListMode(): AppState {
    val pool = dnsFakeIpRange.withoutIpv6FakeIpPool()
    val mode = if (requiresGlobalProxyAppMode) ProxyAppListModeGlobal else proxyAppListMode
    return if (pool != dnsFakeIpRange || mode != proxyAppListMode) {
        copy(dnsFakeIpRange = pool, proxyAppListMode = mode)
    } else {
        this
    }
}

