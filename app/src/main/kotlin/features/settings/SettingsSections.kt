// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings

import android.os.Build
import app.modes.RunModeBpf2Socks
import app.modes.RunModeTun
import app.modes.RunModeTun2Socks
import app.modes.RunModeVpnService
import features.enhancement.EnhancementModulePreference
import app.modes.supportsAppListEnhancement
import app.modes.isRootRunMode
import app.modes.supportsRootDeepSleep
import app.modes.supportsRootEbpfMatcher
import app.modes.usesRootSocksBridge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import ui.icons.AsteriskIcons as Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.R
import system.AndroidLauncherIcon
import ui.components.IconAccent
import ui.components.WarningConfirmDialog
import ui.theme.AsteriskMotion
import androidx.compose.ui.res.stringResource

@Composable
internal fun settingsTunStackOptions() = listOf(
    stringResource(R.string.settings_tun_stack_system),
    stringResource(R.string.settings_tun_stack_gvisor),
    stringResource(R.string.settings_tun_stack_mixed),
    stringResource(R.string.settings_tun_stack_mips),
)

@Composable
internal fun SettingsAppSection(
    languageOptions: List<String>,
    languageMode: Int,
    onLanguageModeChange: (Int) -> Unit,
    onOpenPersonalization: () -> Unit,
) {
    SettingsSectionTitle(text = stringResource(R.string.settings_app))
    SettingsSectionCard {
        SettingsDropdownRow(
            title = stringResource(R.string.settings_language),
            icon = Icons.Rounded.Language,
            items = languageOptions,
            selectedIndex = languageMode,
            onSelectedIndexChange = onLanguageModeChange,
            accent = IconAccent.MaskBlue,
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_personalization),
            summary = stringResource(R.string.settings_personalization_summary),
            icon = Icons.Rounded.Palette,
            onClick = onOpenPersonalization,
            accent = IconAccent.MaskPurple,
        )
    }
}

@Composable
internal fun SettingsPrivacySection(
    hideRecentTasks: Boolean,
    onHideRecentTasksChange: (Boolean) -> Unit,
    allowScreenshots: Boolean,
    onAllowScreenshotsChange: (Boolean) -> Unit,
    hideLauncherIcon: Boolean,
    onHideLauncherIconChange: (Boolean) -> Unit,
) {
    SettingsSectionTitle(text = stringResource(R.string.settings_privacy))
    SettingsSectionCard {
        SettingsSwitchRow(
            title = stringResource(R.string.settings_hide_recent_tasks),
            icon = Icons.Rounded.Apps,
            summary = stringResource(R.string.settings_hide_recent_tasks_summary),
            checked = hideRecentTasks,
            onCheckedChange = onHideRecentTasksChange,
            accent = IconAccent.MaskGrey,
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings_allow_screenshots),
            icon = Icons.Rounded.Lock,
            summary = stringResource(R.string.settings_allow_screenshots_summary),
            checked = allowScreenshots,
            onCheckedChange = onAllowScreenshotsChange,
            accent = IconAccent.MaskPurple,
        )
        if (AndroidLauncherIcon.isSupported) {
            HideLauncherIconPreference(
                hideLauncherIcon = hideLauncherIcon,
                onHideLauncherIconChange = onHideLauncherIconChange,
            )
        }
    }
}

@Composable
private fun HideLauncherIconPreference(
    hideLauncherIcon: Boolean,
    onHideLauncherIconChange: (Boolean) -> Unit,
) {
    var showConfirm by remember { mutableStateOf(false) }
    val dialCode = AndroidLauncherIcon.DIAL_CODE
    SettingsSwitchRow(
        title = stringResource(R.string.settings_hide_launcher_icon),
        icon = Icons.Rounded.Widgets,
        summary = stringResource(R.string.settings_hide_launcher_icon_summary, dialCode),
        checked = hideLauncherIcon,
        onCheckedChange = { hide ->
            if (hide) {
                showConfirm = true
            } else {
                onHideLauncherIconChange(false)
            }
        },
        accent = IconAccent.MaskPink,
    )
    WarningConfirmDialog(
        show = showConfirm,
        title = stringResource(R.string.settings_hide_launcher_icon),
        summary = stringResource(R.string.settings_hide_launcher_icon_confirm, dialCode),
        dismissText = stringResource(R.string.common_cancel),
        confirmText = stringResource(R.string.common_ok),
        onDismissRequest = { showConfirm = false },
        onConfirm = {
            showConfirm = false
            onHideLauncherIconChange(true)
        },
    )
}

