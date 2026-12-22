// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import app.AppState
import app.LocalAppServices
import app.R
import app.modes.RunModeBpf2Socks
import app.modes.RunModeTproxy
import app.modes.RunModeTun2Socks
import app.modes.RunModeVpnService
import engine.mihomo.mihomoControlExcludedPorts
import engine.mihomo.raw.usesRawMihomoConfig
import features.logs.AndroidAppLogger
import features.settings.servicecontrol.ServiceControlOperationState
import features.settings.sheets.AutoSwitchSettingsBottomSheet
import features.settings.sheets.ConnectionTestSettingsBottomSheet
import features.settings.sheets.DnsSettingsBottomSheet
import features.settings.sheets.ExternalInterfacesBottomSheet
import features.settings.sheets.IgnoredInterfacesBottomSheet
import features.settings.sheets.LocalProxySettingsBottomSheet
import features.settings.sheets.OtherSettingsBottomSheet
import features.settings.sheets.PersonalizationSettingsBottomSheet
import features.settings.sheets.PrivateAddressBottomSheet
import features.settings.sheets.ServiceControlBottomSheet
import features.settings.sheets.SnifferSettingsBottomSheet
import features.settings.sheets.TunBypassRuleSetBottomSheet
import features.settings.sheets.TunSettingsBottomSheet
import features.settings.sheets.TunSharedNetworkBottomSheet
import features.settings.sheets.sanitizeExternalInterfaces
import features.settings.sheets.sanitizeIgnoredInterfaceSelectors
import features.settings.sheets.sanitizePrivateAddressCidrs
import kotlinx.coroutines.CancellationException

