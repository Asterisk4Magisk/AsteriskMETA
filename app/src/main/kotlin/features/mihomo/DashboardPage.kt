// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntSizeAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.graphics.ColorUtils
import app.AppServices
import app.LocalAppServices
import app.LocalAppStateStore
import app.LocalHomeServiceControl
import app.LocalMainDestinationState
import app.LocalNavigator
import app.LocalUpdateAppState
import app.R
import app.collectAppState
import app.modes.MainSwitchLocationHomeCard
import app.modes.MihomoModeDirect
import app.modes.MihomoModeGlobal
import app.modes.MihomoModeRule
import app.modes.NetworkActivityStyleLines
import app.modes.RunModeBpf2Socks
import app.modes.RunModeTproxy
import app.modes.RunModeTun
import app.modes.RunModeTun2Socks
import app.modes.isRootRunMode
import app.navigation.MainDestination
import engine.mihomo.MihomoBuiltInRuleTargets
import engine.mihomo.mihomoModeName
import engine.mihomo.raw.MihomoRawConfigParser
import engine.mihomo.runtime.MihomoDelayStatus
import engine.mihomo.runtime.MihomoDelayTarget
import engine.mihomo.runtime.MihomoProxiesState
import engine.mihomo.runtime.MihomoProxyNodeId
import engine.mihomo.runtime.MihomoRuntimeRepository
import engine.mihomo.runtime.MihomoRuntimeState
import engine.mihomo.runtime.MihomoTrafficSample
import engine.mihomo.runtime.MihomoTrafficState
import engine.mihomo.runtime.activeNodeId
import engine.mihomo.runtime.canStartProxyDelayTest
import engine.mihomo.runtime.delayTestingNodeIds
import engine.mihomo.selectedMihomoProfileOrNull
import features.home.HomeControllerState
import features.home.HomeMonitoringOverviewState
import features.home.HomeNetworkActivityState
import features.home.HomeNetworkRowKind
import features.home.HomeNetworkSampleLimit
import features.home.HomeServiceOperation
import features.home.HomeSubscriptionSummary
import features.home.HomeUnavailableValue
import features.home.buildHomeControllerRuntimeState
import features.home.buildHomeControllerState
import features.home.buildHomeModeChange
import features.home.buildHomeMonitoringOverviewState
import features.home.buildHomeNetworkActivityState
import features.home.buildHomeSubscriptionContent
import features.home.formatHomeRuntimeBytes
import features.home.formatHomeServiceUptime
import features.home.toHomeSubscriptionSummaryOrNull
import features.home.toMihomoModeOrNull
import features.mihomo.provider.MihomoProviderUsageItem
import features.mihomo.provider.MihomoProviderUsageKind
import features.mihomo.provider.MihomoProviderUsageLoadState
import features.mihomo.provider.resolveSharedMihomoProviderUsageState
import features.mihomo.provider.selectedMihomoProviderUsageLoadKeyOrNull
import features.monitoring.MonitoringIntent
import features.monitoring.ObserveMonitoring
import features.monitoring.formatMonitoringRate
import features.monitoring.resource.ProcessStatsSourceKind
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.charts.DottedWaveformDotRadius
import ui.charts.DottedWaveformRamp
import ui.charts.buildNetworkActivityLineBands
import ui.charts.buildNetworkActivityWaveform
import ui.charts.drawDottedWaveform
import ui.charts.drawSmoothAreaLine
import ui.components.AsteriskFocusSurface
import ui.components.AsteriskPageCard
import ui.components.AsteriskScaffold
import ui.components.AsteriskSegmentItem
import ui.components.AsteriskTopAppBar
import ui.layout.pageContentPaddingWithCutout
import ui.layout.pageListPadding
import ui.theme.AsteriskMotion
import ui.theme.FocusDensity
import utils.toReadableBytes
import utils.toReadableDateOrDash
import kotlin.time.Duration.Companion.milliseconds
import app.navigation.Route as AppRoute
import ui.icons.AsteriskIcons as Icons

private data class HomeTrafficPresentation(
    val traffic: MihomoTrafficState,
    val samples: List<MihomoTrafficSample>,
)

private fun AppServices.homeControllerRuntimeSnapshot() =
    buildHomeControllerRuntimeState(mihomoRuntime.state.value)

private fun AppServices.homeTrafficPresentationSnapshot(
    traffic: MihomoTrafficState = mihomoRuntime.state.value.traffic,
) = HomeTrafficPresentation(
    traffic = traffic,
    samples = mihomoRuntime.trafficHistorySnapshot(HomeNetworkSampleLimit),
)

private fun AppServices.homeMonitoringOverviewSnapshot() =
    buildHomeMonitoringOverviewState(monitoring.state.value)