@Composable
internal fun SettingsCoreSection(
    dnsSettingsSummary: String,
    snifferSettingsSummary: String,
    coreLogLevel: Int,
    enableLocalDns: Boolean,
    onOpenDnsSettings: () -> Unit,
    onOpenSnifferSettings: () -> Unit,
    onOpenConnectionTest: () -> Unit,
    onOpenAutoSwitch: (() -> Unit)?,
    onOpenApps: () -> Unit,
    onOpenResourceManagement: () -> Unit,
    onOpenOtherSettings: () -> Unit,
    onCoreLogLevelChange: (Int) -> Unit,
    onEnableLocalDnsChange: (Boolean) -> Unit,
) {
    val rawState = LocalRawConfigState.current
    val raw = rawState.snapshot
    val rawEnabled = rawState.showsReadOnlyYamlValues
    val notConfigured = stringResource(R.string.settings_value_not_configured)
    SettingsSectionTitle(text = stringResource(R.string.settings_core))
    SettingsSectionCard {
        SettingsActionRow(
            title = stringResource(R.string.settings_resource_management),
            accent = IconAccent.MaskOrange,
            icon = Icons.Rounded.Folder,
            summary = stringResource(R.string.settings_resource_management_summary),
            onClick = onOpenResourceManagement,
        )
        if (!rawEnabled) {
            SettingsActionRow(
                title = stringResource(R.string.settings_dns),
                accent = IconAccent.MaskBlueVariant,
                icon = Icons.Rounded.Dns,
                summary = dnsSettingsSummary,
                onClick = onOpenDnsSettings,
            )
            SettingsActionRow(
                title = stringResource(R.string.settings_sniffer),
                accent = IconAccent.MaskGreen,
                icon = Icons.Rounded.TravelExplore,
                summary = snifferSettingsSummary,
                onClick = onOpenSnifferSettings,
            )
        } else {
            SettingsSwitchRow(
                title = stringResource(R.string.settings_dns),
                accent = IconAccent.MaskBlueVariant,
                icon = Icons.Rounded.Dns,
                summary = raw?.let { "DNS hijack · ${it.dnsHijack.path}" }
                    ?: rawState.unavailableReason.orEmpty(),
                checked = enableLocalDns,
                onCheckedChange = onEnableLocalDnsChange,
            )
            SettingsReadOnlyRow(
                title = stringResource(R.string.settings_sniffer),
                accent = IconAccent.MaskGreen,
                value = raw?.snifferEnabled?.value?.toString() ?: notConfigured,
                summary = raw?.snifferEnabled?.path ?: rawState.unavailableReason.orEmpty(),
                icon = Icons.Rounded.TravelExplore,
            )
            SettingsReadOnlyRow(
                title = stringResource(R.string.settings_geodata_mode),
                accent = IconAccent.MaskBlue,
                value = raw?.geodataMode?.value?.toString() ?: notConfigured,
                summary = raw?.geodataMode?.path ?: rawState.unavailableReason.orEmpty(),
                icon = Icons.Rounded.Public,
            )
            SettingsReadOnlyRow(
                title = stringResource(R.string.settings_geodata_loader),
                accent = IconAccent.MaskGrey,
                value = raw?.geodataLoader?.value ?: notConfigured,
                summary = raw?.geodataLoader?.path ?: rawState.unavailableReason.orEmpty(),
                icon = Icons.Rounded.Storage,
            )
        }
        SettingsActionRow(
            title = stringResource(R.string.proxy_app_list_title),
            accent = IconAccent.MaskPurple,
            icon = Icons.Rounded.Apps,
            summary = stringResource(R.string.settings_app_management_summary),
            onClick = onOpenApps,
        )
        SettingsActionRow(
            title = stringResource(R.string.connection_test_settings_title),
            icon = Icons.Rounded.Speed,
            summary = stringResource(R.string.connection_test_settings_summary),
            onClick = onOpenConnectionTest,
            accent = IconAccent.MaskBlue,
        )
        if (onOpenAutoSwitch != null) {
            SettingsActionRow(
                title = stringResource(R.string.settings_auto_switch),
                summary = stringResource(R.string.settings_auto_switch_summary),
                icon = Icons.Rounded.Sync,
                accent = IconAccent.MaskGreen,
                onClick = onOpenAutoSwitch,
            )
        }
        if (!rawEnabled) {
            SettingsActionRow(
                title = stringResource(R.string.settings_other),
                accent = IconAccent.MaskGrey,
                icon = Icons.Rounded.Widgets,
                summary = stringResource(R.string.settings_other_summary),
                onClick = onOpenOtherSettings,
            )
            SettingsDropdownRow(
                title = stringResource(R.string.settings_log_level),
                accent = IconAccent.MaskRed,
                icon = Icons.Rounded.BugReport,
                items = SettingsLogLevelOptions,
                selectedIndex = coreLogLevel,
                onSelectedIndexChange = onCoreLogLevelChange,
            )
        } else {
            SettingsReadOnlyRow(
                title = stringResource(R.string.settings_log_level),
                accent = IconAccent.MaskRed,
                value = raw?.logLevel?.value ?: notConfigured,
                summary = raw?.logLevel?.path ?: rawState.unavailableReason.orEmpty(),
                icon = Icons.Rounded.BugReport,
            )
        }
    }
}

