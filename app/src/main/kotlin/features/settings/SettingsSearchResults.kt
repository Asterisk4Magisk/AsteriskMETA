// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import app.R
import app.modes.RunModeBpf2Socks
import app.modes.RunModeTun
import app.modes.RunModeTun2Socks
import app.modes.RunModeVpnService
import app.modes.isRootRunMode
import app.modes.isRootSleepSupportAvailable
import app.modes.supportsRootEbpfMatcher
import app.modes.usesRootSocksBridge
import system.AndroidLauncherIcon
import ui.components.IconAccent
import ui.icons.AsteriskIcons as Icons

internal data class SettingsSearchEntry(
    val title: String,
    val parent: String,
    val icon: ImageVector,
    val accent: IconAccent,
    val onClick: () -> Unit,
)

internal fun filterSettingsSearchEntries(
    entries: List<SettingsSearchEntry>,
    query: String,
): List<SettingsSearchEntry> = entries.filter { matchesSettingsQuery(it.title, it.parent, query) }

private fun Int.showsTunSettings(): Boolean =
    this == RunModeVpnService || this == RunModeTun || this == RunModeTun2Socks

@Composable
internal fun settingsTopLevelSearchItems(
    runMode: Int,
    enableIpv6: Boolean,
    enableRootEbpfRules: Boolean,
    rawState: SettingsRawConfigState,
    showAutoSwitch: Boolean,
    dnsSummary: String,
    snifferSummary: String,
    localProxySummary: String,
    overrideScriptSummary: String,
    tunSummary: String,
    tunBypassRuleSetsSummary: String,
    externalInterfacesSummary: String,
    ignoredInterfacesSummary: String,
    privateAddressesSummary: String,
): List<SettingsSearchItem> {
    val rawConfigEnabled = rawState.showsReadOnlyYamlValues
    val raw = rawState.snapshot
    fun rawSummary(path: String?, fallback: String = ""): String =
        if (rawConfigEnabled) path ?: rawState.unavailableReason.orEmpty() else fallback

    return listOfNotNull(
        SettingsSearchItem(
            SettingsSectionId.Privacy,
            stringResource(R.string.settings_hide_recent_tasks),
            stringResource(R.string.settings_hide_recent_tasks_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Privacy,
            stringResource(R.string.settings_allow_screenshots),
            stringResource(R.string.settings_allow_screenshots_summary),
        ),
        if (AndroidLauncherIcon.isSupported) {
            SettingsSearchItem(
                SettingsSectionId.Privacy,
                stringResource(R.string.settings_hide_launcher_icon),
                stringResource(R.string.settings_hide_launcher_icon_summary, AndroidLauncherIcon.DIAL_CODE),
            )
        } else {
            null
        },
        SettingsSearchItem(
            SettingsSectionId.Apps,
            stringResource(R.string.settings_personalization),
            stringResource(R.string.settings_personalization_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Apps,
            stringResource(R.string.settings_language),
        ),
        SettingsSearchItem(
            SettingsSectionId.Core,
            stringResource(R.string.proxy_app_list_title),
            stringResource(R.string.settings_app_management_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Core,
            stringResource(R.string.settings_resource_management),
            stringResource(R.string.settings_resource_management_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Core,
            stringResource(R.string.settings_dns),
            rawSummary(raw?.let { "DNS hijack · ${it.dnsHijack.path}" }, dnsSummary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Core,
            stringResource(R.string.settings_sniffer),
            rawSummary(raw?.snifferEnabled?.path, snifferSummary),
        ),
        SettingsSearchItem(SettingsSectionId.Core, stringResource(R.string.connection_test_settings_title), stringResource(R.string.connection_test_settings_summary)),
        if (showAutoSwitch) {
            SettingsSearchItem(
                SettingsSectionId.Core,
                stringResource(R.string.settings_auto_switch),
                stringResource(R.string.settings_auto_switch_summary),
            )
        } else null,
        // Raw configuration shows Geodata as read-only rows; otherwise it lives in the Other sheet.
        if (rawConfigEnabled) {
            SettingsSearchItem(
                SettingsSectionId.Core,
                stringResource(R.string.settings_geodata_mode),
                rawSummary(raw?.geodataMode?.path),
            )
        } else {
            null
        },
        if (rawConfigEnabled) {
            SettingsSearchItem(
                SettingsSectionId.Core,
                stringResource(R.string.settings_geodata_loader),
                rawSummary(raw?.geodataLoader?.path),
            )
        } else {
            SettingsSearchItem(
                SettingsSectionId.Core,
                stringResource(R.string.settings_other),
                stringResource(R.string.settings_other_summary),
            )
        },
        SettingsSearchItem(
            SettingsSectionId.Core,
            stringResource(R.string.settings_log_level),
            rawSummary(raw?.logLevel?.path),
        ),
        SettingsSearchItem(
            SettingsSectionId.Advanced,
            stringResource(R.string.settings_broadcast_control),
            stringResource(R.string.settings_broadcast_control_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Advanced,
            "IPv6",
            rawSummary(raw?.ipv6?.path, stringResource(R.string.settings_ipv6_summary)),
        ),
        if (enableIpv6 && !rawConfigEnabled) SettingsSearchItem(
            SettingsSectionId.Advanced,
            stringResource(R.string.settings_ipv6_prefer),
            stringResource(R.string.settings_ipv6_prefer_summary),
        ) else null,
        SettingsSearchItem(
            SettingsSectionId.Advanced,
            stringResource(R.string.mihomo_profile_override_script),
            if (rawConfigEnabled) "" else overrideScriptSummary,
        ),
        SettingsSearchItem(
            SettingsSectionId.Advanced,
            stringResource(R.string.settings_run_mode),
        ),
        SettingsSearchItem(
            SettingsSectionId.Proxy,
            stringResource(R.string.settings_local_proxy),
            rawSummary(raw?.socksInbound?.path, localProxySummary),
        ),
        if (rawConfigEnabled && runMode.usesRootSocksBridge()) {
            SettingsSearchItem(
                SettingsSectionId.Proxy,
                stringResource(R.string.settings_root_socks5_port),
                localProxySummary,
            )
        } else null,
        SettingsSearchItem(
            SettingsSectionId.Vpn,
            stringResource(R.string.settings_start_on_boot),
            stringResource(R.string.settings_auto_connect_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Proxy,
            stringResource(R.string.app_proxy_groups_title),
            stringResource(R.string.app_proxy_groups_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Proxy,
            stringResource(R.string.settings_traffic_stats_notification),
            stringResource(R.string.settings_traffic_stats_notification_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Vpn,
            stringResource(R.string.settings_vpn_bypass_private_addresses),
            stringResource(R.string.settings_vpn_bypass_private_addresses_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Vpn,
            stringResource(R.string.settings_vpn_allow_bypass),
            stringResource(R.string.settings_vpn_allow_bypass_summary),
        ),
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            SettingsSearchItem(
                SettingsSectionId.Vpn,
                stringResource(R.string.settings_vpn_append_http_proxy),
                stringResource(R.string.settings_vpn_append_http_proxy_summary),
            )
        } else {
            null
        },
        SettingsSearchItem(
            SettingsSectionId.Vpn,
            stringResource(R.string.settings_vpn_hev_tun),
            stringResource(R.string.settings_vpn_hev_tun_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Tun,
            stringResource(R.string.settings_tun),
            if (runMode == RunModeTun) rawSummary(raw?.tunInbound?.path, tunSummary) else tunSummary,
        ),
        SettingsSearchItem(
            SettingsSectionId.Tproxy,
            stringResource(R.string.settings_start_on_boot),
            stringResource(R.string.settings_root_boot_script_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.Tproxy,
            stringResource(R.string.settings_service_control),
            stringResource(R.string.settings_service_control_summary),
        ),
        if (runMode.isRootSleepSupportAvailable()) SettingsSearchItem(
            SettingsSectionId.Tproxy,
            stringResource(R.string.settings_root_sleep_support),
            stringResource(R.string.settings_root_sleep_support_summary),
        ) else null,
        SettingsSearchItem(
            SettingsSectionId.Tproxy,
            stringResource(R.string.settings_root_fake_icmp),
            stringResource(R.string.settings_root_fake_icmp_summary),
        ),
        if (runMode.supportsRootEbpfMatcher()) SettingsSearchItem(
            SettingsSectionId.Tproxy,
            stringResource(R.string.settings_root_ebpf_matcher),
            stringResource(R.string.settings_root_ebpf_matcher_summary),
        ) else null,
        if (runMode == RunModeTun && !rawConfigEnabled) {
            SettingsSearchItem(
                SettingsSectionId.Tproxy,
                stringResource(R.string.settings_root_ebpf_bypass_direct_cidrs),
                tunBypassRuleSetsSummary,
            )
        } else if (runMode != RunModeTun && (enableRootEbpfRules || runMode == RunModeBpf2Socks)) {
            SettingsSearchItem(
                SettingsSectionId.Tproxy,
                stringResource(R.string.settings_root_ebpf_bypass_direct_cidrs),
                stringResource(R.string.settings_root_ebpf_bypass_direct_cidrs_summary),
            )
        } else null,
        if (!enableIpv6) SettingsSearchItem(
            SettingsSectionId.Tproxy,
            stringResource(R.string.settings_root_ipv6_disabler),
            stringResource(R.string.settings_root_ipv6_disabler_summary),
        ) else null,
        SettingsSearchItem(
            SettingsSectionId.Tproxy,
            stringResource(R.string.settings_external_interfaces),
            externalInterfacesSummary,
        ),
        if (runMode != RunModeTun) SettingsSearchItem(
            SettingsSectionId.Tproxy,
            stringResource(R.string.settings_ignored_interfaces),
            ignoredInterfacesSummary,
        ) else null,
        if (runMode != RunModeTun) SettingsSearchItem(
            SettingsSectionId.Tproxy,
            stringResource(R.string.settings_private_addresses),
            privateAddressesSummary,
        ) else null,
        SettingsSearchItem(SettingsSectionId.Logs, stringResource(R.string.core_logs_title)),
        SettingsSearchItem(SettingsSectionId.Logs, stringResource(R.string.settings_logcat)),
        SettingsSearchItem(
            SettingsSectionId.BackupRestore,
            stringResource(R.string.settings_backup_user_data),
            stringResource(R.string.settings_backup_user_data_summary),
        ),
        SettingsSearchItem(
            SettingsSectionId.BackupRestore,
            stringResource(R.string.settings_restore_user_data),
            stringResource(R.string.settings_restore_user_data_summary),
        ),
        SettingsSearchItem(SettingsSectionId.About, stringResource(R.string.settings_about_project)),
        SettingsSearchItem(SettingsSectionId.About, stringResource(R.string.settings_open_source_licenses)),
    ).filter { item ->
        when (item.section) {
            SettingsSectionId.Vpn -> runMode == RunModeVpnService
            SettingsSectionId.Tproxy -> runMode.isRootRunMode()
            SettingsSectionId.Tun -> runMode.showsTunSettings()
            else -> true
        }
    }
}

@Composable
internal fun SettingsNestedSearchResults(
    query: String,
    entries: List<SettingsSearchEntry>,
) {
    val results = filterSettingsSearchEntries(entries, query)
    if (results.isEmpty()) return
    SettingsSectionTitle(text = stringResource(R.string.settings_search_results))
    SettingsSectionCard {
        results.forEach { entry ->
            SettingsActionRow(
                title = entry.title,
                summary = entry.parent,
                icon = entry.icon,
                accent = entry.accent,
                onClick = entry.onClick,
            )
        }
    }
}

@Composable
internal fun settingsNestedSearchEntries(
    runMode: Int,
    showTunStack: Boolean,
    onOpenDns: () -> Unit,
    onOpenSniffer: () -> Unit,
    onOpenOther: () -> Unit,
    onOpenConnectionTest: () -> Unit,
    onOpenAutoSwitch: (() -> Unit)?,
    onOpenLocalProxy: () -> Unit,
    onOpenTun: () -> Unit,
    onOpenExternalInterfaces: () -> Unit,
): List<SettingsSearchEntry> {
    val dns = stringResource(R.string.settings_dns)
    val sniffer = stringResource(R.string.settings_sniffer)
    val other = stringResource(R.string.settings_other)
    val otherItems = listOf(
        stringResource(R.string.settings_geodata_mode),
        stringResource(R.string.settings_geodata_loader),
        stringResource(R.string.settings_other_find_process_mode),
    )
    val otherExternalControlItems = listOf(
        stringResource(R.string.settings_other_controller_port_fixed),
        stringResource(R.string.settings_other_controller_port),
        stringResource(R.string.settings_other_controller_secret),
        stringResource(R.string.settings_other_controller_listen_all_interfaces),
        stringResource(R.string.settings_other_controller_cors_allow_private_network),
        stringResource(R.string.settings_other_controller_cors_allow_origins),
        stringResource(R.string.settings_other_external_ui_override),
        stringResource(R.string.settings_other_external_ui),
        stringResource(R.string.settings_other_external_ui_url),
        stringResource(R.string.settings_other_external_ui_name),
    )
    val connectionTest = stringResource(R.string.connection_test_settings_title)
    val connectionTestItems = listOf(
        stringResource(R.string.connection_test_url),
        stringResource(R.string.connection_test_concurrent),
        stringResource(R.string.connection_test_timeout),
        stringResource(R.string.connection_test_override_unified_delay),
    )
    val autoSwitch = stringResource(R.string.settings_auto_switch)
    val autoSwitchItems = listOf(
        stringResource(R.string.auto_switch_enabled),
        stringResource(R.string.auto_switch_restore),
        stringResource(R.string.auto_switch_log_title),
        stringResource(R.string.auto_switch_groups),
        stringResource(R.string.auto_switch_regions),
        stringResource(R.string.auto_switch_keywords),
        stringResource(R.string.auto_switch_failures),
        stringResource(R.string.auto_switch_interval),
    )
    val localProxy = stringResource(R.string.settings_local_proxy)
    val tun = stringResource(R.string.settings_tun)
    val externalInterfaces = stringResource(R.string.settings_external_interfaces)

    val dnsItems = listOf(
        stringResource(R.string.settings_dns_override),
        stringResource(R.string.settings_dns_enhanced_mode),
        stringResource(R.string.settings_dns_respect_rules),
        stringResource(R.string.settings_dns_prefer_h3),
        stringResource(R.string.settings_dns_store_fake_ip),
        stringResource(R.string.settings_dns_fake_ip_range),
        stringResource(R.string.settings_dns_fake_ip_filter),
        stringResource(R.string.settings_dns_default_nameserver),
        stringResource(R.string.settings_dns_nameserver),
        stringResource(R.string.settings_dns_proxy_server_nameserver),
        stringResource(R.string.settings_dns_fallback),
        stringResource(R.string.settings_dns_nameserver_policy),
        stringResource(R.string.settings_dns_geoip_filter),
        stringResource(R.string.settings_dns_geoip_code),
        stringResource(R.string.settings_dns_domain),
        stringResource(R.string.settings_dns_use_hosts),
        stringResource(R.string.settings_dns_use_system_hosts),
        stringResource(R.string.settings_dns_hosts),
    )
    val snifferItems = listOf(
        stringResource(R.string.settings_sniffer_override),
        stringResource(R.string.settings_sniffer_enable),
        stringResource(R.string.settings_sniffer_override_destination),
        stringResource(R.string.settings_sniffer_force_dns_mapping),
        stringResource(R.string.settings_sniffer_parse_pure_ip),
        stringResource(R.string.settings_sniffer_http_ports),
        stringResource(R.string.settings_sniffer_tls_ports),
        stringResource(R.string.settings_sniffer_quic_ports),
        stringResource(R.string.settings_sniffer_http_override_destination),
        stringResource(R.string.settings_sniffer_tls_override_destination),
        stringResource(R.string.settings_sniffer_quic_override_destination),
        stringResource(R.string.settings_sniffer_force_domain),
        stringResource(R.string.settings_sniffer_skip_domain),
        stringResource(R.string.settings_sniffer_skip_src_address),
        stringResource(R.string.settings_sniffer_skip_dst_address),
    )
    val localProxyItems = listOfNotNull(
        if (runMode.usesRootSocksBridge()) stringResource(R.string.settings_root_socks5_port) else null,
        if (runMode == RunModeBpf2Socks) stringResource(R.string.settings_bpf2socks_bridge_port) else null,
        stringResource(R.string.settings_local_proxy_port),
        stringResource(R.string.settings_local_proxy_dynamic_port),
        stringResource(R.string.settings_local_proxy_listen_all_interfaces),
        stringResource(R.string.settings_local_proxy_username),
        stringResource(R.string.settings_local_proxy_password),
    )
    val tunItems = buildList {
        if (showTunStack) {
            add(stringResource(R.string.settings_tun_stack))
            add(stringResource(R.string.settings_tun_congestion_controller))
        }
        add(stringResource(R.string.settings_tun_mtu))
        add(stringResource(R.string.settings_tun_vpn_dns))
        add(stringResource(R.string.settings_tun_ipv4_cidr))
        add(stringResource(R.string.settings_tun_ipv6_cidr))
    }
    val externalItems = listOf(
        stringResource(R.string.settings_external_interfaces_wifi),
        stringResource(R.string.settings_external_interfaces_usb),
        stringResource(R.string.settings_external_interfaces_bluetooth),
        stringResource(R.string.settings_external_interfaces_ethernet),
    )

    return buildList {
        connectionTestItems.forEach { add(SettingsSearchEntry(it, connectionTest, Icons.Rounded.Speed, IconAccent.MaskBlue, onOpenConnectionTest)) }
        if (onOpenAutoSwitch != null) {
            autoSwitchItems.forEach { add(SettingsSearchEntry(it, autoSwitch, Icons.Rounded.Sync, IconAccent.MaskGreen, onOpenAutoSwitch)) }
        }
        dnsItems.forEach { add(SettingsSearchEntry(it, dns, Icons.Rounded.Dns, IconAccent.MaskBlueVariant, onOpenDns)) }
        snifferItems.forEach { add(SettingsSearchEntry(it, sniffer, Icons.Rounded.TravelExplore, IconAccent.MaskGreen, onOpenSniffer)) }
        otherItems.forEach { add(SettingsSearchEntry(it, other, Icons.Rounded.Widgets, IconAccent.MaskGrey, onOpenOther)) }
        if (runMode != RunModeVpnService) {
            otherExternalControlItems.forEach { add(SettingsSearchEntry(it, other, Icons.Rounded.Widgets, IconAccent.MaskGrey, onOpenOther)) }
        }
        localProxyItems.forEach { add(SettingsSearchEntry(it, localProxy, Icons.Rounded.Router, IconAccent.MaskBlue, onOpenLocalProxy)) }
        if (runMode.showsTunSettings()) {
            tunItems.forEach { add(SettingsSearchEntry(it, tun, Icons.Rounded.SettingsInputComponent, IconAccent.MaskBlueVariant, onOpenTun)) }
        }
        if (runMode.isRootRunMode() && runMode != RunModeTun) {
            externalItems.forEach { add(SettingsSearchEntry(it, externalInterfaces, Icons.Rounded.Cable, IconAccent.MaskGrey, onOpenExternalInterfaces)) }
        }
    }
}