@Composable
fun MihomoDashboardPage(
    padding: PaddingValues,
) {
    val appState by LocalAppStateStore.current.collectAppState()
    val updateAppState = LocalUpdateAppState.current
    val services = LocalAppServices.current
    val controllerRuntimeState by remember(services.mihomoRuntime) {
        services.mihomoRuntime.state
            .map(::buildHomeControllerRuntimeState)
            .distinctUntilChanged()
    }.collectAsState(initial = services.homeControllerRuntimeSnapshot())
    @OptIn(FlowPreview::class)
    val trafficPresentation by remember(services.mihomoRuntime) {
        services.mihomoRuntime.state
            .map { state -> state.traffic }
            .sample(HomeUiSampleIntervalMillis.milliseconds)
            .map { traffic -> services.homeTrafficPresentationSnapshot(traffic) }
            .distinctUntilChanged()
    }.collectAsState(initial = remember(services.mihomoRuntime) { services.homeTrafficPresentationSnapshot() })
    val monitoringOverviewState by remember(services.monitoring) {
        services.monitoring.state
            .map(::buildHomeMonitoringOverviewState)
            .distinctUntilChanged()
    }.collectAsState(initial = services.homeMonitoringOverviewSnapshot())
    val navigator = LocalNavigator.current
    val mainDestinationState = LocalMainDestinationState.current
    val listState = rememberLazyListState()
    ObserveMonitoring(MonitoringIntent.Home)
    val serviceControl = LocalHomeServiceControl.current
    val showServiceSwitch = appState.mainSwitchLocation == MainSwitchLocationHomeCard
    val operationInProgress = serviceControl.busy
    val selectedProfile = appState.selectedMihomoProfileOrNull()
    val keyedProviderUsageState by services.mihomoProviderUsage.state.collectAsState()
    val providerUsageLoadKey = appState.selectedMihomoProviderUsageLoadKeyOrNull()
    val providerUsageState = resolveSharedMihomoProviderUsageState(
        keyedState = keyedProviderUsageState,
        expectedKey = providerUsageLoadKey,
    )
    val providerUsagePending = providerUsageLoadKey != null &&
        keyedProviderUsageState.loadKey != providerUsageLoadKey
    val rawMihomoMode by produceState<Int?>(
        initialValue = null,
        key1 = selectedProfile?.id,
        key2 = selectedProfile?.contentSha256,
        key3 = selectedProfile?.disableOverrides,
    ) {
        value = if (selectedProfile?.disableOverrides == true && selectedProfile.hasContent) {
            withContext(Dispatchers.IO) {
                runCatching {
                    MihomoRawConfigParser.parse(
                        services.mihomoProfileContentStore.readBytes(selectedProfile),
                    ).snapshot?.mode?.value.toMihomoModeOrNull()
                }.getOrNull()
            }
        } else {
            null
        }
    }
    val controllerState = remember(appState, controllerRuntimeState, rawMihomoMode) {
        buildHomeControllerState(appState, controllerRuntimeState, rawMihomoMode)
    }
    val networkActivityState = remember(appState.proxyRunning, trafficPresentation) {
        buildHomeNetworkActivityState(
            appState = appState,
            traffic = trafficPresentation.traffic,
            networkSamples = trafficPresentation.samples,
        )
    }
    val latestAppState = rememberUpdatedState(appState)
    val latestControllerState = rememberUpdatedState(controllerState)

    val modeFailedMessage = stringResource(R.string.home_mode_change_failed)

    fun changeMode(mode: Int) {
        if (serviceControl.busy) return
        val stateSnapshot = latestAppState.value
        val modeChange = buildHomeModeChange(
            appState = stateSnapshot,
            currentMode = latestControllerState.value.mihomoMode,
            requestedMode = mode,
        ) ?: return
        val previousMode = stateSnapshot.mihomoMode
        if (modeChange.persistSelection) {
            updateAppState { state -> state.copy(mihomoMode = mode) }
        }
        if (modeChange.patchRuntime) {
            serviceControl.modeOperationInProgress = true
            services.appScope.launch {
                try {
                    services.mihomoRuntime.patchMode(
                        modeChange.runtimeAppState,
                        modeChange.runtimeAppState.mihomoModeName(),
                    )
                        .onFailure { error ->
                            if (modeChange.persistSelection) {
                                updateAppState { state ->
                                    if (state.mihomoMode == mode) state.copy(mihomoMode = previousMode) else state
                                }
                            }
                            services.tipNotifier.showError(error, modeFailedMessage)
                        }
                } finally {
                    serviceControl.modeOperationInProgress = false
                }
            }
        }
    }

    AsteriskScaffold(
        topBar = {
            AsteriskTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
            )
        },
    ) { innerPadding ->
        val contentPadding = pageContentPaddingWithCutout(innerPadding, padding)
        val listPadding = pageListPadding(contentPadding)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = listPadding,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item("overview") {
                HomeControllerCard(
                    controllerState = controllerState,
                    networkActivityState = networkActivityState,
                    chartStyle = appState.networkActivityStyle,
                    showServiceSwitch = showServiceSwitch,
                    operationInProgress = operationInProgress,
                    onModeSelected = ::changeMode,
                    onOpenConfiguration = { mainDestinationState?.select(MainDestination.Configurations) },
                    onOpenNode = { mainDestinationState?.select(MainDestination.Proxies) },
                )
            }
            item("monitoring") {
                // Equal row weights use the tallest card's intrinsic height for all four cards.
                Column(
                    modifier = HomeContentModifier.height(IntrinsicSize.Max),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MonitoringEntryCard(
                            title = stringResource(R.string.home_monitor_resource),
                            icon = Icons.Rounded.Memory,
                            onClick = { navigator.push(AppRoute.ResourceMonitor) },
                            modifier = Modifier.weight(1f),
                        ) {
                            TileInlineMetric(
                                label = stringResource(R.string.monitor_resource_card_cpu),
                                value = homeResourceCpuText(monitoringOverviewState),
                            )
                            Spacer(Modifier.height(6.dp))
                            TileInlineMetric(
                                label = stringResource(R.string.monitor_resource_card_memory),
                                value = homeResourceMemoryText(monitoringOverviewState),
                            )
                        }
                        MonitoringEntryCard(
                            title = stringResource(R.string.home_monitor_connections),
                            icon = Icons.Rounded.Lan,
                            onClick = { navigator.push(AppRoute.ConnectionsMonitor) },
                            modifier = Modifier.weight(1f),
                        ) {
                            TileInlineMetric(
                                label = stringResource(R.string.monitor_filter_direct),
                                value = monitoringOverviewState.directConnectionCount
                                    ?.takeIf { monitoringOverviewState.serviceRunning }?.toString() ?: HomeUnavailableValue,
                            )
                            Spacer(Modifier.height(6.dp))
                            TileInlineMetric(
                                label = stringResource(R.string.monitor_filter_proxy),
                                value = monitoringOverviewState.proxyConnectionCount
                                    ?.takeIf { monitoringOverviewState.serviceRunning }?.toString() ?: HomeUnavailableValue,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MonitoringEntryCard(
                            title = stringResource(R.string.home_monitor_traffic),
                            icon = Icons.Rounded.DataUsage,
                            onClick = { navigator.push(AppRoute.TrafficMonitor) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.home_traffic_today),
                                    modifier = Modifier.alignByBaseline(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = monitoringValueText(monitoringOverviewState.todayTrafficBytes.toReadableBytes()),
                                    modifier = Modifier.weight(1f).alignByBaseline(),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 22.sp,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    softWrap = false,
                                    autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 22.sp),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                TrafficMetric(
                                    label = stringResource(R.string.home_accumulated_upload),
                                    value = formatHomeRuntimeBytes(networkActivityState.accumulatedUploadBytes),
                                )
                                TrafficMetric(
                                    label = stringResource(R.string.home_accumulated_download),
                                    value = formatHomeRuntimeBytes(networkActivityState.accumulatedDownloadBytes),
                                )
                            }
                        }
                        MonitoringEntryCard(
                            title = stringResource(R.string.home_monitor_network),
                            icon = Icons.Rounded.Public,
                            onClick = { navigator.push(AppRoute.NetworkMonitor) },
                            modifier = Modifier.weight(1f),
                        ) {
                            val [ipv4, ipv6] = homeNetworkValues(monitoringOverviewState)
                            TileStackedMetric(label = stringResource(R.string.common_ipv4), value = ipv4)
                            Spacer(Modifier.height(2.dp))
                            TileStackedMetric(label = stringResource(R.string.common_ipv6), value = ipv6)
                        }
                    }
                }
            }
            item("subscription") {
                SubscriptionSummaryCard(
                    summary = controllerState.subscription,
                    providerUsageState = providerUsageState,
                    providerUsagePending = providerUsagePending,
                    onProviderUsageRetry = {
                        services.mihomoProviderUsage.refresh(appState)
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeControllerCard(
    controllerState: HomeControllerState,
    networkActivityState: HomeNetworkActivityState,
    chartStyle: Int,
    showServiceSwitch: Boolean,
    operationInProgress: Boolean,
    onModeSelected: (Int) -> Unit,
    onOpenConfiguration: () -> Unit,
    onOpenNode: () -> Unit,
) {
    val serviceEnabled = controllerState.serviceEnabled
    val uptime = rememberServiceUptimeText(serviceEnabled, controllerState.runMode)
    val serviceControl = LocalHomeServiceControl.current
    val operationLabelRes = serviceControl.inProgressLabelRes
        .takeUnless { !showServiceSwitch && serviceControl.operation == HomeServiceOperation.Applying }
    val serviceStatus = stringResource(
        operationLabelRes ?: if (serviceEnabled) R.string.home_service_enabled else R.string.home_service_disabled,
    )
    val headerToggle = if (showServiceSwitch) {
        val label = stringResource(
            operationLabelRes ?: if (serviceEnabled) R.string.home_service_stop else R.string.home_service_start,
        )
        Modifier
            .semantics { contentDescription = label }
            .toggleable(
                value = serviceEnabled,
                enabled = !serviceControl.busy,
                role = Role.Switch,
                onValueChange = { serviceControl.toggleService() },
            )
    } else {
        Modifier
    }
    val colors = MaterialTheme.colorScheme
    val bodyColor = lerp(colors.secondaryContainer, colors.surface, 0.55f)
    val colorAnimationSpec = AsteriskMotion.effects<Color>()
    val headerColor by animateColorAsState(
        targetValue = if (serviceEnabled) colors.primary else colors.error,
        animationSpec = colorAnimationSpec,
        label = "home-service-container-color",
    )
    val headerContent by animateColorAsState(
        targetValue = if (serviceEnabled) colors.onPrimary else colors.onError,
        animationSpec = colorAnimationSpec,
        label = "home-service-content-color",
    )
    val modeChipContainer by animateColorAsState(
        targetValue = if (serviceEnabled) colors.secondaryContainer else colors.onError,
        animationSpec = colorAnimationSpec,
        label = "home-service-mode-chip-container-color",
    )
    val modeChipContent by animateColorAsState(
        targetValue = if (serviceEnabled) colors.onSecondaryContainer else colors.error,
        animationSpec = colorAnimationSpec,
        label = "home-service-mode-chip-content-color",
    )
    HomeControllerSurface(color = bodyColor) {
        // Keep the selector anchored even when the uptime line is absent.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerColor)
                .then(headerToggle)
                .animateContentSize(animationSpec = AsteriskMotion.contentSize())
                .heightIn(min = 76.dp),
            contentAlignment = Alignment.Center,
        ) {
            AsteriskFocusSurface(
                title = serviceStatus,
                modifier = Modifier.fillMaxWidth(),
                density = FocusDensity.Large,
                summary = uptime,
                summaryStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                summaryContentDescription = uptime?.let { stringResource(R.string.home_service_uptime, it) },
                stateIcon = if (serviceEnabled) Icons.Rounded.VpnLock else Icons.Rounded.PublicOff,
                containerColor = Color.Transparent,
                contentColor = headerContent,
                primaryAction = {
                    if (showServiceSwitch) {
                        HomeServiceSwitch(
                            checked = serviceEnabled,
                            containerColor = headerColor,
                            contentColor = headerContent,
                        )
                    } else {
                        ServiceModeChip(
                            modeLabel = runModeLabel(controllerState.runMode),
                            containerColor = modeChipContainer,
                            contentColor = modeChipContent,
                        )
                    }
                },
                forcePrimaryActionStacked = shouldStackHomeServiceRuntimeSummary(),
            )
        }
        HomeModeBar(
            selectedMode = controllerState.mihomoMode,
            enabled = !controllerState.mihomoModeReadOnly && !operationInProgress,
            onModeSelected = onModeSelected,
            serviceEnabled = serviceEnabled,
        )
        AnimatedVisibility(
            visible = serviceEnabled,
            enter = AsteriskMotion.contentEnter(),
            exit = AsteriskMotion.contentExit(),
        ) {
            // The service clears its samples on stop. Keep the last frame only during the exit.
            var lastFrame by remember { mutableStateOf(networkActivityState) }
            if (serviceEnabled) SideEffect { lastFrame = networkActivityState }
            HomeWaveform(
                state = if (serviceEnabled) networkActivityState else lastFrame,
                chartStyle = chartStyle,
                containerColor = bodyColor,
            )
        }
        Spacer(Modifier.height(4.dp))
        HomeCurrentNodeRow(
            nodeName = controllerState.selectedNode,
            mihomoMode = controllerState.mihomoMode,
            serviceEnabled = serviceEnabled,
            onOpenProxies = onOpenNode,
        )
        HomeChinRow(
            icon = Icons.Rounded.Description,
            title = stringResource(R.string.home_current_profile),
            value = controllerState.profileName ?: stringResource(R.string.mihomo_dashboard_no_profile),
            onClick = onOpenConfiguration,
        )
    }
}

@Composable
private fun HomeControllerSurface(
    color: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier = HomeContentModifier, contentAlignment = Alignment.TopCenter) {
        // Measure the chart and the mode indicator at the same animated width.
        val cardSize by animateIntSizeAsState(
            targetValue = IntSize(constraints.maxWidth, 0),
            animationSpec = AsteriskMotion.contentSize(),
            label = "home-controller-width",
        )
        Surface(
            modifier = Modifier.width(with(LocalDensity.current) { cardSize.width.toDp() }),
            shape = RoundedCornerShape(HomeCardRadius),
            color = color,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(modifier = Modifier.padding(bottom = HomeRowInset), content = content)
        }
    }
}

@Composable
private fun HomeModeBar(
    selectedMode: Int,
    enabled: Boolean,
    onModeSelected: (Int) -> Unit,
    serviceEnabled: Boolean,
) {
    val options = listOf(
        AsteriskSegmentItem(MihomoModeRule, stringResource(R.string.mihomo_mode_rule)),
        AsteriskSegmentItem(MihomoModeGlobal, stringResource(R.string.mihomo_mode_global)),
        AsteriskSegmentItem(MihomoModeDirect, stringResource(R.string.mihomo_mode_direct)),
    )
    val selectedIndex = options.indexOfFirst { it.value == selectedMode }
    val colors = MaterialTheme.colorScheme
    val position by animateFloatAsState(
        targetValue = selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = AsteriskMotion.spatial(),
        label = "home-mode-position",
    )
    val attachment by animateFloatAsState(
        targetValue = if (serviceEnabled) 1f else 0f,
        animationSpec = AsteriskMotion.spatial(),
        label = "home-mode-attachment",
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.6f,
        animationSpec = AsteriskMotion.effects(),
        label = "home-mode-label-alpha",
    )

    val progress = attachment.coerceIn(0f, 1f)
    val sideInset = 9.dp * progress
    val rowHeight = HomeModeHeight - 3.dp * progress
    val pillWidth = lerp(HomeModePillWidth, 0.93f, progress)
    val pillHeight = HomeModePillHeight + 1.dp * progress

    @Composable
    fun Labels(modifier: Modifier, highlighted: Boolean) {
        val color = if (highlighted) colors.onPrimary else lerp(colors.onSurfaceVariant, colors.primary, progress)
        Row(
            modifier = modifier.padding(horizontal = sideInset).padding(bottom = HomeModeBarHeight - rowHeight),
        ) {
            options.forEach { option ->
                val selected = option.value == selectedMode
                val cell = Modifier.weight(1f).fillMaxHeight()
                    .wrapContentSize()
                    .minimumInteractiveComponentSize()
                    .fillMaxWidth(pillWidth)
                    .height(pillHeight)
                val target = if (highlighted) cell else cell.clip(CircleShape).selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = { onModeSelected(option.value) },
                )
                Box(modifier = target, contentAlignment = Alignment.Center) {
                    Text(
                        text = option.label,
                        modifier = Modifier.padding(horizontal = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = color.copy(alpha = labelAlpha),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp),
                    )
                }
            }
        }
    }

    Box(
        Modifier.fillMaxWidth().height(HomeModeBarHeight)
            .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)),
    ) {
        Labels(Modifier.matchParentSize().selectableGroup(), highlighted = false)
        if (selectedIndex < 0) return@Box
        // The same mask paints the blue surface and clips its text. Only the base row handles taps.
        Labels(
            modifier = Modifier
                .matchParentSize()
                .clearAndSetSemantics {}
                .drawWithCache {
                    val path = Path()
                    val slot = size.width / options.size
                    val inset = sideInset.toPx()
                    val innerSlot = (size.width - 2f * inset) / options.size
                    val spread = smoothStep((progress - 0.34f) / 0.66f)
                    val reveal = smoothStep((progress - 0.48f) / 0.52f)
                    onDrawWithContent {
                        val index = position.coerceIn(0f, options.lastIndex.toFloat())
                        val visualIndex = if (layoutDirection == LayoutDirection.Rtl) options.lastIndex - index else index
                        path.rewind()
                        path.fillType = PathFillType.EvenOdd
                        // Attach the stopped pill to the header, then extend it across all three modes.
                        if (spread == 1f) {
                            path.addRect(Rect(0f, 0f, size.width, size.height))
                        } else {
                            path.addModeShoulder(
                                left = lerp(visualIndex * slot, 0f, spread),
                                right = lerp((visualIndex + 1f) * slot, size.width, spread),
                                width = size.width,
                                height = lerp(HomeModeHeight.toPx(), size.height, spread),
                                attachment = (progress * 1.9f).coerceAtMost(1f),
                            )
                        }
                        // Cut the running selection out of the blue fill to reveal the card underneath.
                        if (reveal > 0f) {
                            val cx = inset + (visualIndex + 0.5f) * innerSlot
                            val cy = rowHeight.toPx() / 2f
                            val halfWidth = innerSlot * pillWidth * reveal / 2f
                            val radius = pillHeight.toPx() * reveal / 2f
                            path.addRoundRect(
                                RoundRect(
                                    rect = Rect(cx - halfWidth, cy - radius, cx + halfWidth, cy + radius),
                                    cornerRadius = CornerRadius(radius),
                                ),
                            )
                        }
                        drawPath(path, colors.primary)
                        clipPath(path) { this@onDrawWithContent.drawContent() }
                    }
                },
            highlighted = true,
        )
    }
}