@Composable
internal fun SettingsAdvancedSection(
    enableBroadcastControl: Boolean,
    enableIpv6: Boolean,
    enableIpv6Prefer: Boolean,
    runModeOptions: List<String>,
    selectedRunModeIndex: Int,
    overrideScriptSummary: String,
    onOpenOverrideScripts: () -> Unit,
    onEnableBroadcastControlChange: (Boolean) -> Unit,
    onEnableIpv6Change: (Boolean) -> Unit,
    onEnableIpv6PreferChange: (Boolean) -> Unit,
    onRunModeChange: (Int) -> Unit,
) {
    val rawState = LocalRawConfigState.current
    val raw = rawState.snapshot
    SettingsSectionTitle(text = stringResource(R.string.settings_advanced))
    SettingsSectionCard {
        SettingsSwitchRow(
            title = stringResource(R.string.settings_broadcast_control),
            accent = IconAccent.MaskYellow,
            icon = Icons.Rounded.CellTower,
            summary = stringResource(R.string.settings_broadcast_control_summary),
            checked = enableBroadcastControl,
            onCheckedChange = onEnableBroadcastControlChange,
        )
        if (!rawState.showsReadOnlyYamlValues) {
            SettingsSwitchRow(
                title = "IPv6",
                accent = IconAccent.MaskBlue,
                icon = Icons.Rounded.Public,
                summary = stringResource(R.string.settings_ipv6_summary),
                checked = enableIpv6,
                onCheckedChange = onEnableIpv6Change,
            )
            AnimatedVisibility(
                visible = enableIpv6,
                enter = AsteriskMotion.contentEnter(),
                exit = AsteriskMotion.contentExit(),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_ipv6_prefer),
                    accent = IconAccent.MaskGreen,
                    icon = Icons.Rounded.Route,
                    summary = stringResource(R.string.settings_ipv6_prefer_summary),
                    checked = enableIpv6Prefer,
                    onCheckedChange = onEnableIpv6PreferChange,
                )
            }
            SettingsActionRow(
                title = stringResource(R.string.mihomo_profile_override_script),
                accent = IconAccent.MaskPurple,
                icon = Icons.Rounded.Code,
                summary = overrideScriptSummary,
                onClick = onOpenOverrideScripts,
            )
        } else {
            SettingsReadOnlyRow(
                title = "IPv6",
                accent = IconAccent.MaskBlue,
                value = raw?.ipv6?.value?.toString() ?: stringResource(R.string.settings_value_not_configured),
                summary = raw?.ipv6?.path ?: rawState.unavailableReason.orEmpty(),
                icon = Icons.Rounded.Public,
            )
            SettingsReadOnlyRow(
                title = stringResource(R.string.mihomo_profile_override_script),
                accent = IconAccent.MaskPurple,
                value = "",
                source = stringResource(R.string.mihomo_profile_raw_chip),
                icon = Icons.Rounded.Lock,
            )
        }
        SettingsDropdownRow(
            title = stringResource(R.string.settings_run_mode),
            accent = IconAccent.MaskPurple,
            icon = Icons.Rounded.SettingsEthernet,
            items = runModeOptions,
            selectedIndex = selectedRunModeIndex.coerceIn(runModeOptions.indices),
            onSelectedIndexChange = onRunModeChange,
        )
    }
}