@Composable
internal fun SettingsBottomSheetsHost(
    appState: AppState,
    sheetState: SettingsSheetState,
    showAutoSwitch: Boolean,
    tunStackOptions: List<String>,
    colorModeOptions: List<String>,
    keyColorOptions: List<String>,
    chartStyleOptions: List<String>,
    updateAppState: ((AppState) -> AppState) -> Unit,
) {
    val services = LocalAppServices.current
    val applyServiceControl = services.applyServiceControlUseCase
    val serviceControlFailedMessage = stringResource(R.string.settings_service_control_save_failed)
    val serviceControlSaving by ServiceControlOperationState.saving.collectAsState()
    val serviceControlError by ServiceControlOperationState.error.collectAsState()
    ConnectionTestSettingsBottomSheet(
        show = sheetState.showConnectionTestSettings,
        overridesEnabled = !appState.usesRawMihomoConfig(),
        draft = sheetState.connectionTestSettingsDraft,
        onDraftChange = { sheetState.connectionTestSettingsDraft = it },
        onDismissRequest = { sheetState.showConnectionTestSettings = false },
        onSave = { draft ->
            updateAppState { state -> state.withConnectionTestSettings(draft) }
            sheetState.showConnectionTestSettings = false
        },
    )
    AutoSwitchSettingsBottomSheet(
        show = showAutoSwitch && sheetState.showAutoSwitch,
        appState = appState,
        overridesEnabled = !appState.usesRawMihomoConfig(),
        draft = sheetState.autoSwitchDraft,
        onDraftChange = { sheetState.autoSwitchDraft = it },
        onDismissRequest = { sheetState.showAutoSwitch = false },
        onSave = { settings ->
            updateAppState { it.copy(autoSwitch = settings.normalized()) }
            sheetState.showAutoSwitch = false
        },
    )
    LocalProxySettingsBottomSheet(
        show = sheetState.showLocalProxySettings,
        showInboundProxyPort = appState.runMode == RunModeTproxy ||
            appState.runMode == RunModeTun2Socks ||
            appState.runMode == RunModeBpf2Socks,
        useTun2SocksProxyPort = appState.runMode == RunModeTun2Socks,
        useBpf2SocksProxyPort = appState.runMode == RunModeBpf2Socks,
        lockInboundProxyPort = (appState.runMode == RunModeTproxy ||
            appState.runMode == RunModeTun2Socks ||
            appState.runMode == RunModeBpf2Socks) &&
            appState.proxyRunning,
        inboundProxyPort = when (appState.runMode) {
            RunModeTun2Socks -> {
                sheetState.localProxySettingsDraft.socks5ProxyPort
            }
            RunModeBpf2Socks -> {
                sheetState.localProxySettingsDraft.socks5ProxyPort
            }
            else -> {
                sheetState.localProxySettingsDraft.transparentProxyPort
            }
        },
        bpf2SocksBridgePort = sheetState.localProxySettingsDraft.bpf2SocksBridgePort,
        port = sheetState.localProxySettingsDraft.port,
        enableDynamicPort = sheetState.localProxySettingsDraft.enableDynamicPort,
        listenAllInterfaces = sheetState.localProxySettingsDraft.listenAllInterfaces,
        username = sheetState.localProxySettingsDraft.username,
        password = sheetState.localProxySettingsDraft.password,
        onInboundProxyPortChange = {
            sheetState.localProxySettingsDraft = when (appState.runMode) {
                RunModeTun2Socks -> {
                    sheetState.localProxySettingsDraft.copy(socks5ProxyPort = it)
                }
                RunModeBpf2Socks -> {
                    sheetState.localProxySettingsDraft.copy(socks5ProxyPort = it)
                }
                else -> {
                    sheetState.localProxySettingsDraft.copy(transparentProxyPort = it)
                }
            }
        },
        onBpf2SocksBridgePortChange = {
            sheetState.localProxySettingsDraft = sheetState.localProxySettingsDraft.copy(bpf2SocksBridgePort = it)
        },
        onPortChange = {
            sheetState.localProxySettingsDraft = sheetState.localProxySettingsDraft.copy(
                port = it,
            )
        },
        onEnableDynamicPortChange = {
            sheetState.localProxySettingsDraft = sheetState.localProxySettingsDraft.copy(enableDynamicPort = it)
        },
        onListenAllInterfacesChange = {
            sheetState.localProxySettingsDraft = sheetState.localProxySettingsDraft.copy(listenAllInterfaces = it)
        },
        onUsernameChange = {
            sheetState.localProxySettingsDraft = sheetState.localProxySettingsDraft.copy(username = it)
        },
        onPasswordChange = {
            sheetState.localProxySettingsDraft = sheetState.localProxySettingsDraft.copy(password = it)
        },
        onDismissRequest = { sheetState.showLocalProxySettings = false },
        onSave = { inboundProxyPort, bpf2SocksBridgePort, port, enableDynamicPort, listenAllInterfaces, username, password ->
            updateAppState { state ->
                val lockInboundProxyPort = (state.runMode == RunModeTproxy ||
                    state.runMode == RunModeTun2Socks ||
                    state.runMode == RunModeBpf2Socks) &&
                    state.proxyRunning
                state.copy(
                    transparentProxyPort = when {
                        lockInboundProxyPort -> state.transparentProxyPort
                        state.runMode == RunModeTproxy -> inboundProxyPort
                        else -> state.transparentProxyPort
                    },
                    socks5ProxyPort = when {
                        lockInboundProxyPort -> state.socks5ProxyPort
                        state.runMode == RunModeTun2Socks || state.runMode == RunModeBpf2Socks -> inboundProxyPort
                        else -> state.socks5ProxyPort
                    },
                    bpf2SocksBridgePort = when {
                        lockInboundProxyPort -> state.bpf2SocksBridgePort
                        state.runMode == RunModeBpf2Socks -> bpf2SocksBridgePort
                        else -> state.bpf2SocksBridgePort
                    },
                    localProxyPort = port,
                    enableDynamicLocalProxyPort = enableDynamicPort,
                    localProxyListenAllInterfaces = listenAllInterfaces,
                    localProxyUsername = username,
                    localProxyPassword = password,
                )
            }
            sheetState.showLocalProxySettings = false
        },
    )
    TunSettingsBottomSheet(
        show = sheetState.showTunSettings,
        tunStackOptions = tunStackOptions,
        tunStack = sheetState.tunSettingsDraft.tunStack,
        congestionController = sheetState.tunSettingsDraft.congestionController,
        mtu = sheetState.tunSettingsDraft.mtu,
        vpnDns = sheetState.tunSettingsDraft.vpnDns,
        ipv4Cidr = sheetState.tunSettingsDraft.ipv4Cidr,
        ipv6Cidr = sheetState.tunSettingsDraft.ipv6Cidr,
        showTunStack = appState.showMihomoTunStackSettings,
        showVpnDns = appState.runMode == RunModeVpnService,
        onTunStackChange = { sheetState.tunSettingsDraft = sheetState.tunSettingsDraft.copy(tunStack = it) },
        onCongestionControllerChange = {
            sheetState.tunSettingsDraft = sheetState.tunSettingsDraft.copy(congestionController = it)
        },
        onMtuChange = {
            sheetState.tunSettingsDraft = sheetState.tunSettingsDraft.copy(mtu = it)
        },
        onVpnDnsChange = { sheetState.tunSettingsDraft = sheetState.tunSettingsDraft.copy(vpnDns = it) },
        onIpv4CidrChange = { sheetState.tunSettingsDraft = sheetState.tunSettingsDraft.copy(ipv4Cidr = it) },
        onIpv6CidrChange = { sheetState.tunSettingsDraft = sheetState.tunSettingsDraft.copy(ipv6Cidr = it) },
        onDismissRequest = { sheetState.showTunSettings = false },
        onSave = { tunStack, congestionController, mtu, vpnDns, ipv4Cidr, ipv6Cidr ->
            updateAppState { state ->
                state.copy(
                    mihomoTunStack = if (state.showMihomoTunStackSettings) tunStack else state.mihomoTunStack,
                    mihomoTunCongestionController = if (!state.showMihomoTunStackSettings) {
                        state.mihomoTunCongestionController
                    } else {
                        congestionController
                    },
                    tunMtu = mtu,
                    tunVpnDns = if (state.runMode == RunModeVpnService) vpnDns else state.tunVpnDns,
                    tunIpv4Cidr = ipv4Cidr,
                    tunIpv6Cidr = ipv6Cidr,
                )
            }
            sheetState.showTunSettings = false
        },
    )
    DnsSettingsBottomSheet(
        show = sheetState.showDnsSettings,
        draft = sheetState.dnsSettingsDraft,
        onDraftChange = { sheetState.dnsSettingsDraft = it },
        onDismissRequest = { sheetState.showDnsSettings = false },
        onSave = { draft ->
            updateAppState { state ->
                state.copy(
                    enableLocalDns = draft.enableLocalDns,
                    overrideDns = draft.overrideDns,
                    dnsPreferH3 = draft.dnsPreferH3,
                    dnsUseHosts = draft.dnsUseHosts,
                    dnsUseSystemHosts = draft.dnsUseSystemHosts,
                    dnsRespectRules = draft.dnsRespectRules,
                    dnsEnhancedMode = draft.dnsEnhancedMode,
                    dnsStoreFakeIp = draft.dnsStoreFakeIp,
                    dnsFakeIpRange = draft.dnsFakeIpRange,
                    dnsFakeIpFilter = draft.dnsFakeIpFilter,
                    dnsDefaultNameserver = draft.dnsDefaultNameserver,
                    dnsNameserver = draft.dnsNameserver,
                    dnsNameserverPolicy = draft.dnsNameserverPolicy,
                    dnsProxyServerNameserver = draft.dnsProxyServerNameserver,
                    dnsFallback = draft.dnsFallback,
                    dnsFallbackFilterGeoip = draft.dnsFallbackFilterGeoip,
                    dnsFallbackFilterGeoipCode = draft.dnsFallbackFilterGeoipCode,
                    dnsFallbackFilterGeosite = draft.dnsFallbackFilterGeosite,
                    dnsFallbackFilterIpcidr = draft.dnsFallbackFilterIpcidr,
                    dnsFallbackFilterDomain = draft.dnsFallbackFilterDomain,
                    dnsHosts = draft.dnsHosts,
                )
            }
            sheetState.showDnsSettings = false
        },
    )
    OtherSettingsBottomSheet(
        show = sheetState.showOtherSettings,
        draft = sheetState.otherSettingsDraft,
        reservedPorts = appState.mihomoControlExcludedPorts(),
        showExternalControl = appState.runMode != RunModeVpnService,
        onDraftChange = { sheetState.otherSettingsDraft = it },
        onDismissRequest = { sheetState.showOtherSettings = false },
        onSave = { draft ->
            updateAppState { state -> state.withOtherSettings(draft) }
            sheetState.showOtherSettings = false
        },
    )
    SnifferSettingsBottomSheet(
        show = sheetState.showSnifferSettings,
        draft = sheetState.snifferSettingsDraft,
        onDraftChange = { sheetState.snifferSettingsDraft = it },
        onDismissRequest = { sheetState.showSnifferSettings = false },
        onSave = { draft ->
            updateAppState { state ->
                state.copy(
                    overrideSniffer = draft.overrideSniffer,
                    enableSniffer = draft.enableSniffer,
                    enableSnifferOverrideDestination = draft.enableSnifferOverrideDestination,
                    snifferForceDnsMapping = draft.snifferForceDnsMapping,
                    snifferParsePureIp = draft.snifferParsePureIp,
                    snifferHttpPorts = draft.snifferHttpPorts,
                    snifferTlsPorts = draft.snifferTlsPorts,
                    snifferQuicPorts = draft.snifferQuicPorts,
                    snifferHttpOverrideDestinationMode = draft.snifferHttpOverrideDestinationMode,
                    snifferTlsOverrideDestinationMode = draft.snifferTlsOverrideDestinationMode,
                    snifferQuicOverrideDestinationMode = draft.snifferQuicOverrideDestinationMode,
                    snifferForceDomain = draft.snifferForceDomain,
                    snifferSkipDomain = draft.snifferSkipDomain,
                    snifferSkipSrcAddress = draft.snifferSkipSrcAddress,
                    snifferSkipDstAddress = draft.snifferSkipDstAddress,
                )
            }
            sheetState.showSnifferSettings = false
        },
    )
    TunBypassRuleSetBottomSheet(
        show = sheetState.showTunBypassRuleSets,
        appState = appState,
        selectedTags = sheetState.tunBypassRuleSetTagsDraft,
        onSelectedTagsChange = { sheetState.tunBypassRuleSetTagsDraft = it },
        onDismissRequest = { sheetState.showTunBypassRuleSets = false },
        onSave = { tags ->
            updateAppState { it.copy(tunBypassRuleSetTags = tags) }
            sheetState.showTunBypassRuleSets = false
        },
    )
    TunSharedNetworkBottomSheet(
        show = sheetState.showTunSharedNetwork,
        interfaces = sheetState.tunSharedNetworkInterfacesDraft,
        onInterfacesChange = { sheetState.tunSharedNetworkInterfacesDraft = it },
        onDismissRequest = { sheetState.showTunSharedNetwork = false },
        onSave = { interfaces ->
            updateAppState { it.copy(tunSharedNetworkInterfaces = interfaces) }
            sheetState.showTunSharedNetwork = false
        },
    )
    ExternalInterfacesBottomSheet(
        show = sheetState.showExternalInterfaces,
        selectedInterfaces = sheetState.externalInterfacesDraft,
        onSelectedInterfacesChange = { sheetState.externalInterfacesDraft = it.sanitizeExternalInterfaces() },
        onDismissRequest = { sheetState.showExternalInterfaces = false },
        onSave = { interfaces ->
            updateAppState { state -> state.copy(externalInterfaces = interfaces.sanitizeExternalInterfaces()) }
            sheetState.showExternalInterfaces = false
        },
    )
    if (sheetState.showServiceControl) {
        DisposableEffect(Unit) {
            val observation = ServiceControlOperationState.observeSheet()
            onDispose { observation.close() }
        }
    }
    ServiceControlBottomSheet(
        show = sheetState.showServiceControl,
        saving = serviceControlSaving,
        draft = sheetState.serviceControlDraft,
        runtimeError = serviceControlError,
        onDraftChange = {
            ServiceControlOperationState.clearError()
            sheetState.serviceControlDraft = it
        },
        onDismissRequest = {
            if (!serviceControlSaving) sheetState.showServiceControl = false
        },
        onSave = { draft ->
            if (!serviceControlSaving) {
                ServiceControlOperationState.launch(services.appScope) {
                    try {
                        val applied = applyServiceControl.apply(appState, draft)
                        updateAppState { current ->
                            current.copy(
                                serviceControl = applied.serviceControl,
                                proxyRunning = applied.proxyRunning,
                                localProxyPort = applied.localProxyPort,
                            )
                        }
                        sheetState.showServiceControl = false
                    } catch (error: Throwable) {
                        if (error is CancellationException) throw error
                        AndroidAppLogger.error("ServiceControl", "Failed to restart asteriskd", error)
                        val message = error.message?.takeIf(String::isNotBlank)
                            ?: serviceControlFailedMessage
                        if (!ServiceControlOperationState.reportError(message)) {
                            services.tipNotifier.show(message)
                        }
                    }
                }
            }
        },
    )
    IgnoredInterfacesBottomSheet(
        show = sheetState.showIgnoredInterfaces,
        selectedInterfaces = sheetState.ignoredInterfacesDraft,
        onSelectedInterfacesChange = {
            sheetState.ignoredInterfacesDraft = it.sanitizeIgnoredInterfaceSelectors()
        },
        onDismissRequest = { sheetState.closeIgnoredInterfaces() },
        onSave = { interfaces ->
            updateAppState { state ->
                state.copy(ignoredInterfaces = interfaces)
            }
            sheetState.closeIgnoredInterfaces()
        },
    )
    PrivateAddressBottomSheet(
        show = sheetState.showPrivateAddresses,
        selectedCidrs = sheetState.privateAddressCidrsDraft,
        onSelectedCidrsChange = { sheetState.privateAddressCidrsDraft = it.sanitizePrivateAddressCidrs() },
        onDismissRequest = { sheetState.showPrivateAddresses = false },
        onSave = { cidrs ->
            updateAppState { state -> state.copy(privateAddressCidrs = cidrs.sanitizePrivateAddressCidrs()) }
            sheetState.showPrivateAddresses = false
        },
    )

    // Appearance > 个性化 — apply-immediately popup for theme, accent colour,
    // network activity chart style and the auto-hide navigation bar switch.
    PersonalizationSettingsBottomSheet(
        show = sheetState.showPersonalizationSettings,
        onDismissRequest = { sheetState.showPersonalizationSettings = false },
    ) {
        PersonalizationSettingsContent(
            colorModeOptions = colorModeOptions,
            colorMode = appState.colorMode,
            keyColorOptions = keyColorOptions,
            seedIndex = appState.seedIndex,
            chartStyleOptions = chartStyleOptions,
            networkActivityStyle = appState.networkActivityStyle,
            navigationBarStyle = appState.navigationBarStyle,
            mainSwitchLocation = appState.mainSwitchLocation,
            quickSettingsTileLongPress = appState.quickSettingsTileLongPress,
            autoHideNavigationBar = appState.autoHideNavigationBar,
            onColorModeChange = { index ->
                updateAppState { state -> state.copy(colorMode = index) }
            },
            onSeedIndexChange = { index ->
                updateAppState { state -> state.copy(seedIndex = index) }
            },
            onNetworkActivityStyleChange = { index ->
                updateAppState { state -> state.copy(networkActivityStyle = index) }
            },
            onNavigationBarStyleChange = { style ->
                updateAppState { state -> state.copy(navigationBarStyle = style) }
            },
            onMainSwitchLocationChange = { location ->
                updateAppState { state -> state.copy(mainSwitchLocation = location) }
            },
            onQuickSettingsTileLongPressChange = { action ->
                updateAppState { state -> state.copy(quickSettingsTileLongPress = action) }
            },
            onAutoHideNavigationBarChange = { enabled ->
                updateAppState { state -> state.copy(autoHideNavigationBar = enabled) }
            },
        )
    }
}