private fun smoothStep(fraction: Float): Float {
    val t = fraction.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun Path.addModeShoulder(
    left: Float,
    right: Float,
    width: Float,
    height: Float,
    attachment: Float,
) {
    val bend = minOf(height * (26.dp / HomeModeHeight), (right - left) * 0.255f)
    if (bend <= 0f) return
    val mid = height / 2f
    val inset = (right - left) * (1f - HomeModePillWidth) / 2f * (1f - attachment)
    val radius = mid * lerp(HomeModePillHeight / HomeModeHeight, 1f, attachment)
    val top = mid - radius
    val bottom = mid + radius
    val start = left + inset
    val end = right - inset
    // A stopped service uses an inset capsule. Both shapes share the same center and tangents.
    fun shoulder(distance: Float): Float {
        return attachment * smoothStep(distance / (1.6f * bend))
    }
    val leftJoin = shoulder(left)
    val rightJoin = shoulder(width - right)
    val cap = radius * (1f - attachment)
    val topLeft = start + cap - bend * leftJoin
    val topRight = end - cap + bend * rightJoin
    val bottomLeft = start + lerp(radius, bend, leftJoin)
    val bottomRight = end - lerp(radius, bend, rightJoin)
    val circle = 0.552285f * radius
    val capControl = circle * (1f - attachment)
    val shoulderControl = bend * 0.78f
    val dx = bend * 0.15f
    val dy = radius * 0.47f
    moveTo(topLeft, top)
    cubicTo(
        topLeft - capControl + shoulderControl * leftJoin, top,
        start - dx * leftJoin, mid - lerp(circle, dy, leftJoin),
        start, mid,
    )
    cubicTo(
        start + dx * leftJoin, mid + lerp(circle, dy, leftJoin),
        bottomLeft - lerp(circle, shoulderControl, leftJoin), bottom,
        bottomLeft, bottom,
    )
    lineTo(bottomRight, bottom)
    cubicTo(
        bottomRight + lerp(circle, shoulderControl, rightJoin), bottom,
        end - dx * rightJoin, mid + lerp(circle, dy, rightJoin),
        end, mid,
    )
    cubicTo(
        end + dx * rightJoin, mid - lerp(circle, dy, rightJoin),
        topRight + capControl - shoulderControl * rightJoin, top,
        topRight, top,
    )
    close()
}

/** The slice of the runtime the current-node row reads; it changes only with the proxy snapshot or a test. */
private data class HomeNodeRuntime(
    val running: Boolean = false,
    val proxies: MihomoProxiesState = MihomoProxiesState(),
    val delayTestingTarget: MihomoDelayTarget? = null,
    val delayTestingPending: Set<MihomoProxyNodeId> = emptySet(),
)

private fun MihomoRuntimeRepository.homeNodeRuntimeSnapshot() = state.value.toHomeNodeRuntime()

private fun MihomoRuntimeState.toHomeNodeRuntime() = HomeNodeRuntime(
    running = running,
    proxies = proxies,
    delayTestingTarget = delayTestingTarget,
    delayTestingPending = delayTestingNodeIds,
)

/**
 * Current proxy: caption + name, no surface of its own, opening the proxy tab. Kept apart from the
 * hero so a proxy snapshot or a delay test recomposes only this row. The chip re-tests the node the
 * selection resolves to; Direct mode and the built-in outbounds have nothing to test.
 */
@Composable
private fun HomeCurrentNodeRow(
    nodeName: String?,
    mihomoMode: Int,
    serviceEnabled: Boolean,
    onOpenProxies: () -> Unit,
) {
    val services = LocalAppServices.current
    val mihomoRuntime = services.mihomoRuntime
    // The unsampled flow pushes a traffic sample every second; map it down first.
    val runtime by remember(mihomoRuntime) {
        mihomoRuntime.state
            .map { state -> state.toHomeNodeRuntime() }
            .distinctUntilChanged()
    }.collectAsState(initial = mihomoRuntime.homeNodeRuntimeSnapshot())
    val appState by LocalAppStateStore.current.collectAppState()
    val latestAppState = rememberUpdatedState(appState)
    val activeNode = remember(runtime.proxies) { runtime.proxies.activeNodeId() }
    val testableNode = activeNode?.takeIf { id ->
        serviceEnabled && runtime.running && mihomoMode != MihomoModeDirect &&
            !(id.providerName == null && id.name.uppercase() in MihomoBuiltInRuleTargets)
    }
    val title = if (mihomoMode == MihomoModeRule) {
        runtime.proxies.ruleTarget?.takeIf { target -> runtime.proxies.allGroups.any { it.name == target } }
            ?: stringResource(R.string.monitor_value_unknown)
    } else {
        stringResource(R.string.home_current_proxy)
    }
    val direct = mihomoMode == MihomoModeDirect || (nodeName == "DIRECT" && activeNode?.providerName == null)
    HomeChinRow(
        icon = Icons.Rounded.Dns,
        title = title,
        value = when {
            direct -> stringResource(R.string.mihomo_mode_direct)
            else -> nodeName ?: stringResource(R.string.home_no_proxy)
        },
        onClick = onOpenProxies,
    ) {
        if (testableNode != null) {
            val node = runtime.proxies.node(testableNode)
            val testing = when (val target = runtime.delayTestingTarget) {
                is MihomoDelayTarget.Node -> target.id == testableNode
                is MihomoDelayTarget.Provider -> target.name == testableNode.providerName
                null -> testableNode in runtime.delayTestingPending
            }
            NodeDelayChip(
                testing = testing,
                delay = node.delay,
                delayStatus = node.delayStatus,
                onClick = {
                    if (mihomoRuntime.state.value.canStartProxyDelayTest(testableNode)) {
                        services.appScope.launch {
                            mihomoRuntime.testProxyDelay(latestAppState.value, testableNode)
                        }
                    }
                },
            )
            Spacer(Modifier.width(6.dp))
        }
    }
}

@Composable
private fun HomeChinRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HomeRowInset)
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(HomeCardRadius - HomeRowInset))
            .clickable(onClick = onClick)
            .padding(horizontal = HomeCardContentPadding - HomeRowInset, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Latency readout for the active node: tap re-tests it. */
@Composable
private fun NodeDelayChip(
    testing: Boolean,
    delay: Int?,
    delayStatus: MihomoDelayStatus?,
    onClick: () -> Unit,
) {
    // Same reading as the proxy list, so both show one status for the node.
    val text = when {
        testing -> stringResource(R.string.mihomo_dashboard_network_detection_checking)
        delayStatus == MihomoDelayStatus.Timeout -> stringResource(R.string.common_timeout)
        delayStatus == MihomoDelayStatus.Failed -> stringResource(R.string.common_failed)
        delayStatus == null || delay == null -> stringResource(R.string.mihomo_proxies_delay_not_tested)
        else -> stringResource(R.string.monitor_milliseconds, delay)
    }
    val tint = if (testing) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        mihomoDelayTint(delay, delayStatus)
    }
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun HomeWaveform(
    state: HomeNetworkActivityState,
    chartStyle: Int,
    containerColor: Color,
) {
    val colors = MaterialTheme.colorScheme
    val download = colors.primary
    val upload = remember(colors, containerColor) {
        colors.tertiary.takeIf { ColorUtils.calculateContrast(it.toArgb(), containerColor.toArgb()) >= 3.0 }
            ?: colors.onSurfaceVariant
    }
    val samples = state.networkSamples
    // Curves share a scale. Dotted halves retain their independent scales.
    val lines = if (samples.isNotEmpty() && chartStyle == NetworkActivityStyleLines) remember(samples) {
        buildNetworkActivityLineBands(samples, HomeNetworkSampleLimit, download = { it.down }, upload = { it.up })
    } else null
    val dots = if (samples.isNotEmpty() && lines == null) remember(samples) {
        buildNetworkActivityWaveform(samples, HomeNetworkSampleLimit, download = { it.down }, upload = { it.up })
    } else null

    Column(Modifier.fillMaxWidth().padding(horizontal = HomeCardContentPadding)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp).heightIn(min = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NetworkSpeed(
                icon = Icons.Rounded.ArrowUpward,
                description = stringResource(R.string.monitor_connections_upload),
                speed = state.uploadBytesPerSecond,
                tint = upload,
                modifier = Modifier.weight(1f),
            )
            NetworkSpeed(
                icon = Icons.Rounded.ArrowDownward,
                description = stringResource(R.string.monitor_connections_download),
                speed = state.downloadBytesPerSecond,
                tint = download,
                modifier = Modifier.weight(1f).wrapContentWidth(Alignment.End),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp).height(76.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val chartModifier = Modifier.weight(1f).fillMaxHeight()
            val chartDescription = stringResource(R.string.home_network_activity)
            if (samples.isEmpty()) {
                Box(modifier = chartModifier, contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(
                            if (state.downloadBytesPerSecond == null) R.string.home_waiting_for_network_samples
                            else R.string.home_no_network_activity,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            } else if (lines != null) {
                Canvas(modifier = chartModifier, contentDescription = chartDescription) {
                    val strokeWidth = 2.dp.toPx()
                    drawSmoothAreaLine(lines.downloadEdge, download, strokeWidth)
                    drawSmoothAreaLine(lines.uploadEdge, upload, strokeWidth)
                }
            } else if (dots != null) {
                val downloadRamp = remember(containerColor, download) {
                    DottedWaveformRamp(lerp(containerColor, download, 0.55f), download)
                }
                val uploadRamp = remember(containerColor, upload) {
                    DottedWaveformRamp(lerp(containerColor, upload, 0.55f), upload)
                }
                Canvas(modifier = chartModifier, contentDescription = chartDescription) {
                    val radius = minOf(DottedWaveformDotRadius.toPx(), size.width / HomeNetworkSampleLimit * 0.34f)
                    val pitch = radius * 2.6f
                    drawDottedWaveform(
                        amplitudes = dots.download,
                        slotCount = HomeNetworkSampleLimit,
                        dotRadius = radius,
                        direction = -1f,
                        ramp = downloadRamp,
                        verticalDotPitch = pitch,
                    )
                    drawDottedWaveform(
                        amplitudes = dots.upload,
                        slotCount = HomeNetworkSampleLimit,
                        dotRadius = radius,
                        direction = 1f,
                        ramp = uploadRamp,
                        verticalDotPitch = pitch,
                    )
                }
            }

            val upperScale = lines?.scaleBytes ?: dots?.downloadScaleBytes ?: 0L
            val lowerScale = dots?.uploadScaleBytes ?: 0L
            if (upperScale > 0L || lowerScale > 0L) {
                // Keep the plot width stable as the scale changes, including a single idle half.
                Column(Modifier.width(64.dp).fillMaxHeight(), horizontalAlignment = Alignment.End) {
                    listOf(upperScale, lowerScale).forEach { scale ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                            if (scale > 0L) {
                                Text(
                                    text = formatMonitoringRate(scale),
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkSpeed(
    icon: ImageVector,
    description: String,
    speed: Long?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = monitoringValueText(formatMonitoringRate(speed), unitSize = 0.52.em, unitWeight = FontWeight.Medium),
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 25.sp),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SubscriptionSummaryCard(
    summary: HomeSubscriptionSummary?,
    providerUsageState: MihomoProviderUsageLoadState,
    providerUsagePending: Boolean,
    onProviderUsageRetry: () -> Unit,
) {
    val content = buildHomeSubscriptionContent(
        primary = summary,
        providers = providerUsageState,
        providersPending = providerUsagePending,
    )
    AsteriskPageCard(modifier = HomeContentModifier) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.home_subscription_summary),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (content.showEmpty) {
                Text(
                    text = stringResource(R.string.home_no_subscription),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (content.showPrimary) {
                requireNotNull(summary)
                SubscriptionUsage(summary)
            }
            if (content.showProviders) {
                if (content.showProviderDivider) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                HomeProviderUsageSummary(
                    state = providerUsageState,
                    providerItems = content.providerItems,
                    onRetry = onProviderUsageRetry,
                )
            }
        }
    }
}

@Composable
private fun HomeProviderUsageSummary(
    state: MihomoProviderUsageLoadState,
    providerItems: List<MihomoProviderUsageItem>,
    onRetry: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.mihomo_profile_provider_usage_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        when (state) {
            MihomoProviderUsageLoadState.Hidden -> Unit
            MihomoProviderUsageLoadState.Loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.mihomo_profile_provider_usage_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            MihomoProviderUsageLoadState.RequiresProxyRunning -> Text(
                text = stringResource(R.string.mihomo_profile_provider_usage_requires_proxy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            MihomoProviderUsageLoadState.Failed -> Surface(
                onClick = onRetry,
                color = Color.Transparent,
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.common_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.mihomo_profile_provider_usage_retry),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            is MihomoProviderUsageLoadState.Ready -> HomeProviderUsageReady(providerItems)
        }
    }
}

@Composable
private fun HomeProviderUsageReady(items: List<MihomoProviderUsageItem>) {
    if (items.isEmpty()) {
        Text(
            text = stringResource(R.string.mihomo_proxy_providers_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            HomeProviderUsageItemRow(item)
        }
    }
}

@Composable
private fun HomeProviderUsageItemRow(item: MihomoProviderUsageItem) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        when (item.kind) {
            MihomoProviderUsageKind.Metered -> {
                SubscriptionUsage(requireNotNull(item.toHomeSubscriptionSummaryOrNull()))
            }

            MihomoProviderUsageKind.Unlimited -> {
                Text(
                    text = stringResource(R.string.mihomo_provider_traffic_unlimited),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SubscriptionExpiry(item.expireAtSeconds)
            }

            MihomoProviderUsageKind.Missing -> ProviderUsageStatus(
                text = stringResource(R.string.mihomo_profile_provider_usage_missing),
            )

            MihomoProviderUsageKind.Unavailable -> ProviderUsageStatus(
                text = stringResource(R.string.common_unavailable),
                error = true,
            )
        }
    }
}

@Composable
private fun ProviderUsageStatus(
    text: String,
    error: Boolean = false,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SubscriptionUsage(summary: HomeSubscriptionSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SubscriptionMetric(
                stringResource(R.string.home_subscription_used),
                summary.usedBytes.toReadableBytes(),
            )
            SubscriptionMetric(
                stringResource(R.string.home_subscription_total),
                summary.totalBytes.toReadableBytes(),
            )
            SubscriptionMetric(
                stringResource(R.string.home_subscription_remaining),
                summary.remainingBytes.toReadableBytes(),
            )
        }
        SubscriptionExpiry(summary.expireAtSeconds)
    }
}

@Composable
private fun SubscriptionExpiry(expireAtSeconds: Long) {
    Text(
        text = stringResource(
            R.string.home_subscription_expiry,
            formatExpiry(expireAtSeconds),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SubscriptionMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun MonitoringEntryCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = modifier.heightIn(min = HomeMonitoringTileHeight),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            // Caption-sized title next to its glyph: the numbers below are what the tile is for.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

/** Label above its value, e.g. the two addresses on the network tile. */
@Composable
private fun TileStackedMetric(label: String, value: String) {
    Column(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "$label $value"
        },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Full-width rows share a trailing value edge and align text by its baseline. */
@Composable
private fun TileInlineMetric(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(
            text = label,
            modifier = Modifier.alignByBaseline(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = monitoringValueText(value),
            modifier = Modifier.weight(1f).alignByBaseline(),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 22.sp),
        )
    }
}

/** Keep the existing byte and CPU formatting, with quieter, smaller units. */
@Composable
private fun monitoringValueText(
    value: String,
    unitSize: TextUnit = 11.sp,
    unitWeight: FontWeight = FontWeight.Normal,
): AnnotatedString {
    val unitStart = value.indexOf(' ').takeIf { it >= 0 } ?: value.indexOf('%')
    return buildAnnotatedString {
        append(value)
        if (unitStart >= 0) {
            addStyle(
                SpanStyle(
                    fontSize = unitSize,
                    fontWeight = unitWeight,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                unitStart,
                value.length,
            )
        }
    }
}

@Composable
private fun TrafficMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "$label $value"
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f).alignByBaseline(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = monitoringValueText(value),
            modifier = Modifier.alignByBaseline(),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 12.sp),
        )
    }
}

@Composable
private fun runModeLabel(runMode: Int): String {
    return stringResource(
        when (runMode) {
            RunModeTproxy -> R.string.home_run_mode_tproxy
            RunModeTun -> R.string.home_run_mode_tun
            RunModeTun2Socks -> R.string.home_run_mode_tun2socks
            RunModeBpf2Socks -> R.string.home_run_mode_bpf2socks
            else -> R.string.settings_run_mode_vpn_service
        },
    )
}

@Composable
private fun homeResourceCpuText(monitoringState: HomeMonitoringOverviewState): String {
    if (!monitoringState.serviceRunning) return stringResource(R.string.home_value_unavailable)
    return monitoringState.resourceCpuPercent
        ?.let { value -> "%.1f%%".format(value) }
        ?: stringResource(R.string.home_value_unavailable)
}

@Composable
private fun homeResourceMemoryText(monitoringState: HomeMonitoringOverviewState): String {
    if (!monitoringState.serviceRunning) return stringResource(R.string.home_value_unavailable)
    return monitoringState.resourceMemoryBytes
        ?.toReadableBytes()
        ?: stringResource(R.string.home_value_unavailable)
}

@Composable
private fun homeNetworkValues(homeState: HomeMonitoringOverviewState): Pair<String, String> {
    val unavailable = stringResource(R.string.home_value_unavailable)
    val ipv4 = homeState.networkRows
        .firstOrNull { row -> row.kind == HomeNetworkRowKind.Ipv4 }
        ?.value ?: unavailable
    val ipv6 = homeState.networkRows
        .firstOrNull { row -> row.kind == HomeNetworkRowKind.Ipv6 }
        ?.value ?: unavailable
    return ipv4 to ipv6
}

private fun formatExpiry(expireAtSeconds: Long): String {
    if (expireAtSeconds <= 0L) return HomeUnavailableValue
    return (expireAtSeconds * 1_000L).toReadableDateOrDash()
}

private const val HomeUiSampleIntervalMillis = 1_000L

private val HomeMonitoringTileHeight = 126.dp

private val HomeContentModifier = Modifier
    .widthIn(max = 1120.dp)
    .fillMaxWidth()

private val HomeCardContentPadding = 22.dp
private val HomeCardRadius = 26.dp
private val HomeRowInset = 6.dp
private val HomeModeHeight = 51.dp
private val HomeModeBarHeight = 57.dp
private val HomeModePillHeight = 39.dp
private const val HomeModePillWidth = 0.81f

@Composable
private fun shouldStackHomeServiceRuntimeSummary(): Boolean = with(LocalDensity.current) {
    LocalWindowInfo.current.containerSize.width.toDp() < 220.dp + 100.sp.toDp()
}

@Composable
private fun rememberServiceUptimeText(serviceEnabled: Boolean, runMode: Int): String? {
    val services = LocalAppServices.current
    val uptimeMillis by produceState<Long?>(null, serviceEnabled, runMode) {
        value = null
        if (!serviceEnabled) return@produceState
        val expectedSource = if (runMode.isRootRunMode()) {
            ProcessStatsSourceKind.CoreProcess
        } else {
            ProcessStatsSourceKind.VpnProcess
        }
        services.monitoring.state.first { state ->
            state.resource.source == expectedSource && state.resource.uptimeMillis != null
        }
        while (true) {
            val resource = services.monitoring.state.value.resource
            value = resource.uptimeMillis
                .takeIf { resource.source == expectedSource }
                ?.let { it + (SystemClock.elapsedRealtime() - resource.uptimeMeasuredAtElapsedMillis).coerceAtLeast(0L) }
            delay(1_000L.milliseconds)
        }
    }
    if (!serviceEnabled) return null
    return formatHomeServiceUptime(uptimeMillis)
}

@Composable
private fun HomeServiceSwitch(
    checked: Boolean,
    containerColor: Color,
    contentColor: Color,
) {
    val control = LocalHomeServiceControl.current
    val checkedTrackColor = MaterialTheme.colorScheme.secondaryContainer

    Switch(
        checked = checked,
        onCheckedChange = null,
        modifier = Modifier.minimumInteractiveComponentSize(),
        enabled = !control.busy,
        thumbContent = {
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                if (control.serviceOperationInProgress) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = LocalContentColor.current,
                        strokeWidth = 2.dp,
                    )
                } else if (checked) {
                    Icon(imageVector = Icons.Rounded.Check, contentDescription = null)
                }
            }
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = containerColor,
            checkedTrackColor = checkedTrackColor,
            checkedIconColor = contentColor,
            uncheckedThumbColor = contentColor,
            uncheckedTrackColor = Color.Transparent,
            uncheckedBorderColor = contentColor,
            disabledCheckedThumbColor = containerColor,
            disabledCheckedTrackColor = checkedTrackColor,
            disabledCheckedIconColor = contentColor,
            disabledUncheckedThumbColor = contentColor,
            disabledUncheckedTrackColor = Color.Transparent,
            disabledUncheckedBorderColor = contentColor,
            disabledUncheckedIconColor = containerColor,
        ),
    )
}

@Composable
private fun ServiceModeChip(
    modeLabel: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = modeLabel,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}