@Composable
internal fun SettingsProxyModeSections(
    runMode: Int,
    localProxySettingsSummary: String,
    enableTrafficStatsNotification: Boolean,
    enableVpnPrivateAddressBypass: Boolean,
    enableVpnAppendHttpProxy: Boolean,
    enableVpnHevTun: Boolean,
    enableAutoConnect: Boolean,
    tunSettingsSummary: String,
    enableRootBootScript: Boolean,
    enableRootEbpfRules: Boolean,
    enableRootEbpfDirectCidrBypass: Boolean,
    enableIpv6: Boolean,
    enableRootDeepSleep: Boolean,
    enableRootFakeIcmp: Boolean,
    enableRootIpv6Disabler: Boolean,
    externalInterfacesSummary: String,
    ignoredInterfacesSummary: String,
    privateAddressCidrsSummary: String,
    tunBypassRuleSetsSummary: String,
    onOpenTunBypassRuleSets: () -> Unit,
    onOpenLocalProxySettings: () -> Unit,
    onEnableTrafficStatsNotificationChange: (Boolean) -> Unit,
    onOpenAppProxyGroups: () -> Unit,
    onEnableVpnPrivateAddressBypassChange: (Boolean) -> Unit,
    onEnableVpnAppendHttpProxyChange: (Boolean) -> Unit,
    onEnableVpnHevTunChange: (Boolean) -> Unit,
    onEnableAutoConnectChange: (Boolean) -> Unit,
    onOpenTunSettings: () -> Unit,
    onEnableRootBootScriptChange: (Boolean) -> Unit,
    onEnableRootEbpfRulesChange: (Boolean) -> Unit,
    onEnableRootEbpfDirectCidrBypassChange: (Boolean) -> Unit,
    onEnableRootDeepSleepChange: (Boolean) -> Unit,
    onEnableRootFakeIcmpChange: (Boolean) -> Unit,
    onEnableRootIpv6DisablerChange: (Boolean) -> Unit,
    onOpenExternalInterfaces: () -> Unit,
    onOpenServiceControl: () -> Unit,
    onOpenIgnoredInterfaces: () -> Unit,
    onOpenPrivateAddresses: () -> Unit,
) {
    val rawState = LocalRawConfigState.current
    val raw = rawState.snapshot
    AnimatedVisibility(
        visible = runMode == RunModeVpnService,
        enter = AsteriskMotion.contentEnter(),
        exit = ExitTransition.None,
    ) {
        Column {
            SettingsSectionTitle(text = stringResource(R.string.settings_proxy_vpn_service))
            SettingsSectionCard {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_start_on_boot),
                    icon = Icons.Rounded.PowerSettingsNew,
                    summary = stringResource(R.string.settings_auto_connect_summary),
                    checked = enableAutoConnect,
                    onCheckedChange = onEnableAutoConnectChange,
                    accent = IconAccent.MaskPink,
                )
                LocalProxyPreference(
                    summary = localProxySettingsSummary,
                    onClick = onOpenLocalProxySettings,
                )
                SettingsActionRow(
                    title = stringResource(R.string.app_proxy_groups_title),
                    summary = stringResource(R.string.app_proxy_groups_summary),
                    icon = Icons.Rounded.Apps,
                    onClick = onOpenAppProxyGroups,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_traffic_stats_notification),
                    accent = IconAccent.MaskPink,
                    icon = Icons.Rounded.Notifications,
                    summary = stringResource(R.string.settings_traffic_stats_notification_summary),
                    checked = enableTrafficStatsNotification,
                    onCheckedChange = onEnableTrafficStatsNotificationChange,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_vpn_bypass_private_addresses),
                    summary = stringResource(R.string.settings_vpn_bypass_private_addresses_summary),
                    checked = enableVpnPrivateAddressBypass,
                    onCheckedChange = onEnableVpnPrivateAddressBypassChange,
                    icon = Icons.Rounded.Route,
                    accent = IconAccent.MaskGreen,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_vpn_append_http_proxy),
                        accent = IconAccent.MaskOrange,
                        icon = Icons.Rounded.Http,
                        summary = stringResource(R.string.settings_vpn_append_http_proxy_summary),
                        checked = enableVpnAppendHttpProxy,
                        onCheckedChange = onEnableVpnAppendHttpProxyChange,
                    )
                }
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_vpn_hev_tun),
                    accent = IconAccent.MaskYellow,
                    icon = Icons.Rounded.Memory,
                    summary = stringResource(R.string.settings_vpn_hev_tun_summary),
                    checked = enableVpnHevTun,
                    onCheckedChange = onEnableVpnHevTunChange,
                )
                SettingsActionRow(
                    title = stringResource(R.string.settings_tun),
                    accent = IconAccent.MaskBlueVariant,
                    icon = Icons.Rounded.SettingsInputComponent,
                    summary = tunSettingsSummary,
                    onClick = onOpenTunSettings,
                )
            }
        }
    }
    AnimatedVisibility(
        visible = runMode.isRootRunMode(),
        enter = AsteriskMotion.contentEnter(),
        exit = ExitTransition.None,
    ) {
        Column {
            SettingsSectionTitle(
                text = stringResource(
                    when (runMode) {
                        RunModeTun -> R.string.settings_proxy_tun
                        RunModeTun2Socks -> R.string.settings_proxy_tun2socks
                        RunModeBpf2Socks -> R.string.settings_proxy_bpf2socks
                        else -> R.string.settings_proxy_tproxy
                    },
                ),
            )
            SettingsSectionCard {
                AnimatedVisibility(
                    visible = runMode.isRootRunMode(),
                    enter = AsteriskMotion.contentEnter(),
                    exit = AsteriskMotion.contentExit(),
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_start_on_boot),
                        accent = IconAccent.MaskPink,
                        icon = Icons.Rounded.PowerSettingsNew,
                        summary = stringResource(R.string.settings_root_boot_script_summary),
                        checked = enableRootBootScript,
                        onCheckedChange = onEnableRootBootScriptChange,
                    )
                }
                SettingsActionRow(
                    title = stringResource(R.string.settings_service_control),
                    accent = IconAccent.MaskPink,
                    icon = Icons.Rounded.PowerSettingsNew,
                    summary = stringResource(R.string.settings_service_control_summary),
                    onClick = onOpenServiceControl,
                )
                if (runMode.supportsRootDeepSleep()) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_root_deep_sleep),
                        icon = Icons.Rounded.Bedtime,
                        accent = IconAccent.MaskGreen,
                        summary = stringResource(R.string.settings_root_deep_sleep_summary),
                        checked = enableRootDeepSleep,
                        onCheckedChange = onEnableRootDeepSleepChange,
                    )
                }
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_root_fake_icmp),
                    icon = Icons.Rounded.UTurnLeft,
                    accent = IconAccent.MaskBlue,
                    summary = stringResource(R.string.settings_root_fake_icmp_summary),
                    checked = enableRootFakeIcmp,
                    onCheckedChange = onEnableRootFakeIcmpChange,
                )
                if (runMode == RunModeTun && !rawState.showsReadOnlyYamlValues) {
                    SettingsActionRow(
                        title = stringResource(R.string.settings_root_ebpf_bypass_direct_cidrs),
                        accent = IconAccent.MaskGreen,
                        icon = Icons.Rounded.Route,
                        summary = tunBypassRuleSetsSummary,
                        onClick = onOpenTunBypassRuleSets,
                    )
                }
                AnimatedVisibility(
                    visible = runMode.supportsRootEbpfMatcher(),
                    enter = AsteriskMotion.contentEnter(),
                    exit = AsteriskMotion.contentExit(),
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_root_ebpf_matcher),
                        accent = IconAccent.MaskPurple,
                        icon = Icons.Rounded.Security,
                        summary = stringResource(R.string.settings_root_ebpf_matcher_summary),
                        checked = enableRootEbpfRules,
                        onCheckedChange = onEnableRootEbpfRulesChange,
                    )
                }
                AnimatedVisibility(
                    visible = runMode != RunModeTun && (enableRootEbpfRules || runMode == RunModeBpf2Socks),
                    enter = AsteriskMotion.contentEnter(),
                    exit = AsteriskMotion.contentExit(),
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_root_ebpf_bypass_direct_cidrs),
                        accent = IconAccent.MaskGreen,
                        icon = Icons.Rounded.Route,
                        summary = stringResource(R.string.settings_root_ebpf_bypass_direct_cidrs_summary),
                        checked = enableRootEbpfDirectCidrBypass,
                        onCheckedChange = onEnableRootEbpfDirectCidrBypassChange,
                    )
                }
                if (runMode.supportsAppListEnhancement()) {
                    EnhancementModulePreference()
                }
                AnimatedVisibility(
                    visible = !enableIpv6,
                    enter = AsteriskMotion.contentEnter(),
                    exit = AsteriskMotion.contentExit(),
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_root_ipv6_disabler),
                        accent = IconAccent.MaskBlue,
                        icon = Icons.Rounded.Public,
                        summary = stringResource(R.string.settings_root_ipv6_disabler_summary),
                        checked = enableRootIpv6Disabler,
                        onCheckedChange = onEnableRootIpv6DisablerChange,
                    )
                }
                SettingsActionRow(
                    title = stringResource(R.string.app_proxy_groups_title),
                    summary = stringResource(R.string.app_proxy_groups_summary),
                    icon = Icons.Rounded.Apps,
                    onClick = onOpenAppProxyGroups,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_traffic_stats_notification),
                    accent = IconAccent.MaskPink,
                    icon = Icons.Rounded.Notifications,
                    summary = stringResource(R.string.settings_traffic_stats_notification_summary),
                    checked = enableTrafficStatsNotification,
                    onCheckedChange = onEnableTrafficStatsNotificationChange,
                )
                LocalProxyPreference(
                    summary = localProxySettingsSummary,
                    onClick = onOpenLocalProxySettings,
                )
                if (rawState.showsReadOnlyYamlValues && runMode.usesRootSocksBridge()) {
                    SettingsActionRow(
                        title = stringResource(R.string.settings_root_socks5_port),
                        accent = IconAccent.MaskBlue,
                        icon = Icons.Rounded.Router,
                        summary = localProxySettingsSummary,
                        onClick = onOpenLocalProxySettings,
                    )
                }
                AnimatedVisibility(
                    visible = runMode == RunModeTun || runMode == RunModeTun2Socks,
                    enter = AsteriskMotion.contentEnter(),
                    exit = AsteriskMotion.contentExit(),
                ) {
                    if (!rawState.showsReadOnlyYamlValues || runMode == RunModeTun2Socks) {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_tun),
                            accent = IconAccent.MaskBlueVariant,
                            icon = Icons.Rounded.SettingsInputComponent,
                            summary = tunSettingsSummary,
                            onClick = onOpenTunSettings,
                        )
                    } else {
                        SettingsReadOnlyRow(
                            title = stringResource(R.string.settings_tun),
                            accent = IconAccent.MaskBlueVariant,
                            value = raw?.tunInbound?.value?.let { "${it.device} · ${it.stack} · ${it.mtu}" }
                                ?: stringResource(R.string.settings_value_not_configured),
                            summary = raw?.tunInbound?.path ?: rawState.unavailableReason.orEmpty(),
                            icon = Icons.Rounded.SettingsInputComponent,
                        )
                    }
                }
                SettingsActionRow(
                    title = stringResource(R.string.settings_external_interfaces),
                    accent = IconAccent.MaskGrey,
                    icon = Icons.Rounded.Cable,
                    summary = externalInterfacesSummary,
                    onClick = onOpenExternalInterfaces,
                )
                if (runMode != RunModeTun) {
                    SettingsActionRow(
                        title = stringResource(R.string.settings_ignored_interfaces),
                        accent = IconAccent.MaskRed,
                        icon = Icons.Rounded.Block,
                        summary = ignoredInterfacesSummary,
                        onClick = onOpenIgnoredInterfaces,
                    )
                    SettingsActionRow(
                        title = stringResource(R.string.settings_private_addresses),
                        accent = IconAccent.MaskOrange,
                        icon = Icons.Rounded.HomeWork,
                        summary = privateAddressCidrsSummary,
                        onClick = onOpenPrivateAddresses,
                    )
                }
            }
        }
    }
}

