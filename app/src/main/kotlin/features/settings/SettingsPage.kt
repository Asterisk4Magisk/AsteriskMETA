// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings

import android.net.VpnService
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.LocalAppServices
import app.LocalAppStateStore
import app.LocalIsWideScreen
import app.LocalNavigator
import app.LocalUpdateAppState
import app.ProjectInfo
import app.R
import app.collectAppState
import app.modes.RunModeBpf2Socks
import app.modes.RunModeTproxy
import app.modes.RunModeTun
import app.modes.RunModeTun2Socks
import app.modes.RunModeVpnService
import app.modes.isRootRunMode
import app.navigation.Route
import data.backup.AppBackupRestorePreview
import engine.mihomo.CoreCapabilitiesStore
import engine.mihomo.raw.MihomoRawConfigParser
import engine.proxy.ProxyServiceResult
import engine.proxy.withResolvedDynamicLocalProxyPort
import features.settings.sheets.externalInterfacesSummary
import features.settings.sheets.ignoredInterfacesSummary
import features.settings.sheets.privateAddressCidrsSummary
import features.settings.sheets.snifferSettingsSummary
import features.settings.sheets.tunSettingsSummary
import features.settings.sheets.tunSharedNetworkInterfacesSummary
import features.settings.usecase.RootBootScriptResult
import features.settings.usecase.RootEbpfProbeResult
import features.settings.usecase.SwitchRunModeResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.KeyColors
import ui.components.AsteriskContentHeader
import ui.components.AsteriskScaffold
import ui.components.AsteriskSearchTopAppBar
import ui.layout.LocalAdaptiveWindow
import ui.layout.pageContentPaddingWithCutout
import ui.layout.pageHorizontalPadding
import ui.layout.rememberPageGutter
import ui.layout.pageListPadding
import ui.layout.pageReadableWidth
import ui.layout.pageScrollModifiers
import ui.text.formatTemplate

private enum class SettingsBackupRestoreOperation {
    Exporting,
    Reading,
    Restoring,
}

