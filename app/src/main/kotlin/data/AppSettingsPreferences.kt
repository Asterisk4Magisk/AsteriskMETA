// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package data

import android.content.Context
import android.content.SharedPreferences
import features.settings.withNormalizedConnectionTestSettings
import features.settings.ConnectionTestDefaultsVersion
import features.settings.migrateConnectionTestDefaults
import app.AppState
import features.settings.AutoSwitchSettings
import engine.mihomo.normalizeMihomoGeodataLoader
import engine.mihomo.normalizeMihomoTunCongestionController
import features.settings.servicecontrol.ServiceControlSchedule
import features.settings.servicecontrol.ServiceControlKeyguard
import features.settings.servicecontrol.ServiceControlSettings
import features.settings.servicecontrol.ServiceControlWifi
import features.settings.servicecontrol.ServiceControlWifiRule
import app.modes.normalizeColorMode
import app.modes.normalizeMainSwitchLocation
import app.modes.normalizeQuickSettingsTileLongPress
import app.modes.normalizeNavigationBarStyle
import app.modes.normalizeNetworkActivityStyle
import androidx.core.content.edit
import features.settings.servicecontrol.normalizeServiceControlSettings
import java.util.UUID

internal class AppSettingsPreferences(
    context: Context,
) {
    private val preferences = context.getSharedPreferences(PreferencesName, Context.MODE_PRIVATE)

    @android.annotation.SuppressLint("UseKtx") // Check that the installation identity was persisted before sending it.
    fun getOrCreateSubscriptionHwid(): String = synchronized(SubscriptionHwidLock) {
        preferences.getString(KeySubscriptionHwid, null)
            ?.takeIf(String::isNotBlank)
            ?: UUID.randomUUID().toString().also { generated ->
                check(preferences.edit().putString(KeySubscriptionHwid, generated).commit()) {
                    "Failed to persist subscription HWID"
                }
            }
    }

    fun load(): AppState {
        val defaults = AppState()
        val defaultsVersion = preferences.getInt(KeyConnectionTestDefaultsVersion, 0)
        if (defaultsVersion < ConnectionTestDefaultsVersion) {
            val migrated = migrateConnectionTestDefaults(
                preferences.getString(KeyConnectionTestUrl, defaults.connectionTestUrl) ?: defaults.connectionTestUrl,
                preferences.getInt(KeyConnectionTestConcurrent, defaults.connectionTestConcurrent),
                defaultsVersion,
            )
            // Persist both values and their migration marker in the same preferences transaction.
            preferences.edit {
                putString(KeyConnectionTestUrl, migrated.url)
                putInt(KeyConnectionTestConcurrent, migrated.concurrent)
                putInt(KeyConnectionTestDefaultsVersion, migrated.version)
            }
        }
        val mihomoControlSecret = preferences.getString(KeyMihomoControlSecret, null)
            ?.takeIf(String::isNotBlank)
            ?: UUID.randomUUID().toString().also { secret ->
                preferences.edit { putString(KeyMihomoControlSecret, secret) }
            }

        return defaults.copy(
            colorMode = normalizeColorMode(preferences.getInt(KeyColorMode, defaults.colorMode)),
            networkActivityStyle = normalizeNetworkActivityStyle(
                preferences.getInt(KeyNetworkActivityStyle, defaults.networkActivityStyle),
            ),
            languageMode = preferences.getInt(KeyLanguageMode, defaults.languageMode),
            seedIndex = preferences.getInt(KeySeedIndex, defaults.seedIndex),
            hideRecentTasks = preferences.getBoolean(KeyHideRecentTasks, defaults.hideRecentTasks),
            allowScreenshots = preferences.getBoolean(KeyAllowScreenshots, defaults.allowScreenshots),
            hideLauncherIcon = preferences.getBoolean(KeyHideLauncherIcon, defaults.hideLauncherIcon),
            autoHideNavigationBar = preferences.getBoolean(
                KeyAutoHideNavigationBar,
                defaults.autoHideNavigationBar,
            ),
            navigationBarStyle = normalizeNavigationBarStyle(
                preferences.getInt(KeyNavigationBarStyle, defaults.navigationBarStyle),
            ),
            mainSwitchLocation = normalizeMainSwitchLocation(
                preferences.getInt(KeyMainSwitchLocation, defaults.mainSwitchLocation),
            ),
            quickSettingsTileLongPress = normalizeQuickSettingsTileLongPress(
                preferences.getInt(KeyQuickSettingsTileLongPress, defaults.quickSettingsTileLongPress),
            ),
            nextMihomoProfileId = preferences.getInt(KeyNextMihomoProfileId, defaults.nextMihomoProfileId),
            nextMihomoOverrideScriptId = preferences.getInt(
                KeyNextMihomoOverrideScriptId,
                defaults.nextMihomoOverrideScriptId,
            ),
            selectedMihomoProfileId = preferences.getInt(
                KeySelectedMihomoProfileId,
                defaults.selectedMihomoProfileId,
            ),
            runMode = preferences.getInt(KeyRunMode, defaults.runMode),
            mihomoMode = preferences.getInt(KeyMihomoMode, defaults.mihomoMode),
            mihomoProxyInterruptConnections = preferences.getBoolean(
                KeyMihomoProxyInterruptConnections,
                defaults.mihomoProxyInterruptConnections,
            ),
            mihomoProxyExcludeNotSelectable = preferences.getBoolean(
                KeyMihomoProxyExcludeNotSelectable,
                defaults.mihomoProxyExcludeNotSelectable,
            ),
            mihomoProxyLayout = preferences.getInt(KeyMihomoProxyLayout, defaults.mihomoProxyLayout),
            mihomoProxyGroupLayout = preferences.getInt(KeyMihomoProxyGroupLayout, defaults.mihomoProxyGroupLayout),
            mihomoProxySort = preferences.getInt(KeyMihomoProxySort, defaults.mihomoProxySort),
            enableAppProxyGroupSelection = preferences.getBoolean(
                KeyEnableAppProxyGroupSelection,
                defaults.enableAppProxyGroupSelection,
            ),
            appProxyGroupBindings = preferences.getString(KeyAppProxyGroupBindings, null)
                ?.let(AppProxyGroupBindingsJson::decode)
                ?: defaults.appProxyGroupBindings,
            autoSwitch = AutoSwitchSettings(
                enabled = preferences.getBoolean(KeyAutoSwitchEnabled, defaults.autoSwitch.enabled),
                restore = preferences.getBoolean(KeyAutoSwitchRestore, defaults.autoSwitch.restore),
                profileId = preferences.getInt(KeyAutoSwitchProfileId, defaults.autoSwitch.profileId),
                groups = preferences.getStringList(KeyAutoSwitchGroups, defaults.autoSwitch.groups),
                preferredRegions = preferences.getStringList(KeyAutoSwitchRegions, defaults.autoSwitch.preferredRegions),
                preferredKeywords = preferences.getStringList(KeyAutoSwitchKeywords, defaults.autoSwitch.preferredKeywords),
                failureThreshold = preferences.getInt(KeyAutoSwitchFailures, defaults.autoSwitch.failureThreshold),
                intervalSeconds = preferences.getInt(KeyAutoSwitchInterval, defaults.autoSwitch.intervalSeconds),
                expectedDelayMillis = preferences.getInt(KeyAutoSwitchExpectedDelay, defaults.autoSwitch.expectedDelayMillis),
            ).normalized(),
            mihomoTunStack = preferences.getInt(KeyMihomoTunStack, defaults.mihomoTunStack),
            mihomoTunCongestionController = normalizeMihomoTunCongestionController(
                preferences.getString(KeyMihomoTunCongestionController, defaults.mihomoTunCongestionController)
                    ?: defaults.mihomoTunCongestionController,
            ),
            mihomoControlPort = preferences.getString(
                KeyMihomoControlPort,
                defaults.mihomoControlPort,
            ) ?: defaults.mihomoControlPort,
            mihomoControlSecret = mihomoControlSecret,
            mihomoControlPortFixed = preferences.getBoolean(KeyMihomoControlPortFixed, defaults.mihomoControlPortFixed),
            mihomoControlListenAllInterfaces = preferences.getBoolean(
                KeyMihomoControlListenAllInterfaces,
                defaults.mihomoControlListenAllInterfaces,
            ),
            mihomoControlCorsAllowOrigins = preferences.getStringList(
                KeyMihomoControlCorsAllowOrigins,
                defaults.mihomoControlCorsAllowOrigins,
            ),
            mihomoControlCorsAllowPrivateNetwork = preferences.getBoolean(
                KeyMihomoControlCorsAllowPrivateNetwork,
                defaults.mihomoControlCorsAllowPrivateNetwork,
            ),
            overrideMihomoExternalUi = preferences.getBoolean(KeyOverrideMihomoExternalUi, defaults.overrideMihomoExternalUi),
            mihomoExternalUi = preferences.getString(KeyMihomoExternalUi, defaults.mihomoExternalUi)
                ?: defaults.mihomoExternalUi,
            mihomoExternalUiUrl = preferences.getString(KeyMihomoExternalUiUrl, defaults.mihomoExternalUiUrl)
                ?: defaults.mihomoExternalUiUrl,
            mihomoExternalUiName = preferences.getString(KeyMihomoExternalUiName, defaults.mihomoExternalUiName)
                ?: defaults.mihomoExternalUiName,
            enableLocalDns = preferences.getBoolean(KeyEnableLocalDns, defaults.enableLocalDns),
            localProxyPort = preferences.getString(KeyLocalProxyPort, defaults.localProxyPort) ?: defaults.localProxyPort,
            enableDynamicLocalProxyPort = preferences.getBoolean(
                KeyEnableDynamicLocalProxyPort,
                defaults.enableDynamicLocalProxyPort,
            ),
            localProxyListenAllInterfaces = preferences.getBoolean(
                KeyLocalProxyListenAllInterfaces,
                defaults.localProxyListenAllInterfaces,
            ),
            localProxyUsername = preferences.getString(
                KeyLocalProxyUsername,
                defaults.localProxyUsername,
            ) ?: defaults.localProxyUsername,
            localProxyPassword = preferences.getString(
                KeyLocalProxyPassword,
                defaults.localProxyPassword,
            ) ?: defaults.localProxyPassword,
            enableVpnPrivateAddressBypass = preferences.getBoolean(
                KeyEnableVpnPrivateAddressBypass,
                defaults.enableVpnPrivateAddressBypass,
            ),
            enableVpnAppBypass = preferences.getBoolean(
                KeyEnableVpnAppBypass,
                defaults.enableVpnAppBypass,
            ),
            enableVpnAppendHttpProxy = preferences.getBoolean(
                KeyEnableVpnAppendHttpProxy,
                defaults.enableVpnAppendHttpProxy,
            ),
            enableVpnHevTun = preferences.getBoolean(
                KeyEnableVpnHevTun,
                defaults.enableVpnHevTun,
            ),
            enableAutoConnect = preferences.getBoolean(
                KeyEnableAutoConnect,
                defaults.enableAutoConnect,
            ),
            tunMtu = preferences.getString(KeyTunMtu, defaults.tunMtu) ?: defaults.tunMtu,
            tunVpnDns = preferences.getString(KeyTunVpnDns, defaults.tunVpnDns) ?: defaults.tunVpnDns,
            tunIpv4Cidr = preferences.getString(KeyTunIpv4Cidr, defaults.tunIpv4Cidr) ?: defaults.tunIpv4Cidr,
            tunIpv6Cidr = preferences.getString(KeyTunIpv6Cidr, defaults.tunIpv6Cidr) ?: defaults.tunIpv6Cidr,
            connectionTestUrl = preferences.getString(KeyConnectionTestUrl, defaults.connectionTestUrl) ?: defaults.connectionTestUrl,
            connectionTestConcurrent = preferences.getInt(KeyConnectionTestConcurrent, defaults.connectionTestConcurrent),
            connectionTestTimeoutMillis = preferences.getInt(KeyConnectionTestTimeoutMillis, defaults.connectionTestTimeoutMillis),
            overrideUnifiedDelay = preferences.getBoolean(KeyOverrideUnifiedDelay, defaults.overrideUnifiedDelay),
            coreLogLevel = preferences.getInt(KeyCoreLogLevel, defaults.coreLogLevel),
            enableGeodataMode = preferences.getBoolean(KeyEnableGeodataMode, defaults.enableGeodataMode),
            enableTrafficStatsNotification = preferences.getBoolean(
                KeyEnableTrafficStatsNotification,
                defaults.enableTrafficStatsNotification,
            ),
            enableBroadcastControl = preferences.getBoolean(
                KeyEnableBroadcastControl,
                defaults.enableBroadcastControl,
            ),
            mihomoGeodataLoader = normalizeMihomoGeodataLoader(
                preferences.getInt(KeyMihomoGeodataLoader, defaults.mihomoGeodataLoader),
            ),
            mihomoFindProcessMode = preferences.getInt(KeyMihomoFindProcessMode, defaults.mihomoFindProcessMode),
            enableResourceAutoUpdate = preferences.getBoolean(KeyEnableResourceAutoUpdate, defaults.enableResourceAutoUpdate),
            resourceAutoUpdateInterval = preferences.getString(KeyResourceAutoUpdateInterval, defaults.resourceAutoUpdateInterval)
                ?: defaults.resourceAutoUpdateInterval,
            resourceFileSource = preferences.getInt(KeyResourceFileSource, defaults.resourceFileSource),
            customResourceFileGeoIpUrl = preferences.getString(
                KeyCustomResourceFileGeoIpUrl,
                defaults.customResourceFileGeoIpUrl,
            ) ?: defaults.customResourceFileGeoIpUrl,
            customResourceFileGeoSiteUrl = preferences.getString(
                KeyCustomResourceFileGeoSiteUrl,
                defaults.customResourceFileGeoSiteUrl,
            ) ?: defaults.customResourceFileGeoSiteUrl,
            customResourceFileMmdbUrl = preferences.getString(
                KeyCustomResourceFileMmdbUrl,
                defaults.customResourceFileMmdbUrl,
            ) ?: defaults.customResourceFileMmdbUrl,
            customResourceFileCountryMmdbUrl = preferences.getString(
                KeyCustomResourceFileCountryMmdbUrl,
                defaults.customResourceFileCountryMmdbUrl,
            ) ?: defaults.customResourceFileCountryMmdbUrl,
            customResourceFileAsnUrl = preferences.getString(
                KeyCustomResourceFileAsnUrl,
                defaults.customResourceFileAsnUrl,
            ) ?: defaults.customResourceFileAsnUrl,
            customResourceFileDirectCidrIpv4Url = preferences.getString(
                KeyCustomResourceFileDirectCidrIpv4Url,
                defaults.customResourceFileDirectCidrIpv4Url,
            ) ?: defaults.customResourceFileDirectCidrIpv4Url,
            customResourceFileDirectCidrIpv6Url = preferences.getString(
                KeyCustomResourceFileDirectCidrIpv6Url,
                defaults.customResourceFileDirectCidrIpv6Url,
            ) ?: defaults.customResourceFileDirectCidrIpv6Url,
            overrideSniffer = preferences.getBoolean(KeyOverrideSniffer, defaults.overrideSniffer),
            enableSniffer = preferences.getBoolean(KeyEnableSniffer, defaults.enableSniffer),
            enableSnifferOverrideDestination = preferences.getBoolean(
                KeyEnableSnifferOverrideDestination,
                defaults.enableSnifferOverrideDestination,
            ),
            snifferForceDnsMapping = preferences.getBoolean(
                KeySnifferForceDnsMapping,
                defaults.snifferForceDnsMapping,
            ),
            snifferParsePureIp = preferences.getBoolean(
                KeySnifferParsePureIp,
                defaults.snifferParsePureIp,
            ),
            snifferHttpPorts = preferences.getStringList(KeySnifferHttpPorts, defaults.snifferHttpPorts),
            snifferTlsPorts = preferences.getStringList(KeySnifferTlsPorts, defaults.snifferTlsPorts),
            snifferQuicPorts = preferences.getStringList(KeySnifferQuicPorts, defaults.snifferQuicPorts),
            snifferHttpOverrideDestinationMode = preferences.getInt(
                KeySnifferHttpOverrideDestinationMode,
                defaults.snifferHttpOverrideDestinationMode,
            ),
            snifferTlsOverrideDestinationMode = preferences.getInt(
                KeySnifferTlsOverrideDestinationMode,
                defaults.snifferTlsOverrideDestinationMode,
            ),
            snifferQuicOverrideDestinationMode = preferences.getInt(
                KeySnifferQuicOverrideDestinationMode,
                defaults.snifferQuicOverrideDestinationMode,
            ),
            snifferForceDomain = preferences.getStringList(KeySnifferForceDomain, defaults.snifferForceDomain),
            snifferSkipDomain = preferences.getStringList(KeySnifferSkipDomain, defaults.snifferSkipDomain),
            snifferSkipSrcAddress = preferences.getStringList(
                KeySnifferSkipSrcAddress,
                defaults.snifferSkipSrcAddress,
            ),
            snifferSkipDstAddress = preferences.getStringList(
                KeySnifferSkipDstAddress,
                defaults.snifferSkipDstAddress,
            ),
            enableIpv6 = preferences.getBoolean(KeyEnableIpv6, defaults.enableIpv6),
            enableIpv6Prefer = preferences.getBoolean(KeyEnableIpv6Prefer, defaults.enableIpv6Prefer),
            overrideDns = preferences.getBoolean(KeyOverrideDns, defaults.overrideDns),
            dnsPreferH3 = preferences.getBoolean(KeyDnsPreferH3, defaults.dnsPreferH3),
            dnsUseHosts = preferences.getBoolean(KeyDnsUseHosts, defaults.dnsUseHosts),
            dnsUseSystemHosts = preferences.getBoolean(KeyDnsUseSystemHosts, defaults.dnsUseSystemHosts),
            dnsRespectRules = preferences.getBoolean(KeyDnsRespectRules, defaults.dnsRespectRules),
            dnsEnhancedMode = preferences.getInt(KeyDnsEnhancedMode, defaults.dnsEnhancedMode),
            dnsStoreFakeIp = preferences.getBoolean(KeyDnsStoreFakeIp, defaults.dnsStoreFakeIp),
            dnsFakeIpRange = preferences.getString(KeyDnsFakeIpRange, defaults.dnsFakeIpRange)
                ?: defaults.dnsFakeIpRange,
            dnsFakeIpFilter = preferences.getStringList(KeyDnsFakeIpFilter, defaults.dnsFakeIpFilter),
            dnsDefaultNameserver = preferences.getStringList(
                KeyDnsDefaultNameserver,
                defaults.dnsDefaultNameserver,
            ),
            dnsNameserver = preferences.getStringList(KeyDnsNameserver, defaults.dnsNameserver),
            dnsNameserverPolicy = preferences.getStringList(KeyDnsNameserverPolicy, defaults.dnsNameserverPolicy),
            dnsProxyServerNameserver = preferences.getStringList(
                KeyDnsProxyServerNameserver,
                defaults.dnsProxyServerNameserver,
            ),
            dnsFallback = preferences.getStringList(KeyDnsFallback, defaults.dnsFallback),
            dnsFallbackFilterGeoip = preferences.getBoolean(
                KeyDnsFallbackFilterGeoip,
                defaults.dnsFallbackFilterGeoip,
            ),
            dnsFallbackFilterGeoipCode = preferences.getString(
                KeyDnsFallbackFilterGeoipCode,
                defaults.dnsFallbackFilterGeoipCode,
            ) ?: defaults.dnsFallbackFilterGeoipCode,
            dnsFallbackFilterGeosite = preferences.getStringList(
                KeyDnsFallbackFilterGeosite,
                defaults.dnsFallbackFilterGeosite,
            ),
            dnsFallbackFilterIpcidr = preferences.getStringList(
                KeyDnsFallbackFilterIpcidr,
                defaults.dnsFallbackFilterIpcidr,
            ),
            dnsFallbackFilterDomain = preferences.getStringList(
                KeyDnsFallbackFilterDomain,
                defaults.dnsFallbackFilterDomain,
            ),
            dnsHosts = preferences.getStringList(KeyDnsHosts, defaults.dnsHosts),
            transparentProxyPort = preferences.getString(
                KeyTransparentProxyPort,
                defaults.transparentProxyPort,
            ) ?: defaults.transparentProxyPort,
            enableAppListEnhancement = preferences.getBoolean(KeyEnableAppListEnhancement, defaults.enableAppListEnhancement),
            enableRootBootScript = preferences.getBoolean(
                KeyEnableRootBootScript,
                defaults.enableRootBootScript,
            ),
            enableRootEbpfRules = preferences.getBoolean(
                KeyEnableRootEbpfRules,
                defaults.enableRootEbpfRules,
            ),
            enableRootEbpfDirectCidrBypass = preferences.getBoolean(
                KeyEnableRootEbpfDirectCidrBypass,
                defaults.enableRootEbpfDirectCidrBypass,
            ),
            enableRootSleepSupport = preferences.getBoolean(
                KeyEnableRootSleepSupport,
                defaults.enableRootSleepSupport,
            ),
            enableRootFakeIcmp = preferences.getBoolean(
                KeyEnableRootFakeIcmp,
                defaults.enableRootFakeIcmp,
            ),
            enableRootIpv6Disabler = preferences.getBoolean(
                KeyEnableRootIpv6Disabler,
                defaults.enableRootIpv6Disabler,
            ),
            socks5ProxyPort = preferences.getString(
                KeySocks5ProxyPort,
                defaults.socks5ProxyPort,
            ) ?: defaults.socks5ProxyPort,
            bpf2SocksBridgePort = preferences.getString(
                KeyBpf2SocksBridgePort,
                defaults.bpf2SocksBridgePort,
            ) ?: defaults.bpf2SocksBridgePort,
            serviceControl = preferences.getServiceControl(defaults.serviceControl),
            tunSharedNetworkInterfaces = preferences.getStringList(KeyTunSharedNetworkInterfaces, defaults.tunSharedNetworkInterfaces),
            tunBypassRuleSetTags = preferences.getStringList(KeyTunBypassRuleSetTags, defaults.tunBypassRuleSetTags),
            externalInterfaces = preferences.getStringList(KeyExternalInterfaces, defaults.externalInterfaces),
            ignoredInterfaces = preferences.getStringList(KeyIgnoredInterfaces, defaults.ignoredInterfaces),
            privateAddressCidrs = preferences.getStringList(KeyPrivateAddressCidrs, defaults.privateAddressCidrs),
            proxyAppListMode = preferences.getInt(KeyProxyAppListMode, defaults.proxyAppListMode),
        ).withNormalizedConnectionTestSettings()
    }

    fun save(state: AppState) {
        preferences.edit { putAppState(state) }
    }

    private fun SharedPreferences.Editor.putAppState(state: AppState): SharedPreferences.Editor {
        return putInt(KeyConnectionTestDefaultsVersion, ConnectionTestDefaultsVersion)
            .putInt(KeyColorMode, state.colorMode)
            .putInt(KeyNetworkActivityStyle, state.networkActivityStyle)
            .putInt(KeyLanguageMode, state.languageMode)
            .putInt(KeySeedIndex, state.seedIndex)
            .putBoolean(KeyHideRecentTasks, state.hideRecentTasks)
            .putBoolean(KeyAllowScreenshots, state.allowScreenshots)
            .putBoolean(KeyHideLauncherIcon, state.hideLauncherIcon)
            .putBoolean(KeyAutoHideNavigationBar, state.autoHideNavigationBar)
            .putInt(KeyNavigationBarStyle, state.navigationBarStyle)
            .putInt(KeyMainSwitchLocation, state.mainSwitchLocation)
            .putInt(KeyQuickSettingsTileLongPress, state.quickSettingsTileLongPress)
            .putInt(KeyNextMihomoProfileId, state.nextMihomoProfileId)
            .putInt(KeyNextMihomoOverrideScriptId, state.nextMihomoOverrideScriptId)
            .putInt(KeySelectedMihomoProfileId, state.selectedMihomoProfileId)
            .putInt(KeyRunMode, state.runMode)
            .putInt(KeyMihomoMode, state.mihomoMode)
            .putBoolean(KeyMihomoProxyInterruptConnections, state.mihomoProxyInterruptConnections)
            .putBoolean(KeyMihomoProxyExcludeNotSelectable, state.mihomoProxyExcludeNotSelectable)
            .putInt(KeyMihomoProxyLayout, state.mihomoProxyLayout)
            .putInt(KeyMihomoProxyGroupLayout, state.mihomoProxyGroupLayout)
            .putInt(KeyMihomoProxySort, state.mihomoProxySort)
            .putBoolean(KeyEnableAppProxyGroupSelection, state.enableAppProxyGroupSelection)
            .putString(KeyAppProxyGroupBindings, AppProxyGroupBindingsJson.encode(state.appProxyGroupBindings))
            .putBoolean(KeyAutoSwitchEnabled, state.autoSwitch.enabled)
            .putBoolean(KeyAutoSwitchRestore, state.autoSwitch.restore)
            .putInt(KeyAutoSwitchProfileId, state.autoSwitch.profileId)
            .putStringList(KeyAutoSwitchGroups, state.autoSwitch.groups)
            .putStringList(KeyAutoSwitchRegions, state.autoSwitch.preferredRegions)
            .putStringList(KeyAutoSwitchKeywords, state.autoSwitch.preferredKeywords)
            .putInt(KeyAutoSwitchFailures, state.autoSwitch.failureThreshold)
            .putInt(KeyAutoSwitchInterval, state.autoSwitch.intervalSeconds)
            .putInt(KeyAutoSwitchExpectedDelay, state.autoSwitch.expectedDelayMillis)
            .putInt(KeyMihomoTunStack, state.mihomoTunStack)
            .putString(KeyMihomoTunCongestionController, state.mihomoTunCongestionController)
            .putString(KeyMihomoControlPort, state.mihomoControlPort)
            .putString(KeyMihomoControlSecret, state.mihomoControlSecret)
            .putBoolean(KeyMihomoControlPortFixed, state.mihomoControlPortFixed)
            .putBoolean(KeyMihomoControlListenAllInterfaces, state.mihomoControlListenAllInterfaces)
            .putStringList(KeyMihomoControlCorsAllowOrigins, state.mihomoControlCorsAllowOrigins)
            .putBoolean(KeyMihomoControlCorsAllowPrivateNetwork, state.mihomoControlCorsAllowPrivateNetwork)
            .putBoolean(KeyOverrideMihomoExternalUi, state.overrideMihomoExternalUi)
            .putString(KeyMihomoExternalUi, state.mihomoExternalUi)
            .putString(KeyMihomoExternalUiUrl, state.mihomoExternalUiUrl)
            .putString(KeyMihomoExternalUiName, state.mihomoExternalUiName)
            .putBoolean(KeyEnableLocalDns, state.enableLocalDns)
            .putString(KeyLocalProxyPort, state.localProxyPort)
            .putBoolean(KeyEnableDynamicLocalProxyPort, state.enableDynamicLocalProxyPort)
            .putBoolean(KeyLocalProxyListenAllInterfaces, state.localProxyListenAllInterfaces)
            .putString(KeyLocalProxyUsername, state.localProxyUsername)
            .putString(KeyLocalProxyPassword, state.localProxyPassword)
            .putBoolean(KeyEnableVpnPrivateAddressBypass, state.enableVpnPrivateAddressBypass)
            .putBoolean(KeyEnableVpnAppBypass, state.enableVpnAppBypass)
            .putBoolean(KeyEnableVpnAppendHttpProxy, state.enableVpnAppendHttpProxy)
            .putBoolean(KeyEnableVpnHevTun, state.enableVpnHevTun)
            .putBoolean(KeyEnableAutoConnect, state.enableAutoConnect)
            .putString(KeyTunMtu, state.tunMtu)
            .putString(KeyTunVpnDns, state.tunVpnDns)
            .putString(KeyTunIpv4Cidr, state.tunIpv4Cidr)
            .putString(KeyTunIpv6Cidr, state.tunIpv6Cidr)
            .putString(KeyConnectionTestUrl, state.connectionTestUrl)
            .putInt(KeyConnectionTestConcurrent, state.connectionTestConcurrent)
            .putInt(KeyConnectionTestTimeoutMillis, state.connectionTestTimeoutMillis)
            .putBoolean(KeyOverrideUnifiedDelay, state.overrideUnifiedDelay)
            .putInt(KeyCoreLogLevel, state.coreLogLevel)
            .putBoolean(KeyEnableGeodataMode, state.enableGeodataMode)
            .putBoolean(KeyEnableTrafficStatsNotification, state.enableTrafficStatsNotification)
            .putBoolean(KeyEnableBroadcastControl, state.enableBroadcastControl)
            .putInt(KeyMihomoGeodataLoader, state.mihomoGeodataLoader)
            .putInt(KeyMihomoFindProcessMode, state.mihomoFindProcessMode)
            .putBoolean(KeyEnableResourceAutoUpdate, state.enableResourceAutoUpdate)
            .putString(KeyResourceAutoUpdateInterval, state.resourceAutoUpdateInterval)
            .putInt(KeyResourceFileSource, state.resourceFileSource)
            .putString(KeyCustomResourceFileGeoIpUrl, state.customResourceFileGeoIpUrl)
            .putString(KeyCustomResourceFileGeoSiteUrl, state.customResourceFileGeoSiteUrl)
            .putString(KeyCustomResourceFileMmdbUrl, state.customResourceFileMmdbUrl)
            .putString(KeyCustomResourceFileCountryMmdbUrl, state.customResourceFileCountryMmdbUrl)
            .putString(KeyCustomResourceFileAsnUrl, state.customResourceFileAsnUrl)
            .putString(KeyCustomResourceFileDirectCidrIpv4Url, state.customResourceFileDirectCidrIpv4Url)
            .putString(KeyCustomResourceFileDirectCidrIpv6Url, state.customResourceFileDirectCidrIpv6Url)
            .putBoolean(KeyOverrideSniffer, state.overrideSniffer)
            .putBoolean(KeyEnableSniffer, state.enableSniffer)
            .putBoolean(KeyEnableSnifferOverrideDestination, state.enableSnifferOverrideDestination)
            .putBoolean(KeySnifferForceDnsMapping, state.snifferForceDnsMapping)
            .putBoolean(KeySnifferParsePureIp, state.snifferParsePureIp)
            .putStringList(KeySnifferHttpPorts, state.snifferHttpPorts)
            .putStringList(KeySnifferTlsPorts, state.snifferTlsPorts)
            .putStringList(KeySnifferQuicPorts, state.snifferQuicPorts)
            .putInt(KeySnifferHttpOverrideDestinationMode, state.snifferHttpOverrideDestinationMode)
            .putInt(KeySnifferTlsOverrideDestinationMode, state.snifferTlsOverrideDestinationMode)
            .putInt(KeySnifferQuicOverrideDestinationMode, state.snifferQuicOverrideDestinationMode)
            .putStringList(KeySnifferForceDomain, state.snifferForceDomain)
            .putStringList(KeySnifferSkipDomain, state.snifferSkipDomain)
            .putStringList(KeySnifferSkipSrcAddress, state.snifferSkipSrcAddress)
            .putStringList(KeySnifferSkipDstAddress, state.snifferSkipDstAddress)
            .putBoolean(KeyEnableIpv6, state.enableIpv6)
            .putBoolean(KeyEnableIpv6Prefer, state.enableIpv6Prefer)
            .putBoolean(KeyOverrideDns, state.overrideDns)
            .putBoolean(KeyDnsPreferH3, state.dnsPreferH3)
            .putBoolean(KeyDnsUseHosts, state.dnsUseHosts)
            .putBoolean(KeyDnsUseSystemHosts, state.dnsUseSystemHosts)
            .putBoolean(KeyDnsRespectRules, state.dnsRespectRules)
            .putInt(KeyDnsEnhancedMode, state.dnsEnhancedMode)
            .putBoolean(KeyDnsStoreFakeIp, state.dnsStoreFakeIp)
            .putString(KeyDnsFakeIpRange, state.dnsFakeIpRange)
            .putStringList(KeyDnsFakeIpFilter, state.dnsFakeIpFilter)
            .putStringList(KeyDnsDefaultNameserver, state.dnsDefaultNameserver)
            .putStringList(KeyDnsNameserver, state.dnsNameserver)
            .putStringList(KeyDnsNameserverPolicy, state.dnsNameserverPolicy)
            .putStringList(KeyDnsProxyServerNameserver, state.dnsProxyServerNameserver)
            .putStringList(KeyDnsFallback, state.dnsFallback)
            .putBoolean(KeyDnsFallbackFilterGeoip, state.dnsFallbackFilterGeoip)
            .putString(KeyDnsFallbackFilterGeoipCode, state.dnsFallbackFilterGeoipCode)
            .putStringList(KeyDnsFallbackFilterGeosite, state.dnsFallbackFilterGeosite)
            .putStringList(KeyDnsFallbackFilterIpcidr, state.dnsFallbackFilterIpcidr)
            .putStringList(KeyDnsFallbackFilterDomain, state.dnsFallbackFilterDomain)
            .putStringList(KeyDnsHosts, state.dnsHosts)
            .putString(KeyTransparentProxyPort, state.transparentProxyPort)
            .putBoolean(KeyEnableRootBootScript, state.enableRootBootScript)
            .putBoolean(KeyEnableAppListEnhancement, state.enableAppListEnhancement)
            .putBoolean(KeyEnableRootEbpfRules, state.enableRootEbpfRules)
            .putBoolean(KeyEnableRootEbpfDirectCidrBypass, state.enableRootEbpfDirectCidrBypass)
            .putBoolean(KeyEnableRootSleepSupport, state.enableRootSleepSupport)
            .putBoolean(KeyEnableRootFakeIcmp, state.enableRootFakeIcmp)
            .putBoolean(KeyEnableRootIpv6Disabler, state.enableRootIpv6Disabler)
            .putString(KeySocks5ProxyPort, state.socks5ProxyPort)
            .putString(KeyBpf2SocksBridgePort, state.bpf2SocksBridgePort)
            .putServiceControl(state.serviceControl)
            .putStringList(KeyTunSharedNetworkInterfaces, state.tunSharedNetworkInterfaces)
            .putStringList(KeyTunBypassRuleSetTags, state.tunBypassRuleSetTags)
            .putStringList(KeyExternalInterfaces, state.externalInterfaces)
            .putStringList(KeyIgnoredInterfaces, state.ignoredInterfaces)
            .putStringList(KeyPrivateAddressCidrs, state.privateAddressCidrs)
            .putInt(KeyProxyAppListMode, state.proxyAppListMode)
    }

    private fun SharedPreferences.getServiceControl(
        defaults: ServiceControlSettings,
    ): ServiceControlSettings = normalizeServiceControlSettings(
        ServiceControlSettings(
            enabled = getBoolean(KeyServiceControlEnabled, defaults.enabled),
            keyguard = ServiceControlKeyguard(
                enabled = getBoolean(KeyServiceControlKeyguardEnabled, defaults.keyguard.enabled),
                lockStart = getBoolean(KeyServiceControlKeyguardLockStart, defaults.keyguard.lockStart),
                lockStop = getBoolean(KeyServiceControlKeyguardLockStop, defaults.keyguard.lockStop),
                unlockStart = getBoolean(KeyServiceControlKeyguardUnlockStart, defaults.keyguard.unlockStart),
                unlockStop = getBoolean(KeyServiceControlKeyguardUnlockStop, defaults.keyguard.unlockStop),
            ),
            schedule = ServiceControlSchedule(
                enabled = getBoolean(KeyServiceControlScheduleEnabled, defaults.schedule.enabled),
                startCron = getString(KeyServiceControlScheduleStartCron, defaults.schedule.startCron)
                    ?: defaults.schedule.startCron,
                stopCron = getString(KeyServiceControlScheduleStopCron, defaults.schedule.stopCron)
                    ?: defaults.schedule.stopCron,
            ),
            wifi = ServiceControlWifi(
                enabled = getBoolean(KeyServiceControlWifiEnabled, defaults.wifi.enabled),
                connectStart = getServiceControlWifiRule(
                    defaults.wifi.connectStart,
                    KeyServiceControlWifiConnectStartEnabled,
                    KeyServiceControlWifiConnectStartSsids,
                    KeyServiceControlWifiConnectStartBssids,
                ),
                connectStop = getServiceControlWifiRule(
                    defaults.wifi.connectStop,
                    KeyServiceControlWifiConnectStopEnabled,
                    KeyServiceControlWifiConnectStopSsids,
                    KeyServiceControlWifiConnectStopBssids,
                ),
                disconnectStart = getServiceControlWifiRule(
                    defaults.wifi.disconnectStart,
                    KeyServiceControlWifiDisconnectStartEnabled,
                    KeyServiceControlWifiDisconnectStartSsids,
                    KeyServiceControlWifiDisconnectStartBssids,
                ),
                disconnectStop = getServiceControlWifiRule(
                    defaults.wifi.disconnectStop,
                    KeyServiceControlWifiDisconnectStopEnabled,
                    KeyServiceControlWifiDisconnectStopSsids,
                    KeyServiceControlWifiDisconnectStopBssids,
                ),
            ),
        ),
    )

    private fun SharedPreferences.getServiceControlWifiRule(
        defaults: ServiceControlWifiRule,
        enabledKey: String,
        ssidsKey: String,
        bssidsKey: String,
    ): ServiceControlWifiRule = ServiceControlWifiRule(
        enabled = getBoolean(enabledKey, defaults.enabled),
        ssids = getStringList(ssidsKey, defaults.ssids),
        bssids = getStringList(bssidsKey, defaults.bssids),
    )

    private fun SharedPreferences.Editor.putServiceControl(
        value: ServiceControlSettings,
    ): SharedPreferences.Editor =
        putBoolean(KeyServiceControlEnabled, value.enabled)
            .putBoolean(KeyServiceControlKeyguardEnabled, value.keyguard.enabled)
            .putBoolean(KeyServiceControlKeyguardLockStart, value.keyguard.lockStart)
            .putBoolean(KeyServiceControlKeyguardLockStop, value.keyguard.lockStop)
            .putBoolean(KeyServiceControlKeyguardUnlockStart, value.keyguard.unlockStart)
            .putBoolean(KeyServiceControlKeyguardUnlockStop, value.keyguard.unlockStop)
            .putBoolean(KeyServiceControlScheduleEnabled, value.schedule.enabled)
            .putString(KeyServiceControlScheduleStartCron, value.schedule.startCron)
            .putString(KeyServiceControlScheduleStopCron, value.schedule.stopCron)
            .putBoolean(KeyServiceControlWifiEnabled, value.wifi.enabled)
            .putServiceControlWifiRule(
                value.wifi.connectStart,
                KeyServiceControlWifiConnectStartEnabled,
                KeyServiceControlWifiConnectStartSsids,
                KeyServiceControlWifiConnectStartBssids,
            )
            .putServiceControlWifiRule(
                value.wifi.connectStop,
                KeyServiceControlWifiConnectStopEnabled,
                KeyServiceControlWifiConnectStopSsids,
                KeyServiceControlWifiConnectStopBssids,
            )
            .putServiceControlWifiRule(
                value.wifi.disconnectStart,
                KeyServiceControlWifiDisconnectStartEnabled,
                KeyServiceControlWifiDisconnectStartSsids,
                KeyServiceControlWifiDisconnectStartBssids,
            )
            .putServiceControlWifiRule(
                value.wifi.disconnectStop,
                KeyServiceControlWifiDisconnectStopEnabled,
                KeyServiceControlWifiDisconnectStopSsids,
                KeyServiceControlWifiDisconnectStopBssids,
            )

    private fun SharedPreferences.Editor.putServiceControlWifiRule(
        value: ServiceControlWifiRule,
        enabledKey: String,
        ssidsKey: String,
        bssidsKey: String,
    ): SharedPreferences.Editor =
        putBoolean(enabledKey, value.enabled)
            .putStringList(ssidsKey, value.ssids)
            .putStringList(bssidsKey, value.bssids)

    private fun SharedPreferences.getStringList(key: String, defaultValue: List<String>): List<String> {
        return getString(key, null)?.let(StringListJson::decode) ?: defaultValue
    }

    private fun SharedPreferences.Editor.putStringList(
        key: String,
        values: List<String>,
    ): SharedPreferences.Editor {
        return putString(key, StringListJson.encode(values))
    }

}