/** The local proxy entry: editable, or the YAML value when the raw profile owns it. */
@Composable
private fun LocalProxyPreference(
    summary: String,
    onClick: () -> Unit,
) {
    val rawState = LocalRawConfigState.current
    val raw = rawState.snapshot
    if (!rawState.showsReadOnlyYamlValues) {
        SettingsActionRow(
            title = stringResource(R.string.settings_local_proxy),
            accent = IconAccent.MaskBlue,
            icon = Icons.Rounded.Router,
            summary = summary,
            onClick = onClick,
        )
    } else {
        SettingsReadOnlyRow(
            title = stringResource(R.string.settings_local_proxy),
            accent = IconAccent.MaskBlue,
            value = raw?.socksInbound?.value?.port?.toString()
                ?: stringResource(R.string.settings_value_not_configured),
            summary = raw?.socksInbound?.path ?: rawState.unavailableReason.orEmpty(),
            icon = Icons.Rounded.Router,
        )
    }
}

@Composable
internal fun SettingsLogsSection(
    onOpenCoreLogs: () -> Unit,
    onOpenLogcatLogs: () -> Unit,
) {
    SettingsSectionTitle(text = stringResource(R.string.settings_logs))
    SettingsSectionCard {
        SettingsActionRow(
            title = stringResource(R.string.core_logs_title),
            accent = IconAccent.MaskGreen,
            icon = Icons.AutoMirrored.Rounded.Article,
            onClick = onOpenCoreLogs,
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_logcat),
            accent = IconAccent.MaskPurple,
            icon = Icons.Rounded.Terminal,
            onClick = onOpenLogcatLogs,
        )
    }
}