@Composable
fun SettingsPage(
    padding: PaddingValues,
) {
    val topAppBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var searchQuery by rememberSaveable { mutableStateOf("") }

    AsteriskScaffold(
        topBar = {
            AsteriskSearchTopAppBar(
                modifier = if (LocalIsWideScreen.current) {
                    Modifier.pageReadableWidth()
                        .padding(horizontal = (rememberPageGutter() - 16.dp).coerceAtLeast(0.dp))
                } else {
                    Modifier
                },
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = stringResource(R.string.common_search),
                scrollBehavior = topAppBarScrollBehavior,
                title = {
                    Column {
                        Text(
                            stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            "v${ProjectInfo.VERSION_NAME} (${ProjectInfo.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        SettingsContent(
            innerPadding = innerPadding,
            outerPadding = padding,
            topAppBarScrollBehavior = topAppBarScrollBehavior,
            searchQuery = searchQuery,
        )
    }
}

@Composable
private fun SettingsContent(
    innerPadding: PaddingValues,
    outerPadding: PaddingValues,
    topAppBarScrollBehavior: TopAppBarScrollBehavior,
    searchQuery: String,
) {
    val stateStore = LocalAppStateStore.current
    val appState by stateStore.collectAppState()
    val isWideScreen = LocalIsWideScreen.current
    val updateAppState = LocalUpdateAppState.current
    val navigator = LocalNavigator.current
    val services = LocalAppServices.current
    val context = LocalContext.current
    val switchRunModeUseCase = services.switchRunModeUseCase
    val rootBootScriptUseCase = services.rootBootScriptUseCase
    val rootEbpfProbeUseCase = services.rootEbpfProbeUseCase
    val appBackupUseCase = services.appBackupUseCase
    val proxyServiceUseCase = services.proxyServiceUseCase
    val tipNotifier = services.tipNotifier
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val wideGridState = rememberLazyGridState()
    val searchGridState = rememberLazyGridState()
    val hasSearch = searchQuery.isNotBlank()
    val wideSearch = isWideScreen && hasSearch
    LaunchedEffect(searchQuery, wideSearch) {
        if (wideSearch) searchGridState.scrollToItem(0)
    }
    var runModeSwitchInProgress by rememberSaveable { mutableStateOf(false) }
    var rootBootScriptSwitchInProgress by rememberSaveable { mutableStateOf(false) }
    var rootEbpfSwitchInProgress by rememberSaveable { mutableStateOf(false) }
    var backupRestoreOperation by remember {
        mutableStateOf<SettingsBackupRestoreOperation?>(null)
    }
    var pendingRestorePreview by remember {
        mutableStateOf<AppBackupRestorePreview?>(null)
    }
    val contentPadding = pageContentPaddingWithCutout(
        innerPadding = innerPadding,
        outerPadding = outerPadding,
        isWideScreen = isWideScreen,
    )
    // Section titles and search results already provide their own top spacing.
    val listPadding = pageListPadding(contentPadding, topExtra = 0.dp)

    val colorModeOptions = listOf(
        stringResource(R.string.option_follow_system),
        stringResource(R.string.option_light),
        stringResource(R.string.option_dark),
    )
    val chartStyleOptions = listOf(
        stringResource(R.string.option_chart_dots),
        stringResource(R.string.option_chart_lines),
    )
    val languageOptions = listOf(
        stringResource(R.string.option_follow_system),
        stringResource(R.string.option_english),
        stringResource(R.string.option_simplified_chinese),
    )
    val coreCapabilities by CoreCapabilitiesStore.state.collectAsState()
    LaunchedEffect(Unit) {
        CoreCapabilitiesStore.initialize()
    }
    val runModeItems = listOf(
        RunModeVpnService to stringResource(R.string.settings_run_mode_vpn_service),
        RunModeTproxy to stringResource(R.string.settings_run_mode_tproxy),
        RunModeTun to stringResource(R.string.settings_run_mode_tun),
        RunModeTun2Socks to stringResource(R.string.settings_run_mode_tun2socks),
        RunModeBpf2Socks to stringResource(R.string.settings_run_mode_bpf2socks),
    ).filter { (mode, _) -> coreCapabilities.supportsRunMode(mode) }
    val runModeOptions = runModeItems.map { item -> item.second }
    val selectedRunModeIndex = runModeItems
        .indexOfFirst { item -> item.first == appState.runMode }
        .takeIf { index -> index >= 0 }
        ?: 0
    val tunStackOptions = settingsTunStackOptions()
    val keyColorOptions = listOf(
        stringResource(R.string.theme_color_default),
        stringResource(R.string.theme_color_blue),
        stringResource(R.string.theme_color_green),
        stringResource(R.string.theme_color_violet),
        stringResource(R.string.theme_color_yellow),
        stringResource(R.string.theme_color_orange),
        stringResource(R.string.theme_color_sakura),
        stringResource(R.string.theme_color_cyan),
        stringResource(R.string.theme_color_coffee),
    ).take(KeyColors.size + 1)
    val rootRequiredMessage = stringResource(R.string.settings_root_required)
    val vpnPermissionDeniedMessage = stringResource(R.string.error_vpn_permission_denied)
    val rootBootScriptFailedMessage = stringResource(R.string.settings_root_boot_script_failed)
    val serviceStoppedMessage = stringResource(R.string.proxy_service_stopped)
    val logLevelFailedMessage = stringResource(R.string.settings_log_level)
    val backupExportedMessage = stringResource(R.string.settings_backup_exported)
    val backupExportFailedMessage = stringResource(R.string.settings_backup_export_failed)
    val restoreReadFailedMessage = stringResource(R.string.settings_restore_read_failed)
    val restoreCompletedMessage = stringResource(R.string.settings_restore_completed)
    val restoreFailedMessage = stringResource(R.string.settings_restore_failed)
    val restoreStopFailedMessage = stringResource(R.string.settings_restore_stop_failed)
    val restoreRootCleanupFailedMessage =
        stringResource(R.string.settings_restore_root_cleanup_failed)
    val backupRestoreProgressText = when (backupRestoreOperation) {
        SettingsBackupRestoreOperation.Exporting -> stringResource(R.string.settings_backup_exporting)
        SettingsBackupRestoreOperation.Reading -> stringResource(R.string.settings_backup_reading)
        SettingsBackupRestoreOperation.Restoring -> stringResource(R.string.settings_backup_restoring)
        null -> null
    }
    val backupRestoreExecutor = remember(
        proxyServiceUseCase,
        rootBootScriptUseCase,
        appBackupUseCase,
        updateAppState,
    ) {
        SettingsBackupRestoreExecutor(
            stopProxy = { runMode ->
                when (val result = proxyServiceUseCase.shutdown(runMode)) {
                    is ProxyServiceResult.Success -> {
                        updateAppState { state -> state.copy(proxyRunning = false) }
                        SettingsBackupCleanupResult.Success
                    }
                    is ProxyServiceResult.Failed -> SettingsBackupCleanupResult.Failed(result.error)
                }
            },
            uninstallRootBootScript = { finalizeRestore ->
                when (
                    val result = rootBootScriptUseCase.uninstallAndThen(
                        afterUninstall = finalizeRestore,
                    )
                ) {
                    RootBootScriptResult.Success -> SettingsBackupCleanupResult.Success
                    RootBootScriptResult.RootUnavailable -> SettingsBackupCleanupResult.Unavailable
                    is RootBootScriptResult.Failed -> SettingsBackupCleanupResult.Failed(result.error)
                }
            },
            replaceState = { preview ->
                try {
                    appBackupUseCase.applyRestore(preview) { restoredState ->
                        stateStore.replaceAllAndAwaitPersistence(restoredState)
                    }
                } catch (error: Throwable) {
                    updateAppState { state ->
                        state.copy(
                            proxyRunning = false,
                            enableRootBootScript = false,
                        )
                    }
                    throw error
                }
            },
        )
    }
    val localProxySettingsSummary = localProxySettingsSummary(
        runMode = appState.runMode,
        port = appState.localProxyPort,
        listenAllInterfaces = appState.localProxyListenAllInterfaces,
        transparentProxyPort = appState.transparentProxyPort,
        bpf2SocksBridgePort = appState.bpf2SocksBridgePort,
        socks5ProxyPort = appState.socks5ProxyPort,
    )
    val externalInterfacesSummary = if (appState.runMode == RunModeTun) {
        tunSharedNetworkInterfacesSummary(appState.tunSharedNetworkInterfaces)
    } else externalInterfacesSummary(appState.externalInterfaces)
    val ignoredInterfacesSummary = ignoredInterfacesSummary(appState.ignoredInterfaces)
    val privateAddressCidrsSummary = privateAddressCidrsSummary(appState.privateAddressCidrs)
    val dnsSummary = stringResource(
        if (appState.overrideDns) R.string.settings_dns_summary else R.string.settings_summary_follow_profile,
    )
    val snifferSummary = snifferSettingsSummary(
        overrideSniffer = appState.overrideSniffer,
        enableSniffer = appState.enableSniffer,
        snifferHttpPorts = appState.snifferHttpPorts,
        snifferTlsPorts = appState.snifferTlsPorts,
        snifferQuicPorts = appState.snifferQuicPorts,
    )
    val overrideScriptSummary = stringResource(R.string.mihomo_override_scripts_count)
        .formatTemplate("count" to appState.mihomoOverrideScripts.size)
    val tunSettingsSummary = tunSettingsSummary(
        tunStack = tunStackOptions[appState.mihomoTunStack.coerceIn(tunStackOptions.indices)],
        mtu = appState.tunMtu,
        vpnDns = appState.tunVpnDns,
        ipv4Cidr = appState.tunIpv4Cidr,
        ipv6Cidr = appState.tunIpv6Cidr,
        showTunStack = appState.showMihomoTunStackSettings,
        showVpnDns = appState.runMode == RunModeVpnService,
    )
    val sheetState = rememberSettingsSheetState(updateAppState)
    val rootGeneration by services.proxyEngine.rootStatusWatchGeneration.collectAsState()
    var showAutoSwitch by remember(appState.runMode, rootGeneration) { mutableStateOf(false) }
    LaunchedEffect(appState.runMode, rootGeneration) {
        showAutoSwitch = services.mihomoRuntime.usesBundledCore(appState.runMode)
        if (!showAutoSwitch) sheetState.showAutoSwitch = false
    }
    val openAutoSwitch: (() -> Unit)? = if (showAutoSwitch) {
        { sheetState.openAutoSwitch(appState) }
    } else {
        null
    }
    val selectedProfile = appState.mihomoProfiles.firstOrNull { it.id == appState.selectedMihomoProfileId }
        ?: appState.mihomoProfiles.firstOrNull()
    val rawConfigState by produceState(
        initialValue = SettingsRawConfigState(enabled = selectedProfile?.disableOverrides == true),
        key1 = selectedProfile?.id,
        key2 = selectedProfile?.contentSha256,
        key3 = selectedProfile?.disableOverrides,
    ) {
        value = if (selectedProfile?.disableOverrides == true && selectedProfile.hasContent) {
            withContext(Dispatchers.IO) {
                val parsed = runCatching {
                    MihomoRawConfigParser.parse(services.mihomoProfileContentStore.readBytes(selectedProfile))
                }.getOrElse { error ->
                    engine.mihomo.raw.MihomoRawConfigParseResult(
                        sourceBytes = byteArrayOf(),
                        error = error.message ?: "Unable to read configuration",
                    )
                }
                SettingsRawConfigState(
                    enabled = true,
                    snapshot = parsed.snapshot,
                    parseError = parsed.error,
                )
            }
        } else {
            SettingsRawConfigState(enabled = selectedProfile?.disableOverrides == true)
        }
    }
    val nestedSearchEntries = settingsNestedSearchEntries(
        showTunStack = appState.showMihomoTunStackSettings,
        runMode = appState.runMode,
        onOpenTunBypassRuleSets = { sheetState.openTunBypassRuleSets(appState) },
        onOpenDns = { sheetState.openDnsSettings(appState) },
        onOpenConnectionTest = { sheetState.openConnectionTestSettings(appState) },
        onOpenAutoSwitch = openAutoSwitch,
        onOpenSniffer = { sheetState.openSnifferSettings(appState) },
        onOpenOther = { sheetState.openOtherSettings(appState) },
        onOpenLocalProxy = { sheetState.openLocalProxySettings(appState) },
        onOpenTun = { sheetState.openTunSettings(appState) },
        onOpenExternalInterfaces = {
            if (appState.runMode == RunModeTun) sheetState.openTunSharedNetwork(appState)
            else sheetState.openExternalInterfaces(appState)
        },
        onOpenServiceControl = { sheetState.openServiceControl(appState) },
        onOpenIgnoredInterfaces = { sheetState.openIgnoredInterfaces(appState) },
        onOpenPrivateAddresses = { sheetState.openPrivateAddresses(appState) },
    )
    val topLevelSearchItems = settingsTopLevelSearchItems(
        runMode = appState.runMode,
        colorModeOptions = colorModeOptions,
        keyColorOptions = keyColorOptions,
        chartStyleOptions = chartStyleOptions,
        languageOptions = languageOptions,
        languageMode = appState.languageMode,
        rawConfigEnabled = rawConfigState.enabled,
        showAutoSwitch = showAutoSwitch,
        coreLogLevel = appState.coreLogLevel,
        runModeOptions = runModeOptions,
        selectedRunModeIndex = selectedRunModeIndex,
        dnsSummary = dnsSummary,
        snifferSummary = snifferSummary,
        localProxySummary = localProxySettingsSummary,
        overrideScriptSummary = overrideScriptSummary,
        tunSummary = tunSettingsSummary,
        externalInterfacesSummary = externalInterfacesSummary,
        ignoredInterfacesSummary = ignoredInterfacesSummary,
        privateAddressesSummary = privateAddressCidrsSummary,
    )
    val searchMatchCount = if (searchQuery.isBlank()) {
        0
    } else {
        filterSettingsItems(topLevelSearchItems, searchQuery).size +
            if (rawConfigState.enabled) 0 else filterSettingsSearchEntries(nestedSearchEntries, searchQuery).size
    }
    val searchFocusState = reduceSettingsSearchFocusState(searchQuery, searchMatchCount)

    SettingsRawConfigProvider(rawConfigState) {
    SettingsSearchProvider(searchQuery) {
    BoxWithConstraints(Modifier.pageReadableWidth()) {
        val direction = LocalLayoutDirection.current
        val availableWidth = maxWidth - listPadding.calculateStartPadding(direction) -
            listPadding.calculateEndPadding(direction)
        val useTwoColumns = LocalAdaptiveWindow.current.showTwoColumns && availableWidth >= 720.dp &&
            LocalDensity.current.fontScale <= 1.3f && !hasSearch
        val gridPadding = if (isWideScreen) {
            PaddingValues(
                start = listPadding.calculateStartPadding(direction),
                end = listPadding.calculateEndPadding(direction),
                bottom = listPadding.calculateBottomPadding(),
            )
        } else {
            listPadding
        }
        val gridModifier = if (isWideScreen) {
            Modifier.padding(top = listPadding.calculateTopPadding()).clipToBounds()
        } else {
            Modifier
        }
        val activeGridState = when {
            wideSearch -> searchGridState
            useTwoColumns -> wideGridState
            else -> gridState
        }
        val sections = SettingsPageSections().apply {
            settingsSection("settings_core") {
                SettingsCoreSection(
                    dnsSettingsSummary = dnsSummary,
                    snifferSettingsSummary = snifferSummary,
                    coreLogLevel = appState.coreLogLevel,
                    enableLocalDns = appState.enableLocalDns,
                    onOpenDnsSettings = { sheetState.openDnsSettings(appState) },
                    onOpenConnectionTest = { sheetState.openConnectionTestSettings(appState) },
                    onOpenAutoSwitch = openAutoSwitch,
                    onOpenSnifferSettings = { sheetState.openSnifferSettings(appState) },
                    onOpenApps = { navigator.push(Route.ProxyAppList) },
                    onOpenResourceManagement = { navigator.push(Route.ResourceManagement) },
                    onOpenOtherSettings = { sheetState.openOtherSettings(appState) },
                    onCoreLogLevelChange = { index ->
                        if (index != appState.coreLogLevel) {
                            val nextState = appState.copy(coreLogLevel = index)
                            updateAppState { state -> state.copy(coreLogLevel = index) }
                            scope.launch {
                                services.mihomoRuntime.patchLogLevel(nextState)
                                    .onFailure { error -> tipNotifier.showError(error, logLevelFailedMessage) }
                            }
                        }
                    },
                    onEnableLocalDnsChange = { enabled ->
                        updateAppState { state -> state.copy(enableLocalDns = enabled) }
                    },
                )
            }
            settingsSection("settings_run_mode") {
                SettingsAdvancedSection(
                    enableBroadcastControl = appState.enableBroadcastControl,
                    enableIpv6 = appState.enableIpv6,
                    enableIpv6Prefer = appState.enableIpv6Prefer,
                    runModeOptions = runModeOptions,
                    selectedRunModeIndex = selectedRunModeIndex,
                    overrideScriptSummary = overrideScriptSummary,
                    onOpenOverrideScripts = {
                        navigator.push(Route.MihomoOverrideScripts)
                    },
                    onEnableBroadcastControlChange = { enabled ->
                        updateAppState { state -> state.copy(enableBroadcastControl = enabled) }
                    },
                    onEnableIpv6Change = { enabled ->
                        updateAppState { state -> state.copy(enableIpv6 = enabled) }
                    },
                    onEnableIpv6PreferChange = { enabled ->
                        updateAppState { state -> state.copy(enableIpv6Prefer = enabled) }
                    },
                    onRunModeChange = { index ->
                        val targetRunMode = runModeItems.getOrNull(index)?.first ?: RunModeVpnService
                        if (targetRunMode != appState.runMode && !runModeSwitchInProgress) {
                            runModeSwitchInProgress = true
                            val stateSnapshot = appState
                            val switchJob = services.appScope.launch {
                                when (val result = switchRunModeUseCase.switchRunMode(stateSnapshot, targetRunMode)) {
                                    is SwitchRunModeResult.Success -> {
                                        updateAppState { state ->
                                            state.copy(
                                                runMode = result.runMode,
                                                proxyRunning = result.proxyRunning,
                                                enableRootBootScript = state.enableRootBootScript && result.runMode.isRootRunMode(),
                                            )
                                        }
                                    }

                                    is SwitchRunModeResult.RootUnavailable -> {
                                        updateAppState { state -> state.copy(proxyRunning = result.proxyRunning) }
                                        tipNotifier.show(rootRequiredMessage)
                                    }

                                    is SwitchRunModeResult.StopFailed -> {
                                        tipNotifier.showError(result.error, serviceStoppedMessage)
                                    }

                                    is SwitchRunModeResult.CapabilityCheckFailed -> {
                                        tipNotifier.showError(result.error)
                                    }
                                }
                            }
                            scope.launch {
                                try {
                                    switchJob.join()
                                } finally {
                                    runModeSwitchInProgress = false
                                }
                            }
                        }
                    },
                )
            }
            settingsSection("settings_proxy") {
                SettingsProxyModeSections(
                    runMode = appState.runMode,
                    localProxySettingsSummary = localProxySettingsSummary,
                    enableTrafficStatsNotification = appState.enableTrafficStatsNotification,
                    enableVpnPrivateAddressBypass = appState.enableVpnPrivateAddressBypass,
                    enableVpnAppendHttpProxy = appState.enableVpnAppendHttpProxy,
                    enableVpnHevTun = appState.enableVpnHevTun,
                    enableAutoConnect = appState.enableAutoConnect,
                    tunSettingsSummary = tunSettingsSummary,
                    enableRootBootScript = appState.enableRootBootScript,
                    enableRootEbpfRules = appState.enableRootEbpfRules,
                    enableRootEbpfDirectCidrBypass = appState.enableRootEbpfDirectCidrBypass,
                    tunBypassRuleSetsSummary = appState.tunBypassRuleSetTags.joinToString().let { tags ->
                        if (tags.isEmpty()) {
                            stringResource(R.string.settings_tun_bypass_rule_sets_summary_none)
                        } else {
                            stringResource(R.string.settings_tun_bypass_rule_sets_summary_selected)
                                .formatTemplate("ruleSets" to tags)
                        }
                    },
                    onOpenTunBypassRuleSets = { sheetState.openTunBypassRuleSets(appState) },
                    enableIpv6 = appState.enableIpv6,
                    enableRootFakeIcmp = appState.enableRootFakeIcmp,
                    enableRootIpv6Disabler = appState.enableRootIpv6Disabler,
                    externalInterfacesSummary = externalInterfacesSummary,
                    ignoredInterfacesSummary = ignoredInterfacesSummary,
                    privateAddressCidrsSummary = privateAddressCidrsSummary,
                    onOpenLocalProxySettings = { sheetState.openLocalProxySettings(appState) },
                    onEnableTrafficStatsNotificationChange = { enabled ->
                        updateAppState { state -> state.copy(enableTrafficStatsNotification = enabled) }
                    },
                    onEnableVpnPrivateAddressBypassChange = { enabled ->
                        updateAppState { state -> state.copy(enableVpnPrivateAddressBypass = enabled) }
                    },
                    onEnableVpnAppendHttpProxyChange = { enabled ->
                        updateAppState { state -> state.copy(enableVpnAppendHttpProxy = enabled) }
                    },
                    onEnableVpnHevTunChange = { enabled ->
                        updateAppState { state -> state.copy(enableVpnHevTun = enabled) }
                    },
                    onEnableAutoConnectChange = { enabled ->
                        if (!enabled) {
                            updateAppState { state -> state.copy(enableAutoConnect = false) }
                        } else {
                            // A boot start cannot ask for the consent, so it is collected here.
                            scope.launch {
                                val consent = VpnService.prepare(context)
                                val granted = try {
                                    consent == null || services.requestVpnPermission(consent)
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Throwable) {
                                    tipNotifier.showError(error, vpnPermissionDeniedMessage)
                                    return@launch
                                }
                                if (granted) {
                                    updateAppState { state -> state.copy(enableAutoConnect = true) }
                                } else {
                                    tipNotifier.show(vpnPermissionDeniedMessage)
                                }
                            }
                        }
                    },
                    onOpenTunSettings = { sheetState.openTunSettings(appState) },
                    onEnableRootBootScriptChange = { enabled ->
                        if (!rootBootScriptSwitchInProgress) {
                            rootBootScriptSwitchInProgress = true
                            val stateSnapshot = appState
                            val bootScriptState = if (enabled) {
                                stateSnapshot.withResolvedDynamicLocalProxyPort()
                            } else {
                                stateSnapshot
                            }
                            val bootScriptJob = services.appScope.launch {
                                when (val result = rootBootScriptUseCase.setEnabled(bootScriptState, enabled)) {
                                    RootBootScriptResult.Success -> {
                                        updateAppState { state ->
                                            state.copy(
                                                enableRootBootScript = enabled,
                                                localProxyPort = bootScriptState.localProxyPort,
                                            )
                                        }
                                    }

                                    RootBootScriptResult.RootUnavailable -> {
                                        tipNotifier.show(rootRequiredMessage)
                                    }

                                    is RootBootScriptResult.Failed -> {
                                        tipNotifier.showError(result.error, rootBootScriptFailedMessage)
                                    }
                                }
                            }
                            scope.launch {
                                try {
                                    bootScriptJob.join()
                                } finally {
                                    rootBootScriptSwitchInProgress = false
                                }
                            }
                        }
                    },
                    onEnableRootEbpfRulesChange = { enabled ->
                        if (!enabled) {
                            updateAppState { state -> state.copy(enableRootEbpfRules = false) }
                            return@SettingsProxyModeSections
                        }
                        if (!rootEbpfSwitchInProgress) {
                            rootEbpfSwitchInProgress = true
                            val stateSnapshot = appState
                            val probeJob = services.appScope.launch {
                                when (rootEbpfProbeUseCase.probe(stateSnapshot)) {
                                    is RootEbpfProbeResult.Success -> {
                                        updateAppState { state -> state.copy(enableRootEbpfRules = true) }
                                    }

                                    RootEbpfProbeResult.RootUnavailable -> {
                                        tipNotifier.show(rootRequiredMessage)
                                    }
                                }
                            }
                            scope.launch {
                                try {
                                    probeJob.join()
                                } finally {
                                    rootEbpfSwitchInProgress = false
                                }
                            }
                        }
                    },
                    onEnableRootEbpfDirectCidrBypassChange = { enabled ->
                        updateAppState { state -> state.copy(enableRootEbpfDirectCidrBypass = enabled) }
                    },
                    onEnableRootFakeIcmpChange = { enabled ->
                        updateAppState { state -> state.copy(enableRootFakeIcmp = enabled) }
                    },
                    onEnableRootIpv6DisablerChange = { enabled ->
                        updateAppState { state -> state.copy(enableRootIpv6Disabler = enabled) }
                    },
                    onOpenExternalInterfaces = {
                        if (appState.runMode == RunModeTun) sheetState.openTunSharedNetwork(appState)
                        else sheetState.openExternalInterfaces(appState)
                    },
                    onOpenServiceControl = { sheetState.openServiceControl(appState) },
                    onOpenIgnoredInterfaces = { sheetState.openIgnoredInterfaces(appState) },
                    onOpenPrivateAddresses = { sheetState.openPrivateAddresses(appState) },
                )
            }
            settingsSection("settings_privacy") {
                SettingsPrivacySection(
                    hideRecentTasks = appState.hideRecentTasks,
                    onHideRecentTasksChange = { hidden -> updateAppState { it.copy(hideRecentTasks = hidden) } },
                    allowScreenshots = appState.allowScreenshots,
                    onAllowScreenshotsChange = { allowed -> updateAppState { it.copy(allowScreenshots = allowed) } },
                    hideLauncherIcon = appState.hideLauncherIcon,
                    onHideLauncherIconChange = { hidden -> updateAppState { it.copy(hideLauncherIcon = hidden) } },
                )
            }
            settingsSection("settings_app") {
                SettingsAppSection(
                    languageOptions = languageOptions,
                    languageMode = appState.languageMode,
                    colorModeOptions = colorModeOptions,
                    keyColorOptions = keyColorOptions,
                    chartStyleOptions = chartStyleOptions,
                    onLanguageModeChange = { index -> updateAppState { state -> state.copy(languageMode = index) } },
                    onOpenPersonalization = { sheetState.showPersonalizationSettings = true },
                )
            }
            settingsSection("settings_backup_restore") {
                SettingsBackupRestoreSection(
                    progressText = backupRestoreProgressText,
                    onBackupUserData = {
                        if (backupRestoreOperation == null) {
                            val stateSnapshot = appState
                            backupRestoreOperation = SettingsBackupRestoreOperation.Exporting
                            scope.launch {
                                try {
                                    if (appBackupUseCase.export(stateSnapshot)) {
                                        tipNotifier.show(backupExportedMessage)
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Throwable) {
                                    tipNotifier.showError(error, backupExportFailedMessage)
                                } finally {
                                    backupRestoreOperation = null
                                }
                            }
                        }
                    },
                    onRestoreUserData = {
                        if (backupRestoreOperation == null) {
                            backupRestoreOperation = SettingsBackupRestoreOperation.Reading
                            scope.launch {
                                try {
                                    appBackupUseCase.readRestorePreview()?.let { preview ->
                                        pendingRestorePreview = preview
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Throwable) {
                                    tipNotifier.showError(error, restoreReadFailedMessage)
                                } finally {
                                    backupRestoreOperation = null
                                }
                            }
                        }
                    },
                )
            }
            settingsSection("settings_logs") {
                SettingsLogsSection(
                    onOpenCoreLogs = { navigator.push(Route.CoreLogs) },
                    onOpenLogcatLogs = { navigator.push(Route.LogcatLogs) },
                )
            }
            settingsSection("settings_about") {
                SettingsAboutSection(
                    onOpenAbout = { navigator.push(Route.About) },
                    onOpenLicenses = { navigator.push(Route.License) },
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(1),
            state = activeGridState,
            modifier = gridModifier.pageScrollModifiers(topAppBarScrollBehavior),
            contentPadding = gridPadding,
        ) {
            if (searchQuery.isNotBlank()) {
                item(key = "settings_search_status", span = { GridItemSpan(maxLineSpan) }) {
                    SettingsSearchStatus(
                        state = searchFocusState,
                        modifier = if (isWideScreen) {
                            Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                        } else {
                            Modifier.fillMaxWidth().pageHorizontalPadding().padding(vertical = 8.dp)
                        },
                    )
                }
            }
            if (searchQuery.isNotBlank() && !rawConfigState.enabled) {
                item(key = "settings_nested_search_results", span = { GridItemSpan(maxLineSpan) }) {
                    SettingsNestedSearchResults(
                        query = searchQuery,
                        entries = nestedSearchEntries,
                    )
                }
            }
            sections.addTo(this, useTwoColumns)
        }
        SettingsBottomSheetsHost(
            appState = appState,
            sheetState = sheetState,
            showAutoSwitch = showAutoSwitch,
            tunStackOptions = tunStackOptions,
            colorModeOptions = colorModeOptions,
            keyColorOptions = keyColorOptions,
            chartStyleOptions = chartStyleOptions,
            updateAppState = updateAppState,
        )
        SettingsRestoreConfirmDialog(
            preview = pendingRestorePreview,
            busy = backupRestoreOperation == SettingsBackupRestoreOperation.Restoring,
            onDismissRequest = {
                if (backupRestoreOperation == null) pendingRestorePreview = null
            },
            onRestore = {
                val preview = pendingRestorePreview ?: return@SettingsRestoreConfirmDialog
                if (backupRestoreOperation != null) return@SettingsRestoreConfirmDialog
                val currentState = appState
                backupRestoreOperation = SettingsBackupRestoreOperation.Restoring
                scope.launch {
                    try {
                        when (
                            val result = backupRestoreExecutor.execute(
                                currentState = currentState,
                                preview = preview,
                            )
                        ) {
                            SettingsBackupRestoreResult.Success -> {
                                pendingRestorePreview = null
                                tipNotifier.show(restoreCompletedMessage)
                            }
                            is SettingsBackupRestoreResult.ProxyStopFailed -> {
                                tipNotifier.showError(result.error, restoreStopFailedMessage)
                            }
                            SettingsBackupRestoreResult.RootUnavailable -> {
                                tipNotifier.show(rootRequiredMessage)
                            }
                            is SettingsBackupRestoreResult.RootUninstallFailed -> {
                                tipNotifier.showError(result.error, restoreRootCleanupFailedMessage)
                            }
                            is SettingsBackupRestoreResult.StateReplaceFailed -> {
                                tipNotifier.showError(result.error, restoreFailedMessage)
                            }
                        }
                    } finally {
                        backupRestoreOperation = null
                    }
                }
            },
        )
    }
    }
    }
}

@Composable
private fun SettingsSearchStatus(
    state: SettingsSearchFocusState,
    modifier: Modifier = Modifier,
) {
    val summary = when (state.status) {
        SettingsSearchFocusStatus.Idle -> null
        SettingsSearchFocusStatus.Matches -> pluralStringResource(
            R.plurals.settings_search_match_count,
            state.matchCount,
            state.matchCount,
        )
        SettingsSearchFocusStatus.NoResults -> stringResource(R.string.settings_search_no_results)
    }
    AsteriskContentHeader(
        status = summary,
        modifier = modifier,
    ) {}
}