private const val PreferencesName = "asteriskmeta_settings"
private const val KeyColorMode = "color_mode"
private const val KeyNetworkActivityStyle = "network_activity_style"
private const val KeyLanguageMode = "language_mode"
private const val KeySeedIndex = "seed_index"
private const val KeyHideRecentTasks = "hide_recent_tasks"
private const val KeyAllowScreenshots = "allow_screenshots"
private const val KeyHideLauncherIcon = "hide_launcher_icon"
private const val KeyAutoHideNavigationBar = "auto_hide_navigation_bar"
private const val KeyNavigationBarStyle = "navigation_bar_style"
private const val KeyMainSwitchLocation = "main_switch_location"
private const val KeyQuickSettingsTileLongPress = "quick_settings_tile_long_press"
private const val KeyNextMihomoProfileId = "next_mihomo_profile_id"
private const val KeyNextMihomoOverrideScriptId = "next_mihomo_override_script_id"
private const val KeySelectedMihomoProfileId = "selected_mihomo_profile_id"
private const val KeyRunMode = "run_mode"
private const val KeyMihomoMode = "mihomo_mode"
private const val KeyMihomoProxyInterruptConnections = "mihomo_proxy_interrupt_connections"
private const val KeyMihomoProxyExcludeNotSelectable = "mihomo_proxy_exclude_not_selectable"
private const val KeyMihomoProxyLayout = "mihomo_proxy_layout"
private const val KeyMihomoProxyGroupLayout = "mihomo_proxy_group_layout"
private const val KeyMihomoProxySort = "mihomo_proxy_sort"
private const val KeyEnableAppProxyGroupSelection = "enable_app_proxy_group_selection"
private const val KeyAppProxyGroupBindings = "app_proxy_group_bindings"
private const val KeyAutoSwitchEnabled = "auto_switch_enabled"
private const val KeyAutoSwitchRestore = "auto_switch_restore"
private const val KeyAutoSwitchProfileId = "auto_switch_profile_id"
private const val KeyAutoSwitchGroups = "auto_switch_groups"
private const val KeyAutoSwitchRegions = "auto_switch_regions"
private const val KeyAutoSwitchKeywords = "auto_switch_keywords"
private const val KeyAutoSwitchFailures = "auto_switch_failures"
private const val KeyAutoSwitchInterval = "auto_switch_interval"
private const val KeyAutoSwitchExpectedDelay = "auto_switch_expected_delay"
private const val KeyMihomoTunStack = "mihomo_tun_stack"
private const val KeyMihomoTunCongestionController = "mihomo_tun_congestion_controller"
private const val KeyMihomoControlPort = "mihomo_control_port"
private const val KeyMihomoControlSecret = "mihomo_control_secret"
private const val KeyMihomoControlPortFixed = "mihomo_control_port_fixed"
private const val KeyMihomoControlListenAllInterfaces = "mihomo_control_listen_all_interfaces"
private const val KeyMihomoControlCorsAllowOrigins = "mihomo_control_cors_allow_origins"
private const val KeyMihomoControlCorsAllowPrivateNetwork = "mihomo_control_cors_allow_private_network"
private const val KeyOverrideMihomoExternalUi = "override_mihomo_external_ui"
private const val KeyMihomoExternalUi = "mihomo_external_ui"
private const val KeyMihomoExternalUiUrl = "mihomo_external_ui_url"
private const val KeyMihomoExternalUiName = "mihomo_external_ui_name"
private const val KeyEnableLocalDns = "enable_local_dns"
private const val KeyLocalProxyPort = "local_proxy_port"
private const val KeyEnableDynamicLocalProxyPort = "enable_dynamic_local_proxy_port"
private const val KeyLocalProxyListenAllInterfaces = "local_proxy_listen_all_interfaces"
private const val KeyLocalProxyUsername = "local_proxy_username"
private const val KeyLocalProxyPassword = "local_proxy_password"
private const val KeyEnableVpnPrivateAddressBypass = "enable_vpn_private_address_bypass"
private const val KeyEnableVpnAppBypass = "enable_vpn_app_bypass"
private const val KeyEnableVpnAppendHttpProxy = "enable_vpn_append_http_proxy"
private const val KeyEnableVpnHevTun = "enable_vpn_hev_tun"
private const val KeyEnableAutoConnect = "enable_auto_connect"
private const val KeyTunMtu = "tun_mtu"
private const val KeyTunVpnDns = "tun_vpn_dns"
private const val KeyTunIpv4Cidr = "tun_ipv4_cidr"
private const val KeyTunIpv6Cidr = "tun_ipv6_cidr"
private const val KeyCoreLogLevel = "core_log_level"
private const val KeyEnableGeodataMode = "enable_geodata_mode"
private const val KeyEnableTrafficStatsNotification = "enable_traffic_stats_notification"
private const val KeyEnableBroadcastControl = "enable_broadcast_control"
private const val KeyMihomoGeodataLoader = "mihomo_geodata_loader"
private const val KeyMihomoFindProcessMode = "mihomo_find_process_mode"
private const val KeyEnableResourceAutoUpdate = "enable_resource_auto_update"
private const val KeyResourceAutoUpdateInterval = "resource_auto_update_interval"
private const val KeyResourceFileSource = "resource_file_source"
private const val KeyCustomResourceFileGeoIpUrl = "custom_resource_file_geoip_url"
private const val KeyCustomResourceFileGeoSiteUrl = "custom_resource_file_geosite_url"
private const val KeyCustomResourceFileMmdbUrl = "custom_resource_file_mmdb_url"
private const val KeyCustomResourceFileCountryMmdbUrl = "custom_resource_file_country_mmdb_url"
private const val KeyCustomResourceFileAsnUrl = "custom_resource_file_asn_url"
private const val KeyCustomResourceFileDirectCidrIpv4Url = "custom_resource_file_direct_cidr_ipv4_url"
private const val KeyCustomResourceFileDirectCidrIpv6Url = "custom_resource_file_direct_cidr_ipv6_url"
private const val KeyOverrideSniffer = "override_sniffer"
private const val KeyEnableSniffer = "enable_sniffer"
private const val KeyEnableSnifferOverrideDestination = "enable_sniffer_override_destination"
private const val KeySnifferForceDnsMapping = "sniffer_force_dns_mapping"
private const val KeySnifferParsePureIp = "sniffer_parse_pure_ip"
private const val KeySnifferHttpPorts = "sniffer_http_ports"
private const val KeySnifferTlsPorts = "sniffer_tls_ports"
private const val KeySnifferQuicPorts = "sniffer_quic_ports"
private const val KeySnifferHttpOverrideDestinationMode = "sniffer_http_override_destination_mode"
private const val KeySnifferTlsOverrideDestinationMode = "sniffer_tls_override_destination_mode"
private const val KeySnifferQuicOverrideDestinationMode = "sniffer_quic_override_destination_mode"
private const val KeySnifferForceDomain = "sniffer_force_domain"
private const val KeySnifferSkipDomain = "sniffer_skip_domain"
private const val KeySnifferSkipSrcAddress = "sniffer_skip_src_address"
private const val KeySnifferSkipDstAddress = "sniffer_skip_dst_address"
private const val KeyEnableIpv6 = "enable_ipv6"
private const val KeyEnableIpv6Prefer = "enable_ipv6_prefer"
private const val KeyOverrideDns = "override_dns"
private const val KeyDnsPreferH3 = "dns_prefer_h3"
private const val KeyDnsUseHosts = "dns_use_hosts"
private const val KeyDnsUseSystemHosts = "dns_use_system_hosts"
private const val KeyDnsRespectRules = "dns_respect_rules"
private const val KeyDnsEnhancedMode = "dns_enhanced_mode"
private const val KeyDnsStoreFakeIp = "dns_store_fake_ip"
private const val KeyDnsFakeIpRange = "dns_fake_ip_range"
private const val KeyDnsFakeIpFilter = "dns_fake_ip_filter"
private const val KeyDnsDefaultNameserver = "dns_default_nameserver"
private const val KeyDnsNameserver = "dns_nameserver"
private const val KeyDnsNameserverPolicy = "dns_nameserver_policy"
private const val KeyDnsProxyServerNameserver = "dns_proxy_server_nameserver"
private const val KeyDnsFallback = "dns_fallback"
private const val KeyDnsFallbackFilterGeoip = "dns_fallback_filter_geoip"
private const val KeyDnsFallbackFilterGeoipCode = "dns_fallback_filter_geoip_code"
private const val KeyDnsFallbackFilterGeosite = "dns_fallback_filter_geosite"
private const val KeyDnsFallbackFilterIpcidr = "dns_fallback_filter_ipcidr"
private const val KeyDnsFallbackFilterDomain = "dns_fallback_filter_domain"
private const val KeyDnsHosts = "dns_hosts"
private const val KeyTransparentProxyPort = "transparent_proxy_port"
private const val KeyEnableRootBootScript = "enable_root_boot_script"
private const val KeyEnableAppListEnhancement = "enable_app_list_enhancement"
private const val KeyEnableRootEbpfRules = "enable_root_ebpf_rules"
private const val KeyEnableRootEbpfDirectCidrBypass = "enable_root_ebpf_direct_cidr_bypass"
private const val KeyEnableRootSleepSupport = "enable_root_sleep_support"
private const val KeyEnableRootFakeIcmp = "enable_root_fake_icmp"
private const val KeyEnableRootIpv6Disabler = "enable_root_ipv6_disabler"
private const val KeySocks5ProxyPort = "socks5_proxy_port"
private const val KeyBpf2SocksBridgePort = "bpf2socks_bridge_port"
private const val KeyServiceControlEnabled = "service_control_enabled"
private const val KeyServiceControlScheduleEnabled = "service_control_schedule_enabled"
private const val KeyServiceControlScheduleStartCron = "service_control_schedule_start_cron"
private const val KeyServiceControlScheduleStopCron = "service_control_schedule_stop_cron"
private const val KeyServiceControlWifiEnabled = "service_control_wifi_enabled"
private const val KeyServiceControlWifiConnectStartEnabled = "service_control_wifi_connect_start_enabled"
private const val KeyServiceControlWifiConnectStartSsids = "service_control_wifi_connect_start_ssids"
private const val KeyServiceControlWifiConnectStartBssids = "service_control_wifi_connect_start_bssids"
private const val KeyServiceControlWifiConnectStopEnabled = "service_control_wifi_connect_stop_enabled"
private const val KeyServiceControlWifiConnectStopSsids = "service_control_wifi_connect_stop_ssids"
private const val KeyServiceControlWifiConnectStopBssids = "service_control_wifi_connect_stop_bssids"
private const val KeyServiceControlWifiDisconnectStartEnabled = "service_control_wifi_disconnect_start_enabled"
private const val KeyServiceControlWifiDisconnectStartSsids = "service_control_wifi_disconnect_start_ssids"
private const val KeyServiceControlWifiDisconnectStartBssids = "service_control_wifi_disconnect_start_bssids"
private const val KeyServiceControlWifiDisconnectStopEnabled = "service_control_wifi_disconnect_stop_enabled"
private const val KeyServiceControlWifiDisconnectStopSsids = "service_control_wifi_disconnect_stop_ssids"
private const val KeyServiceControlWifiDisconnectStopBssids = "service_control_wifi_disconnect_stop_bssids"
private const val KeyTunSharedNetworkInterfaces = "tun_shared_network_interfaces"
private const val KeyTunBypassRuleSetTags = "tun_bypass_rule_set_tags"
private const val KeyExternalInterfaces = "external_interfaces"
private const val KeyIgnoredInterfaces = "ignored_interfaces"
private const val KeyPrivateAddressCidrs = "private_address_cidrs"
private const val KeyProxyAppListMode = "proxy_app_list_mode"

internal const val KeyServiceControlKeyguardEnabled = "service_control_keyguard_enabled"

internal const val KeyServiceControlKeyguardLockStart = "service_control_keyguard_lock_start"

internal const val KeyServiceControlKeyguardLockStop = "service_control_keyguard_lock_stop"

internal const val KeyServiceControlKeyguardUnlockStart = "service_control_keyguard_unlock_start"

internal const val KeyServiceControlKeyguardUnlockStop = "service_control_keyguard_unlock_stop"

private const val KeySubscriptionHwid = "subscription_hwid"
private val SubscriptionHwidLock = Any()

private const val KeyConnectionTestDefaultsVersion = "connection_test_defaults_version"
private const val KeyConnectionTestUrl = "connection_test_url"
private const val KeyConnectionTestConcurrent = "connection_test_concurrent"
private const val KeyConnectionTestTimeoutMillis = "connection_test_timeout_millis"
private const val KeyOverrideUnifiedDelay = "connection_test_unified_delay"