@Composable
internal fun SettingsBackupRestoreSection(
    progressText: String?,
    onBackupUserData: () -> Unit,
    onRestoreUserData: () -> Unit,
) {
    val busy = progressText != null
    SettingsSectionTitle(text = stringResource(R.string.settings_backup_restore))
    SettingsSectionCard {
        SettingsActionRow(
            title = stringResource(R.string.settings_backup_user_data),
            summary = stringResource(R.string.settings_backup_user_data_summary),
            icon = Icons.Rounded.FileUpload,
            enabled = !busy,
            onClick = onBackupUserData,
            accent = IconAccent.MaskYellow,
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_restore_user_data),
            summary = stringResource(R.string.settings_restore_user_data_summary),
            icon = Icons.Rounded.FileDownload,
            enabled = !busy,
            onClick = onRestoreUserData,
            accent = IconAccent.MaskYellow,
        )
        AnimatedVisibility(
            visible = progressText != null,
            enter = AsteriskMotion.contentEnter(),
            exit = AsteriskMotion.contentExit(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = progressText.orEmpty(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
internal fun SettingsAboutSection(
    onOpenAbout: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    SettingsSectionTitle(text = stringResource(R.string.about_title))
    SettingsSectionCard(bottomPadding = 0.dp) {
        SettingsActionRow(
            title = stringResource(R.string.settings_about_project),
            accent = IconAccent.MaskBlue,
            icon = Icons.AutoMirrored.Rounded.Help,
            onClick = onOpenAbout,
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_open_source_licenses),
            accent = IconAccent.MaskGrey,
            icon = Icons.Rounded.Policy,
            onClick = onOpenLicenses,
        )
    }
}
