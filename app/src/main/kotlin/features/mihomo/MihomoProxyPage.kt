// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo

import ui.components.AsteriskOverflowMenuButton
import ui.components.AsteriskSearchTopAppBar
import ui.components.AsteriskTopBarControls
import ui.components.AsteriskDropdownMenuItem
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import ui.icons.AsteriskIcons as Icons
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import ui.components.AsteriskScaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.AppState
import app.LocalAppServices
import app.LocalAppStateStore
import app.LocalIsWideScreen
import app.LocalMainDestinationState
import app.LocalNavigator
import app.LocalUpdateAppState
import app.MihomoOverrideScriptState
import app.R
import app.collectAppState
import app.modes.MihomoProxyGroupLayoutExpandable
import app.modes.MihomoProxyGroupLayoutTabs
import app.modes.MihomoProxyLayoutAuto
import app.modes.MihomoProxyLayoutDouble
import app.modes.MihomoProxyLayoutMultiple
import app.modes.MihomoProxyLayoutSingle
import app.modes.MihomoProxySortDefault
import app.modes.MihomoProxySortDelay
import app.modes.MihomoProxySortName
import ui.components.AsteriskCheckbox
import ui.components.AsteriskExpansionIndicator
import ui.components.AsteriskExpressiveCard
import ui.components.AsteriskFilterChip
import ui.components.AsteriskInfoChip
import ui.components.AsteriskModalBottomSheet
import ui.components.sheetBottomInsetPadding
import ui.components.AsteriskPageCard
import ui.components.AsteriskSelectionCard
import ui.components.AsteriskTonalButton
import ui.components.asteriskLongPressOnly
import app.navigation.Route
import app.navigation.MainDestination
import engine.mihomo.MihomoProfileFactory
import engine.mihomo.MihomoProviderMetadataCache
import engine.mihomo.hasUsableMihomoProfile
import engine.mihomo.selectedMihomoProfileOrNull
import utils.sha256Hex
import engine.mihomo.runtime.MihomoProxiesState
import engine.mihomo.runtime.MihomoDelayProgress
import engine.mihomo.runtime.MihomoDelayTarget
import engine.mihomo.runtime.MihomoDelayStatus
import engine.mihomo.runtime.MihomoProxyGroup
import engine.mihomo.runtime.MihomoProxyNode
import engine.mihomo.runtime.MihomoProxyNodeId
import engine.mihomo.runtime.MihomoRuntimeState
import engine.mihomo.runtime.MihomoRuntimeRepository
import engine.mihomo.runtime.canStartUserDelayTest
import engine.mihomo.runtime.canStartSharedProxyDelayTest
import engine.mihomo.runtime.canShareProxyDelay
import engine.mihomo.runtime.delayTestingNodeIds
import engine.mihomo.runtime.individualDelayTests
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import ui.feedback.AndroidToastTipNotifier
import ui.layout.LocalAdaptiveWindow
import ui.layout.pageContentPaddingWithCutout
import ui.layout.pageListPadding
import ui.theme.AsteriskMotion

private data class MihomoProxyLocateRequest(
    val id: Long,
    val groupName: String,
    val pulseOnArrival: Boolean = false,
    val initialSearchQuery: String = "",
)

private data class MihomoProxyPulseHighlight(
    val id: Long,
    val groupName: String,
    val nodeName: String? = null,
)

private data class MihomoProxyPageRuntimeState(
    val proxies: MihomoProxiesState,
    val delayTestingTarget: MihomoDelayTarget?,
    val delayTestingPending: Set<MihomoProxyNodeId>,
    val groupDelayTesting: Map<String, MihomoDelayProgress>,
    val groupDelayTestAllowed: Boolean,
    val exclusiveGroupDelayTesting: Boolean,
    val anyGroupDelayTesting: Boolean,
    val userDelayTestAllowed: Boolean,
    val sharedProxyDelayTestAllowed: Boolean,
    val nodeDelayTesting: Set<MihomoProxyNodeId>,
    val lastError: String,
)

private fun MihomoRuntimeState.toProxyPageRuntimeState() = MihomoProxyPageRuntimeState(
    proxies = proxies,
    delayTestingTarget = delayTestingTarget,
    delayTestingPending = delayTestingNodeIds,
    groupDelayTesting = groupDelayTesting,
    groupDelayTestAllowed = canStartSharedProxyDelayTest,
    exclusiveGroupDelayTesting = groupDelayTesting.values.any(MihomoDelayProgress::exclusive),
    anyGroupDelayTesting = groupDelayTesting.isNotEmpty(),
    userDelayTestAllowed = canStartUserDelayTest,
    sharedProxyDelayTestAllowed = canStartSharedProxyDelayTest,
    nodeDelayTesting = nodeDelayTesting,
    lastError = lastError,
)

private data class MihomoProviderDetectionSignature(
    val profileId: Int,
    val contentSha256: String,
    val contentPath: String,
    val contentSizeBytes: Long,
    val disableOverrides: Boolean,
    val overrideScripts: List<MihomoOverrideScriptState>,
    val runMode: Int,
    val mihomoMode: Int,
)

@Composable
fun MihomoProxyPage(
    padding: PaddingValues,
) {
    val isWideScreen = LocalIsWideScreen.current
    val appState by LocalAppStateStore.current.collectAppState()
    val updateAppState = LocalUpdateAppState.current
    val navigator = LocalNavigator.current
    val mainDestinationState = LocalMainDestinationState.current
    val services = LocalAppServices.current
    MihomoProxyContent(
        padding = padding,
        appState = appState,
        updateAppState = updateAppState,
        runtime = services.mihomoRuntime,
        appScope = services.appScope,
        tipNotifier = services.tipNotifier,
        isWideScreen = isWideScreen,
        onOpenProviders = { navigator.push(Route.MihomoProviderManagement) },
        onOpenConfigurations = {
            mainDestinationState?.select(MainDestination.Configurations)
                ?: navigator.push(Route.MihomoProfileList)
        },
    )
}

@Composable
internal fun MihomoProxyContent(
    padding: PaddingValues,
    appState: AppState,
    updateAppState: ((AppState) -> AppState) -> Unit,
    runtime: MihomoRuntimeRepository,
    appScope: CoroutineScope,
    tipNotifier: AndroidToastTipNotifier,
    isWideScreen: Boolean,
    onOpenProviders: (() -> Unit)?,
    onOpenConfigurations: () -> Unit,
    topBarHeader: @Composable () -> Unit = {},
    navigationIcon: @Composable () -> Unit = {},
    extraActions: @Composable () -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.background,
) {
    val appContext = LocalContext.current.applicationContext
    val initialRuntimeState = remember(runtime) { runtime.state.value.toProxyPageRuntimeState() }
    val runtimeState by remember(runtime) {
        runtime.state
            .map(MihomoRuntimeState::toProxyPageRuntimeState)
            .distinctUntilChanged()
    }.collectAsState(initial = initialRuntimeState)
    val scope = rememberCoroutineScope()
    val runtimeUnavailableMessage = stringResource(R.string.mihomo_proxies_runtime_unavailable)
    val selectFailedMessage = stringResource(R.string.mihomo_proxies_select_failed)
    val closeConnectionsFailedMessage = stringResource(R.string.mihomo_proxies_interrupt_connections_failed)
    val delayFailedMessage = stringResource(R.string.mihomo_proxies_delay_failed)

    val hasProfiles = appState.mihomoProfiles.isNotEmpty()
    val hasUsableProfile = appState.hasUsableMihomoProfile()
    val selectedProfile = appState.selectedMihomoProfileOrNull()
    var pageRefreshInProgress by remember { mutableStateOf(false) }
    val pageRefreshOwnership = remember { MihomoProxyPageRefreshOwnership() }
    LaunchedEffect(
        runtime,
        hasUsableProfile,
        appState.selectedMihomoProfileId,
        selectedProfile?.contentSha256,
        selectedProfile?.contentPath,
        selectedProfile?.contentSizeBytes,
        selectedProfile?.disableOverrides,
        appState.proxyRunning,
        appState.runMode,
        appState.mihomoMode,
    ) {
        val refreshId = pageRefreshOwnership.beginRefresh()
        if (hasUsableProfile) {
            pageRefreshInProgress = true
            try {
                runtime.refreshProxies(appState)
            } finally {
                if (pageRefreshOwnership.isCurrent(refreshId)) {
                    pageRefreshInProgress = false
                }
            }
        } else {
            pageRefreshInProgress = false
        }
    }
    var hasProviders by remember { mutableStateOf(false) }
    val providerDetectionSignature = remember(
        appState.selectedMihomoProfileId,
        selectedProfile?.contentSha256,
        selectedProfile?.disableOverrides,
        appState.mihomoOverrideScripts,
        appState.runMode,
        appState.mihomoMode,
    ) {
        MihomoProviderDetectionSignature(
            profileId = appState.selectedMihomoProfileId,
            contentSha256 = selectedProfile?.contentSha256.orEmpty(),
            contentPath = selectedProfile?.contentPath.orEmpty(),
            contentSizeBytes = selectedProfile?.contentSizeBytes ?: 0L,
            disableOverrides = selectedProfile?.disableOverrides ?: false,
            overrideScripts = appState.mihomoOverrideScripts,
            runMode = appState.runMode,
            mihomoMode = appState.mihomoMode,
        )
    }
    LaunchedEffect(hasUsableProfile, providerDetectionSignature, onOpenProviders != null) {
        hasProviders = onOpenProviders != null && hasUsableProfile && withContext(Dispatchers.IO) {
            runCatching {
                val runtimeProfile = MihomoProfileFactory.buildProfile(appContext, appState)
                MihomoProviderMetadataCache.hasProviders(
                    key = "runtime:${runtimeProfile.sha256Hex()}",
                ) {
                    runtimeProfile
                }
            }.getOrDefault(false)
        }
    }
    val runtimeProxies = runtimeState.proxies
    val runtimeHasProxySnapshot = runtimeProxies.groups.isNotEmpty()
    val loadingPresentation = resolveMihomoProxyLoadingPresentation(
        pageRefreshInProgress = pageRefreshInProgress,
        hasProxySnapshot = runtimeHasProxySnapshot,
    )
    val proxies = when {
        !hasProfiles -> MihomoProxiesState()
        else -> runtimeProxies
    }
    val visibleGroups = remember(proxies.groups, appState.mihomoProxyExcludeNotSelectable) {
        if (appState.mihomoProxyExcludeNotSelectable) {
            proxies.groups.filter(::isMihomoProxyGroupSelectable)
        } else {
            proxies.groups
        }
    }
    val visibleProxies = remember(proxies, visibleGroups) {
        if (visibleGroups === proxies.groups) proxies else proxies.copy(groups = visibleGroups)
    }
    val visibleGroupStructure = remember(visibleGroups) {
        visibleGroups.map { group -> group.name to group.all }
    }
    val runtimeAvailable = hasUsableProfile && runtimeHasProxySnapshot
    val visibleGroupsByName = remember(visibleGroups) {
        visibleGroups.associateBy(MihomoProxyGroup::name)
    }
    val groupNames = remember(visibleGroups) {
        visibleGroups.map(MihomoProxyGroup::name)
    }
    val jumpToGroupLabel = stringResource(R.string.mihomo_proxies_jump_to_group)
    var selectedGroupName by rememberSaveable { mutableStateOf(groupNames.firstOrNull().orEmpty()) }
    val resolvedSelectedGroupName = selectedGroupName.takeIf { groupName -> groupName in groupNames }
        ?: groupNames.firstOrNull().orEmpty()
    val testingTarget = runtimeState.delayTestingTarget
    val allTestingPending = runtimeState.delayTestingPending
    val anyDelayTesting = testingTarget != null || runtimeState.groupDelayTesting.isNotEmpty() ||
        runtimeState.nodeDelayTesting.isNotEmpty()
    var delaySortSnapshot by remember(appState.selectedMihomoProfileId) {
        mutableStateOf<MihomoProxiesState?>(null)
    }
    val latestProxies = rememberUpdatedState(proxies)
    val delaySortEnabled = appState.mihomoProxySort == MihomoProxySortDelay
    val refreshDelaySort = anyDelayTesting && delaySortEnabled
    LaunchedEffect(refreshDelaySort, appState.selectedMihomoProfileId) {
        if (!refreshDelaySort) {
            delaySortSnapshot = null
            return@LaunchedEffect
        }
        delaySortSnapshot = latestProxies.value
        while (true) {
            delay(MihomoDelaySortRefreshMillis)
            delaySortSnapshot = latestProxies.value
        }
    }
    val sortProxies = if (refreshDelaySort) delaySortSnapshot ?: proxies else proxies
    val visibleSortProxies = remember(sortProxies, appState.mihomoProxyExcludeNotSelectable) {
        filterMihomoProxyGroups(sortProxies, excludeNotSelectable = appState.mihomoProxyExcludeNotSelectable)
    }
    val sortOrderKey: Any = if (delaySortEnabled) visibleSortProxies else Unit
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val latestSearchQuery = rememberUpdatedState(searchQuery)
    val latestVisibleProxies = rememberUpdatedState(visibleProxies)
    val latestVisibleGroupsByName = rememberUpdatedState(visibleGroupsByName)
    val selectedGroup = visibleProxies.groups.firstOrNull { group -> group.name == resolvedSelectedGroupName }
    val groupLayout = if (appState.mihomoProxyGroupLayout == MihomoProxyGroupLayoutExpandable) {
        MihomoProxyGroupLayoutExpandable
    } else {
        MihomoProxyGroupLayoutTabs
    }
    val window = LocalAdaptiveWindow.current
    val topBarGroup = selectedGroup?.takeIf {
        groupLayout == MihomoProxyGroupLayoutTabs && window.hasSeparatingFold && window.height < 480.dp
    }
    val proxyLayout = resolveMihomoProxyLayout(appState.mihomoProxyLayout, isWideScreen)
    val columns = resolveMihomoProxyColumns(proxyLayout)
    val nodeLayout = remember(columns) { ProxyNodeLayout(columns) }
    var pendingSelections by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val latestPendingSelections = rememberUpdatedState(pendingSelections)
    val selectionRequests = remember { mutableMapOf<String, Any>() }
    var locateRequestSequence by remember { mutableLongStateOf(0L) }
    var pendingLocateRequest by remember { mutableStateOf<MihomoProxyLocateRequest?>(null) }
    var pulseHighlight by remember { mutableStateOf<MihomoProxyPulseHighlight?>(null) }
    var searchResetTrigger by remember { mutableIntStateOf(0) }
    var expandedGroupNames by rememberSaveable(appState.selectedMihomoProfileId) {
        mutableStateOf<Set<String>>(emptySet())
    }
    val keyword = searchQuery.trim()
    // Keep member lists live while insulating list sorting from ~100 ms delay-only batches.
    val visibleSearchMetadataKey: Any = if (keyword.isEmpty()) {
        Unit
    } else {
        remember(visibleProxies.nodes) {
            visibleProxies.nodes.associate { node -> node.id to node.type }
        }
    }
    var searchCollapsedGroupNames by remember(appState.selectedMihomoProfileId, keyword) {
        mutableStateOf<Set<String>>(emptySet())
    }
    val resolvedSelectedGroupIndex = groupNames.indexOf(resolvedSelectedGroupName).coerceAtLeast(0)
    val groupPagerState = key(groupNames, groupLayout) {
        rememberPagerState(
            initialPage = resolvedSelectedGroupIndex,
            pageCount = { groupNames.size.coerceAtLeast(1) },
        )
    }

    LaunchedEffect(resolvedSelectedGroupName, runtime) {
        runtime.focusDelayTestGroup(resolvedSelectedGroupName.takeIf(String::isNotBlank))
    }

    LaunchedEffect(appState.selectedMihomoProfileId, groupLayout) {
        pendingLocateRequest = null
        pulseHighlight = null
    }

    LaunchedEffect(pulseHighlight?.id) {
        val active = pulseHighlight ?: return@LaunchedEffect
        delay(MihomoProxyPulseHighlightTotalDurationMillis)
        if (pulseHighlight?.id == active.id) {
            pulseHighlight = null
        }
    }

    LaunchedEffect(groupNames) {
        pendingSelections = pendingSelections.filterKeys { groupName -> groupName in groupNames }
        expandedGroupNames = expandedGroupNames.filter { groupName -> groupName in groupNames }.toSet()
        if (pendingLocateRequest != null && pendingLocateRequest?.groupName !in groupNames) {
            pendingLocateRequest = null
        }
        if (selectedGroupName !in groupNames) {
            selectedGroupName = groupNames.firstOrNull().orEmpty()
        }
        val lastIndex = groupNames.lastIndex
        if (groupLayout == MihomoProxyGroupLayoutTabs && lastIndex >= 0 && groupPagerState.currentPage > lastIndex) {
            groupPagerState.scrollToPage(lastIndex)
        }
    }

    val pagerSpatialMotion = AsteriskMotion.spatial<Float>()
    LaunchedEffect(resolvedSelectedGroupName, groupNames, groupLayout) {
        if (groupLayout != MihomoProxyGroupLayoutTabs) return@LaunchedEffect
        val selectedIndex = groupNames.indexOf(resolvedSelectedGroupName)
        if (
            selectedIndex >= 0 &&
            !groupPagerState.isScrollInProgress &&
            groupPagerState.currentPage != selectedIndex
        ) {
            groupPagerState.animateScrollToPage(
                page = selectedIndex,
                animationSpec = pagerSpatialMotion,
            )
        }
    }

    LaunchedEffect(groupPagerState, groupNames) {
        if (groupLayout != MihomoProxyGroupLayoutTabs) return@LaunchedEffect
        snapshotFlow { groupPagerState.targetPage }
            .collect { page ->
                groupNames.getOrNull(page)?.let { groupName ->
                    if (selectedGroupName != groupName) {
                        selectedGroupName = groupName
                    }
                }
            }
    }

    fun requireRuntime(): Boolean {
        if (!runtimeAvailable) {
            val message = runtimeState.lastError.takeIf(String::isNotBlank)
                ?.let { error -> "$runtimeUnavailableMessage: $error" }
                ?: runtimeUnavailableMessage
            scope.launch { tipNotifier.show(message) }
            return false
        }
        return true
    }

    fun selectProxy(group: MihomoProxyGroup, node: MihomoProxyNode) {
        if (!isMihomoProxyGroupSelectable(group)) return
        if (!requireRuntime()) return
        val pendingProxyName = pendingSelections[group.name]
        if (pendingProxyName == node.name || (pendingProxyName == null && group.now == node.name)) return
        pendingSelections = pendingSelections + (group.name to node.name)
        val request = Any()
        selectionRequests[group.name] = request
        // Finish the DNS transaction even if this page leaves composition.
        appScope.launch(Dispatchers.Main.immediate) {
            runtime.selectProxy(appState, group.name, node.name)
                .onSuccess {
                    if (selectionRequests[group.name] === request) {
                        pendingSelections = pendingSelections - group.name
                        selectionRequests.remove(group.name)
                    }
                    if (appState.mihomoProxyInterruptConnections && appState.proxyRunning) {
                        // Selection has already been applied locally; connection cleanup must not
                        // delay its feedback or participate in delay-test/sort orchestration.
                        appScope.launch(Dispatchers.Main.immediate) {
                            runtime.closeConnectionsForGroup(appState, group.name)
                                .onFailure { error ->
                                    tipNotifier.showError(error, closeConnectionsFailedMessage)
                                }
                        }
                    }
                }
                .onFailure { error ->
                    if (selectionRequests[group.name] === request) {
                        pendingSelections = pendingSelections - group.name
                        selectionRequests.remove(group.name)
                    }
                    tipNotifier.showError(error, selectFailedMessage)
                }
        }
    }

    fun canTestProxy(node: MihomoProxyNode): Boolean = if (proxies.canShareProxyDelay(node.id)) {
        runtimeState.sharedProxyDelayTestAllowed
    } else {
        runtimeState.userDelayTestAllowed
    }

    fun testProxy(node: MihomoProxyNode) {
        if (!requireRuntime() || !canTestProxy(node) || node.id in runtimeState.nodeDelayTesting) return
        scope.launch {
            runtime.testProxyDelay(appState, node.id)
                .onFailure { error -> tipNotifier.showError(error, delayFailedMessage) }
        }
    }

    fun canStartGroupTest(group: MihomoProxyGroup): Boolean {
        val exclusive = proxies.individualDelayTests(group.name) == null
        return runtimeState.groupDelayTestAllowed &&
            group.name !in runtimeState.groupDelayTesting &&
            !runtimeState.exclusiveGroupDelayTesting &&
            !(exclusive && (runtimeState.anyGroupDelayTesting || runtimeState.nodeDelayTesting.isNotEmpty()))
    }

    fun testGroup(group: MihomoProxyGroup) {
        if (!requireRuntime() || !canStartGroupTest(group)) return
        scope.launch {
            runtime.testGroupDelay(appState, group.name, appState.connectionTestUrl)
                .onFailure { error -> tipNotifier.showError(error, delayFailedMessage) }
        }
    }

    fun requestLocateCurrentProxy(groupName: String) {
        if (groupName.isBlank()) return
        val nextId = locateRequestSequence + 1L
        locateRequestSequence = nextId
        pendingLocateRequest = MihomoProxyLocateRequest(
            id = nextId,
            groupName = groupName,
            pulseOnArrival = false,
        )
    }

    fun jumpToProxyGroup(targetGroup: MihomoProxyGroup) {
        val liveTargetGroup = visibleGroupsByName[targetGroup.name] ?: targetGroup
        val targetNodeName = (pendingSelections[liveTargetGroup.name] ?: liveTargetGroup.now)
            .takeIf(String::isNotBlank)
        if (
            shouldClearSearchForProxyGroupJump(
                groupLayout = groupLayout,
                query = searchQuery,
                targetGroup = liveTargetGroup,
                targetNodeName = targetNodeName,
                visibleProxies = visibleProxies,
            )
        ) {
            searchQuery = ""
            searchResetTrigger++
        }
        selectedGroupName = liveTargetGroup.name
        if (groupLayout == MihomoProxyGroupLayoutExpandable) {
            expandedGroupNames = expandedGroupNames + liveTargetGroup.name
            searchCollapsedGroupNames = searchCollapsedGroupNames - liveTargetGroup.name
        }
        val nextId = locateRequestSequence + 1L
        locateRequestSequence = nextId
        pulseHighlight = null
        pendingLocateRequest = MihomoProxyLocateRequest(
            id = nextId,
            groupName = liveTargetGroup.name,
            pulseOnArrival = true,
            initialSearchQuery = searchQuery,
        )
    }

    fun clearSearchForActiveJumpIfNeeded(request: MihomoProxyLocateRequest): Boolean {
        if (!request.pulseOnArrival) return false
        val activeQuery = latestSearchQuery.value
        if (activeQuery.isBlank() || activeQuery != request.initialSearchQuery) return false
        val liveGroup = latestVisibleGroupsByName.value[request.groupName] ?: return false
        val liveNodeName = (latestPendingSelections.value[liveGroup.name] ?: liveGroup.now)
            .takeIf(String::isNotBlank)
        val shouldClear = shouldClearSearchForProxyGroupJump(
            groupLayout = groupLayout,
            query = activeQuery,
            targetGroup = liveGroup,
            targetNodeName = liveNodeName,
            visibleProxies = latestVisibleProxies.value,
        )
        if (!shouldClear) return false
        searchQuery = ""
        searchResetTrigger++
        return true
    }

    fun triggerPulseHighlight(requestId: Long, groupName: String, nodeName: String?) {
        pulseHighlight = MihomoProxyPulseHighlight(
            id = requestId,
            groupName = groupName,
            nodeName = nodeName,
        )
    }

    AsteriskScaffold(
        containerColor = containerColor,
        topBar = {
            Column {
                topBarHeader()
                AsteriskSearchTopAppBar(
                    query = searchQuery,
                    onQueryChange = { query ->
                        if (searchQuery != query) {
                            searchQuery = query
                            pendingLocateRequest = null
                        }
                    },
                    placeholder = stringResource(R.string.mihomo_proxies_search),
                    searchAvailable = hasProfiles,
                    searchResetTrigger = searchResetTrigger,
                    title = { Text(stringResource(R.string.mihomo_proxies_title)) },
                    navigationIcon = navigationIcon,
                    beforeSearch = {
                        if (topBarGroup != null) {
                            ProxyGroupActions(
                                canLocate = (pendingSelections[topBarGroup.name] ?: topBarGroup.now).isNotBlank(),
                                testing = topBarGroup.name in runtimeState.groupDelayTesting,
                                delayTestEnabled = runtimeAvailable && canStartGroupTest(topBarGroup),
                                onLocate = { requestLocateCurrentProxy(topBarGroup.name) },
                                onDelayTest = { testGroup(topBarGroup) },
                            )
                        }
                    },
                    actions = {
                        extraActions()
                        if (hasProviders && onOpenProviders != null) {
                            IconButton(
                                onClick = onOpenProviders,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = stringResource(R.string.mihomo_provider_management_title),
                                )
                            }
                        }
                        MihomoProxyOptionsMenu(
                            interruptConnections = appState.mihomoProxyInterruptConnections,
                            excludeNotSelectable = appState.mihomoProxyExcludeNotSelectable,
                            groupLayout = groupLayout,
                            layout = appState.mihomoProxyLayout,
                            sort = resolveMihomoProxySort(appState.mihomoProxySort),
                            onInterruptConnectionsChange = { enabled ->
                                updateAppState { state ->
                                    state.copy(mihomoProxyInterruptConnections = enabled)
                                }
                            },
                            onExcludeNotSelectableChange = { enabled ->
                                updateAppState { state ->
                                    state.copy(mihomoProxyExcludeNotSelectable = enabled)
                                }
                            },
                            onGroupLayoutChange = { layout ->
                                updateAppState { state -> state.copy(mihomoProxyGroupLayout = layout) }
                            },
                            onLayoutChange = { layout ->
                                updateAppState { state ->
                                    state.copy(mihomoProxyLayout = layout)
                                }
                            },
                            onSortChange = { sort ->
                                updateAppState { state ->
                                    state.copy(mihomoProxySort = sort)
                                }
                            },
                        )
                    },
                )
                if (groupLayout == MihomoProxyGroupLayoutTabs && hasProfiles && visibleProxies.groups.size > 1) {
                    AsteriskTopBarControls(alignEndToAppBarActions = true) {
                        ProxyGroupTabs(
                            groups = visibleProxies.groups,
                            selectedGroupName = resolvedSelectedGroupName,
                            onSelectedGroupNameChange = { groupName ->
                                pendingLocateRequest = null
                                selectedGroupName = groupName
                            },
                            onReselectCurrentGroup = { requestLocateCurrentProxy(resolvedSelectedGroupName) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val contentPadding = pageContentPaddingWithCutout(
            innerPadding = innerPadding,
            outerPadding = padding,
            isWideScreen = isWideScreen,
        )
        val expandable = groupLayout == MihomoProxyGroupLayoutExpandable &&
            hasProfiles && visibleProxies.groups.isNotEmpty()
        val floatingGroup = selectedGroup?.takeUnless { expandable || topBarGroup != null }
        val listPadding = pageListPadding(contentPadding, bottomExtra = if (floatingGroup == null) 12.dp else 104.dp)

        Box {
            if (expandable) {
                val sections = remember(
                    visibleGroupStructure,
                    visibleSearchMetadataKey,
                    sortOrderKey,
                    keyword,
                    appState.mihomoProxySort,
                ) {
                    reduceMihomoProxyGroupSections(
                        proxies = visibleProxies,
                        sortProxies = visibleSortProxies,
                        query = keyword,
                        sort = appState.mihomoProxySort,
                    )
                }
                fun isExpanded(group: MihomoProxyGroup) = if (keyword.isNotEmpty()) {
                    group.name !in searchCollapsedGroupNames
                } else {
                    group.name in expandedGroupNames
                }
                val gridState = rememberLazyGridState()
                var previousKeyword by remember { mutableStateOf(keyword) }
                val latestPendingLocateRequest = rememberUpdatedState(pendingLocateRequest)
                val latestSections = rememberUpdatedState(sections)
                val latestExpandedGroupNames = rememberUpdatedState(expandedGroupNames)
                val latestSearchCollapsedGroupNames = rememberUpdatedState(searchCollapsedGroupNames)
                val latestKeyword = rememberUpdatedState(keyword)
                val latestColumns = rememberUpdatedState(columns)
                LaunchedEffect(gridState) {
                    gridState.interactionSource.interactions.collect { interaction ->
                        if (interaction is DragInteraction.Start) {
                            pendingLocateRequest = null
                        }
                    }
                }
                LaunchedEffect(keyword) {
                    if (previousKeyword != keyword) {
                        previousKeyword = keyword
                        if (latestPendingLocateRequest.value == null) {
                            gridState.scrollToItem(0)
                        }
                    }
                }
                LaunchedEffect(pendingLocateRequest?.id) {
                    val request = latestPendingLocateRequest.value ?: return@LaunchedEffect
                    fun resolveTarget(): MihomoExpandableLocateTarget? {
                        val currentKeyword = latestKeyword.value
                        val expandedSet = latestExpandedGroupNames.value
                        val collapsedSet = latestSearchCollapsedGroupNames.value
                        val currentSections = latestSections.value
                        val liveGroup = latestVisibleGroupsByName.value[request.groupName]
                        val currentNodeName = latestPendingSelections.value[request.groupName] ?: liveGroup?.now
                        return resolveExpandableProxyLocateTarget(
                            sections = currentSections,
                            targetGroupName = request.groupName,
                            currentNodeName = currentNodeName,
                            columns = latestColumns.value,
                            isExpanded = { group ->
                                if (currentKeyword.isNotEmpty()) {
                                    group.name !in collapsedSet
                                } else {
                                    group.name in expandedSet
                                }
                            },
                        )
                    }
                    try {
                        // Let LazyVerticalGrid lay out any newly expanded group items first.
                        withFrameNanos { }
                        var searchCleared = false
                        var relocations = 0
                        suspend fun tryClearSearchAndWait(): Boolean {
                            if (searchCleared || !clearSearchForActiveJumpIfNeeded(request)) return false
                            searchCleared = true
                            withTimeoutOrNull(1_000L) {
                                snapshotFlow { latestSearchQuery.value.isEmpty() }.first { it }
                            }
                            withFrameNanos { }
                            return true
                        }
                        while (true) {
                            if (latestPendingLocateRequest.value?.id != request.id) return@LaunchedEffect
                            var target = resolveTarget()
                            if ((target == null || target.nodeName == null) && tryClearSearchAndWait()) {
                                continue
                            }
                            if (target == null) break
                            if (gridState.layoutInfo.totalItemsCount <= target.scrollItemIndex) {
                                withTimeoutOrNull(1_000L) {
                                    snapshotFlow {
                                        val latest = resolveTarget()
                                        latest == null || gridState.layoutInfo.totalItemsCount > latest.scrollItemIndex
                                    }.first { it }
                                }
                                if (latestPendingLocateRequest.value?.id != request.id) return@LaunchedEffect
                                target = resolveTarget()
                                if ((target == null || target.nodeName == null) && tryClearSearchAndWait()) {
                                    continue
                                }
                                if (target == null || gridState.layoutInfo.totalItemsCount <= target.scrollItemIndex) {
                                    break
                                }
                            }
                            val currentColumns = latestColumns.value
                            val maxIndex = (gridState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                            val scrollTarget = target.scrollItemIndex
                            val firstVisible = gridState.firstVisibleItemIndex
                            if (kotlin.math.abs(firstVisible - scrollTarget) > 12) {
                                val preIndex = if (scrollTarget > firstVisible) {
                                    (scrollTarget - currentColumns).coerceAtLeast(0)
                                } else {
                                    (scrollTarget + currentColumns).coerceAtMost(maxIndex)
                                }
                                gridState.scrollToItem(preIndex)
                            }
                            gridState.animateScrollToItem(scrollTarget)
                            if (gridState.isScrollInProgress) {
                                snapshotFlow { !gridState.isScrollInProgress }.first { it }
                            }
                            withFrameNanos { }
                            if (latestPendingLocateRequest.value?.id != request.id) return@LaunchedEffect
                            val afterScroll = resolveTarget()
                            if ((afterScroll == null || afterScroll.nodeName == null) && tryClearSearchAndWait()) {
                                continue
                            }
                            if (afterScroll == null) break
                            if (
                                afterScroll.scrollItemIndex != target.scrollItemIndex ||
                                afterScroll.nodeName != target.nodeName
                            ) {
                                if (relocations < 2) {
                                    relocations++
                                    continue
                                }
                                break
                            }
                            if (request.pulseOnArrival) {
                                delay(MihomoProxyArrivalSettleDelayMillis)
                                if (latestPendingLocateRequest.value?.id != request.id) return@LaunchedEffect
                                val finalTarget = resolveTarget()
                                if ((finalTarget == null || finalTarget.nodeName == null) && tryClearSearchAndWait()) {
                                    continue
                                }
                                if (finalTarget == null) break
                                if (
                                    finalTarget.scrollItemIndex != target.scrollItemIndex ||
                                    finalTarget.nodeName != target.nodeName
                                ) {
                                    if (relocations < 2) {
                                        relocations++
                                        continue
                                    }
                                    break
                                }
                                val targetVisible = gridState.layoutInfo.visibleItemsInfo.any { info ->
                                    info.index == finalTarget.targetItemIndex
                                }
                                if (targetVisible) {
                                    triggerPulseHighlight(
                                        requestId = request.id,
                                        groupName = finalTarget.groupName,
                                        nodeName = finalTarget.nodeName,
                                    )
                                }
                            }
                            break
                        }
                    } finally {
                        if (latestPendingLocateRequest.value?.id == request.id) {
                            pendingLocateRequest = null
                        }
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = listPadding,
                    verticalArrangement = Arrangement.spacedBy(nodeLayout.rowSpacing),
                    horizontalArrangement = Arrangement.spacedBy(nodeLayout.columnSpacing),
                ) {
                    if (sections.isEmpty()) {
                        item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            MihomoProxyEmptyCard()
                        }
                    }
                    sections.forEach { section ->
                        val group = visibleProxies.groups.firstOrNull { it.name == section.group.name } ?: section.group
                        val nodes = section.nodes
                        val expanded = isExpanded(group)
                        val currentName = pendingSelections[group.name] ?: group.now
                        item(
                            key = "group:${group.name}",
                            contentType = "group",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            val groupProgress = runtimeState.groupDelayTesting[group.name]
                            val groupPulseId = pulseHighlight
                                ?.takeIf { it.groupName == group.name && it.nodeName == null }
                                ?.id ?: 0L
                            MihomoProxyGroupCard(
                                group = group,
                                currentName = currentName,
                                expanded = expanded,
                                testing = groupProgress != null,
                                testingCompleted = groupProgress?.completed ?: 0,
                                testingTotal = groupProgress?.total ?: 0,
                                delayTestEnabled = runtimeAvailable && canStartGroupTest(group),
                                canLocate = nodes.any { it.name == currentName },
                                pulseHighlightId = groupPulseId,
                                onToggle = {
                                    selectedGroupName = group.name
                                    if (keyword.isNotEmpty()) {
                                        searchCollapsedGroupNames = if (expanded) searchCollapsedGroupNames + group.name
                                            else searchCollapsedGroupNames - group.name
                                    } else {
                                        expandedGroupNames = if (expanded) expandedGroupNames - group.name
                                            else expandedGroupNames + group.name
                                    }
                                },
                                onLocate = {
                                    selectedGroupName = group.name
                                    expandedGroupNames = expandedGroupNames + group.name
                                    searchCollapsedGroupNames = searchCollapsedGroupNames - group.name
                                    requestLocateCurrentProxy(group.name)
                                },
                                onDelayTest = { testGroup(group) },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = AsteriskMotion.contentFade(),
                                    placementSpec = AsteriskMotion.contentPlacement(),
                                    fadeOutSpec = AsteriskMotion.fastEffects(),
                                ),
                            )
                        }
                        if (expanded) {
                            if (nodes.isEmpty()) {
                                item(key = "empty:${group.name}", span = { GridItemSpan(maxLineSpan) }) {
                                    MihomoProxyEmptyCard(
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = AsteriskMotion.contentFade(),
                                            placementSpec = AsteriskMotion.contentPlacement(),
                                            fadeOutSpec = AsteriskMotion.fastEffects(),
                                        ),
                                    )
                                }
                            }
                            itemsIndexed(
                                items = nodes,
                                key = { index, nodeId ->
                                    // Delay refreshes replace a fixed viewport slot instead of moving
                                    // the node key, so LazyGrid never follows the selected node.
                                    mihomoProxyNodeGridItemKey(
                                        nodeId = nodeId,
                                        index = index,
                                        delaySortEnabled = delaySortEnabled,
                                        groupName = group.name,
                                    )
                                },
                                contentType = { _, _ -> "node" },
                            ) { _, nodeId ->
                                AnimatedContent(
                                    targetState = nodeId,
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = AsteriskMotion.contentFade(),
                                            placementSpec = AsteriskMotion.contentPlacement(),
                                            fadeOutSpec = AsteriskMotion.fastEffects(),
                                        )
                                        .fillMaxWidth(),
                                    transitionSpec = AsteriskMotion.fadeThrough(AsteriskMotion.fastEffects()),
                                    label = "proxy-delay-sort-slot",
                                ) { displayedId ->
                                    val node = proxies.node(displayedId)
                                    val jumpTargetGroup = resolveJumpTargetProxyGroup(node.id, visibleGroupsByName)
                                    val nodePulseId = pulseHighlight
                                        ?.takeIf { it.groupName == group.name && it.nodeName == node.name }
                                        ?.id ?: 0L
                                    MihomoProxyNodeCard(
                                        node = node,
                                        selected = isMihomoProxyNodeCurrent(group, node.name, pendingSelections),
                                        selectionEnabled = isMihomoProxyGroupSelectable(group) && runtimeAvailable,
                                        delayTestEnabled = runtimeAvailable && canTestProxy(node),
                                        layout = nodeLayout,
                                        testing = testingTarget == MihomoDelayTarget.Node(node.id) ||
                                            node.id in allTestingPending,
                                        pulseHighlightId = nodePulseId,
                                        onSelect = { selectProxy(group, node) },
                                        onDelayTest = { testProxy(node) },
                                        onLongClick = jumpTargetGroup?.let { target -> { jumpToProxyGroup(target) } },
                                        onLongClickLabel = jumpTargetGroup?.let { jumpToGroupLabel },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            } else MihomoProxyGroupPager(
                state = groupPagerState,
                modifier = Modifier.fillMaxSize(),
                onUserDragStart = { pendingLocateRequest = null },
            ) { page ->
                val group = visibleProxies.groups.getOrNull(page)
                val groupStructure = remember(group?.name, group?.all) {
                    group?.let { current -> current.name to current.all }
                }
                val pageNodes = remember(
                    groupStructure,
                    visibleSearchMetadataKey,
                    sortOrderKey,
                    keyword,
                    appState.mihomoProxySort,
                ) {
                    reduceMihomoProxyNodeNames(
                        group = group,
                        proxies = visibleProxies,
                        sortProxies = visibleSortProxies,
                        query = keyword,
                        sort = resolveMihomoProxySort(appState.mihomoProxySort),
                    )
                }
                val pageGridState = rememberLazyGridState()
                val selectedNodeName = (pendingSelections[group?.name] ?: group?.now)
                    .orEmpty().takeIf(String::isNotBlank)
                val latestPageNodes = rememberUpdatedState(pageNodes)
                val latestSelectedNodeName = rememberUpdatedState(selectedNodeName)
                val latestPendingLocateRequest = rememberUpdatedState(pendingLocateRequest)
                val latestColumns = rememberUpdatedState(columns)

                LaunchedEffect(pageGridState, group?.name) {
                    pageGridState.interactionSource.interactions.collect { interaction ->
                        if (interaction is DragInteraction.Start) {
                            val active = latestPendingLocateRequest.value
                            if (active != null && active.groupName == group?.name) {
                                pendingLocateRequest = null
                            }
                        }
                    }
                }

                LaunchedEffect(pendingLocateRequest?.id, group?.name) {
                    val request = latestPendingLocateRequest.value ?: return@LaunchedEffect
                    val currentGroup = group ?: return@LaunchedEffect
                    if (request.groupName != currentGroup.name) return@LaunchedEffect
                    fun resolveTarget(): Triple<Int, Int, String>? {
                        val targetNodeName = latestSelectedNodeName.value ?: return null
                        val nodes = latestPageNodes.value
                        val selectedIndex = nodes.indexOfFirst { nodeId -> nodeId.name == targetNodeName }
                        if (selectedIndex < 0) return null
                        val currentColumns = latestColumns.value
                        val scrollIndex = (selectedIndex / currentColumns) * currentColumns
                        return Triple(selectedIndex, scrollIndex, nodes[selectedIndex].name)
                    }
                    try {
                        if (
                            groupPagerState.settledPage != page ||
                            groupPagerState.currentPage != page ||
                            groupPagerState.isScrollInProgress ||
                            kotlin.math.abs(groupPagerState.currentPageOffsetFraction) >= 0.001f
                        ) {
                            snapshotFlow {
                                groupPagerState.settledPage == page &&
                                    groupPagerState.currentPage == page &&
                                    !groupPagerState.isScrollInProgress &&
                                    kotlin.math.abs(groupPagerState.currentPageOffsetFraction) < 0.001f
                            }.first { it }
                        }
                        withFrameNanos { }
                        var searchCleared = false
                        var relocations = 0
                        suspend fun tryClearSearchAndWait(): Boolean {
                            if (searchCleared || !clearSearchForActiveJumpIfNeeded(request)) return false
                            searchCleared = true
                            withTimeoutOrNull(1_000L) {
                                snapshotFlow { latestSearchQuery.value.isEmpty() }.first { it }
                            }
                            withFrameNanos { }
                            return true
                        }
                        while (true) {
                            if (latestPendingLocateRequest.value?.id != request.id) return@LaunchedEffect
                            var target = resolveTarget()
                            if (target == null) {
                                if (tryClearSearchAndWait()) continue
                                break
                            }
                            if (pageGridState.layoutInfo.totalItemsCount <= target.second) {
                                withTimeoutOrNull(1_000L) {
                                    snapshotFlow {
                                        val latest = resolveTarget()
                                        latest == null || pageGridState.layoutInfo.totalItemsCount > latest.second
                                    }.first { it }
                                }
                                if (latestPendingLocateRequest.value?.id != request.id) return@LaunchedEffect
                                target = resolveTarget()
                                if (target == null) {
                                    if (tryClearSearchAndWait()) continue
                                    break
                                }
                                if (pageGridState.layoutInfo.totalItemsCount <= target.second) break
                            }
                            val currentColumns = latestColumns.value
                            val maxIndex = (pageGridState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                            val scrollTarget = target.second
                            val firstVisible = pageGridState.firstVisibleItemIndex
                            if (kotlin.math.abs(firstVisible - scrollTarget) > 12) {
                                val preIndex = if (scrollTarget > firstVisible) {
                                    (scrollTarget - currentColumns).coerceAtLeast(0)
                                } else {
                                    (scrollTarget + currentColumns).coerceAtMost(maxIndex)
                                }
                                pageGridState.scrollToItem(preIndex)
                            }
                            pageGridState.animateScrollToItem(scrollTarget)
                            if (pageGridState.isScrollInProgress) {
                                snapshotFlow { !pageGridState.isScrollInProgress }.first { it }
                            }
                            withFrameNanos { }
                            if (latestPendingLocateRequest.value?.id != request.id) return@LaunchedEffect
                            val afterScroll = resolveTarget()
                            if (afterScroll == null) {
                                if (tryClearSearchAndWait()) continue
                                break
                            }
                            if (afterScroll.second != target.second || afterScroll.third != target.third) {
                                if (relocations < 2) {
                                    relocations++
                                    continue
                                }
                                break
                            }
                            if (request.pulseOnArrival) {
                                delay(MihomoProxyArrivalSettleDelayMillis)
                                if (latestPendingLocateRequest.value?.id != request.id) return@LaunchedEffect
                                val finalTarget = resolveTarget()
                                if (finalTarget == null) {
                                    if (tryClearSearchAndWait()) continue
                                    break
                                }
                                if (finalTarget.second != target.second || finalTarget.third != target.third) {
                                    if (relocations < 2) {
                                        relocations++
                                        continue
                                    }
                                    break
                                }
                                val targetVisible = pageGridState.layoutInfo.visibleItemsInfo.any { info ->
                                    info.index == finalTarget.first
                                }
                                if (targetVisible) {
                                    triggerPulseHighlight(
                                        requestId = request.id,
                                        groupName = currentGroup.name,
                                        nodeName = finalTarget.third,
                                    )
                                }
                            }
                            break
                        }
                    } finally {
                        if (latestPendingLocateRequest.value?.id == request.id) {
                            pendingLocateRequest = null
                        }
                    }
                }

                Box(Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        state = pageGridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(nodeLayout.rowSpacing),
                        horizontalArrangement = Arrangement.spacedBy(nodeLayout.columnSpacing),
                    ) {
                        if (group == null) {
                            item(
                                key = "empty",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                if (
                                    loadingPresentation == MihomoProxyLoadingPresentation.Initial &&
                                    hasUsableProfile
                                ) {
                                    MihomoProxyLoadingCard()
                                } else if (hasProfiles) {
                                    MihomoProxyEmptyCard()
                                } else {
                                    MihomoProxyNoConfigurationCard(
                                        onAddConfiguration = onOpenConfigurations,
                                    )
                                }
                            }
                        } else if (pageNodes.isEmpty()) {
                            item(
                                key = "group_empty:${group.name}",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                MihomoProxyEmptyCard()
                            }
                        } else {
                            itemsIndexed(
                                items = pageNodes,
                                key = { index, nodeId ->
                                    // Keep the visible index and pixel offset across each 3 s reorder.
                                    mihomoProxyNodeGridItemKey(nodeId, index, delaySortEnabled)
                                },
                            ) { _, nodeId ->
                                AnimatedContent(
                                    targetState = nodeId,
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = AsteriskMotion.effects(),
                                            placementSpec = AsteriskMotion.spatial(),
                                            fadeOutSpec = AsteriskMotion.effects(),
                                        )
                                        .fillMaxWidth(),
                                    transitionSpec = AsteriskMotion.fadeThrough(AsteriskMotion.fastEffects()),
                                    label = "proxy-delay-sort-slot",
                                ) { displayedId ->
                                    val node = proxies.node(displayedId)
                                    val selectionEnabled = isMihomoProxyGroupSelectable(group) && runtimeAvailable
                                    val jumpTargetGroup = resolveJumpTargetProxyGroup(node.id, visibleGroupsByName)
                                    val nodePulseId = pulseHighlight
                                        ?.takeIf { it.groupName == group.name && it.nodeName == node.name }
                                        ?.id ?: 0L
                                    MihomoProxyNodeCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        node = node,
                                        selected = isMihomoProxyNodeCurrent(
                                            group = group,
                                            nodeName = node.name,
                                            pendingSelections = pendingSelections,
                                        ),
                                        selectionEnabled = selectionEnabled,
                                        delayTestEnabled = runtimeAvailable && canTestProxy(node),
                                        layout = nodeLayout,
                                        testing = testingTarget == MihomoDelayTarget.Node(node.id) ||
                                            node.id in allTestingPending,
                                        pulseHighlightId = nodePulseId,
                                        onSelect = { selectProxy(group, node) },
                                        onDelayTest = { testProxy(node) },
                                        onLongClick = jumpTargetGroup?.let { target -> { jumpToProxyGroup(target) } },
                                        onLongClickLabel = jumpTargetGroup?.let { jumpToGroupLabel },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (loadingPresentation == MihomoProxyLoadingPresentation.ContentRefresh) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(top = contentPadding.calculateTopPadding()),
                )
            }
            floatingGroup?.let { group ->
                val groupProgress = runtimeState.groupDelayTesting[group.name]
                MihomoDelayToolbar(
                    enabled = runtimeAvailable && canStartGroupTest(group),
                    testing = groupProgress != null,
                    testingCompleted = groupProgress?.completed ?: 0,
                    testingTotal = groupProgress?.total ?: 0,
                    canLocate = (pendingSelections[group.name] ?: group.now).isNotBlank(),
                    onLocate = { requestLocateCurrentProxy(group.name) },
                    onDelayTest = { testGroup(group) },
                    bottomPadding = contentPadding.calculateBottomPadding(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd),
                )
            }
        }
    }
}

@Composable
private fun ProxyGroupActions(
    canLocate: Boolean,
    testing: Boolean,
    delayTestEnabled: Boolean,
    onLocate: () -> Unit,
    onDelayTest: () -> Unit,
) {
    IconButton(onClick = onLocate, enabled = canLocate, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Rounded.MyLocation, stringResource(R.string.mihomo_proxies_locate_selected))
    }
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        if (testing) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            IconButton(onClick = onDelayTest, enabled = delayTestEnabled) {
                Icon(Icons.Rounded.Speed, stringResource(R.string.mihomo_proxies_group_test))
            }
        }
    }
}

@Composable
private fun MihomoProxyGroupCard(
    group: MihomoProxyGroup,
    currentName: String,
    expanded: Boolean,
    testing: Boolean,
    testingCompleted: Int,
    testingTotal: Int,
    delayTestEnabled: Boolean,
    canLocate: Boolean,
    onToggle: () -> Unit,
    onLocate: () -> Unit,
    onDelayTest: () -> Unit,
    modifier: Modifier = Modifier,
    pulseHighlightId: Long = 0L,
) {
    val expansionState = stringResource(
        if (expanded) R.string.mihomo_proxies_group_expanded else R.string.mihomo_proxies_group_collapsed,
    )
    AsteriskExpressiveCard(
        selected = expanded,
        onClick = onToggle,
        highlightTrigger = pulseHighlightId,
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                role = Role.Button
                stateDescription = expansionState
            },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (testing && testingTotal > 0) {
                        stringResource(
                            R.string.mihomo_proxies_delay_testing_progress,
                            testingCompleted.coerceAtMost(testingTotal),
                            testingTotal,
                        )
                    } else {
                        "${group.type.displayMihomoProtocolName()} · ${group.all.size}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (currentName.isNotBlank()) {
                    Text(
                        text = currentName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProxyGroupActions(
                    canLocate = canLocate,
                    testing = testing,
                    delayTestEnabled = delayTestEnabled,
                    onLocate = onLocate,
                    onDelayTest = onDelayTest,
                )
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    AsteriskExpansionIndicator(expanded = expanded)
                }
            }
        }
    }
}

@Composable
private fun ProxyGroupTabs(
    groups: List<MihomoProxyGroup>,
    selectedGroupName: String,
    onSelectedGroupNameChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onReselectCurrentGroup: () -> Unit = {},
) {
    if (groups.isEmpty()) return
    val tabScrollState = rememberScrollState()
    var availableWidthPx by remember { mutableIntStateOf(0) }
    var contentWidthPx by remember { mutableIntStateOf(0) }
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var tabBounds by remember { mutableStateOf<Map<String, ProxyGroupTabBounds>>(emptyMap()) }
    var showGroupPicker by remember { mutableStateOf(false) }
    // Compare with the full row, so reserving button space cannot keep it visible
    // after the groups fit again (for example, after rotating or filtering).
    val hasOverflow = availableWidthPx in 1..<contentWidthPx
    val selectedBounds = tabBounds[selectedGroupName]

    LaunchedEffect(hasOverflow) {
        if (!hasOverflow) showGroupPicker = false
    }

    fun selectGroup(group: MihomoProxyGroup) {
        showGroupPicker = false
        if (group.name == selectedGroupName) {
            onReselectCurrentGroup()
        } else {
            onSelectedGroupNameChange(group.name)
        }
    }

    LaunchedEffect(selectedGroupName, selectedBounds, viewportWidthPx, tabScrollState.maxValue) {
        if (selectedBounds == null || viewportWidthPx <= 0) return@LaunchedEffect
        val targetScroll = resolveProxyTabScrollTarget(
            visibleStart = tabScrollState.value,
            viewportWidth = viewportWidthPx,
            tabStart = selectedBounds.leftPx,
            tabEnd = selectedBounds.leftPx + selectedBounds.widthPx,
            maxScroll = tabScrollState.maxValue,
        )
        if (targetScroll != tabScrollState.value) {
            tabScrollState.animateScrollTo(targetScroll)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { size -> availableWidthPx = size.width },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .onSizeChanged { size -> viewportWidthPx = size.width }
                .horizontalScroll(tabScrollState),
        ) {
            Row(
                modifier = Modifier.onSizeChanged { size -> contentWidthPx = size.width },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { group ->
                    AsteriskFilterChip(
                        selected = group.name == selectedGroupName,
                        onClick = { selectGroup(group) },
                        label = group.name,
                        modifier = Modifier
                            .semantics { selected = group.name == selectedGroupName }
                            .onGloballyPositioned { coordinates ->
                                val bounds = ProxyGroupTabBounds(
                                    leftPx = coordinates.positionInParent().x.roundToInt(),
                                    widthPx = coordinates.size.width,
                                )
                                if (tabBounds[group.name] != bounds) {
                                    tabBounds = tabBounds + (group.name to bounds)
                                }
                            },
                    )
                }
            }
        }
        if (hasOverflow) {
            IconButton(
                onClick = { showGroupPicker = true },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(R.string.mihomo_proxies_expand_groups),
                )
            }
        }
    }

    AsteriskModalBottomSheet(
        show = showGroupPicker && hasOverflow,
        onDismissRequest = { showGroupPicker = false },
        title = stringResource(R.string.mihomo_proxies_groups),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .sheetBottomInsetPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            groups.forEach { group ->
                AsteriskFilterChip(
                    selected = group.name == selectedGroupName,
                    onClick = { selectGroup(group) },
                    label = group.name,
                    modifier = Modifier.semantics { selected = group.name == selectedGroupName },
                )
            }
        }
    }
}

internal fun resolveProxyTabScrollTarget(
    visibleStart: Int,
    viewportWidth: Int,
    tabStart: Int,
    tabEnd: Int,
    maxScroll: Int,
): Int {
    val visibleEnd = visibleStart + viewportWidth
    return when {
        tabStart < visibleStart -> tabStart
        tabEnd > visibleEnd -> tabEnd - viewportWidth
        else -> visibleStart
    }.coerceIn(0, maxScroll)
}

private data class ProxyGroupTabBounds(
    val leftPx: Int,
    val widthPx: Int,
)

@Composable
private fun MihomoProxyOptionsMenu(
    interruptConnections: Boolean,
    excludeNotSelectable: Boolean,
    groupLayout: Int,
    layout: Int,
    sort: Int,
    onInterruptConnectionsChange: (Boolean) -> Unit,
    onExcludeNotSelectableChange: (Boolean) -> Unit,
    onGroupLayoutChange: (Int) -> Unit,
    onLayoutChange: (Int) -> Unit,
    onSortChange: (Int) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var level by rememberSaveable { mutableStateOf(ProxyOptionsLevel.Main) }
    val dismissMenu = {
        expanded = false
        level = ProxyOptionsLevel.Main
    }
    val layoutLabel = stringResource(
        when (layout) {
            MihomoProxyLayoutSingle -> R.string.mihomo_proxies_option_layout_single
            MihomoProxyLayoutDouble -> R.string.mihomo_proxies_option_layout_double
            MihomoProxyLayoutMultiple -> R.string.mihomo_proxies_option_layout_multiple
            else -> R.string.mihomo_proxies_option_layout_auto
        },
    )
    val sortLabel = stringResource(
        when (sort) {
            MihomoProxySortName -> R.string.mihomo_proxies_option_sort_name
            MihomoProxySortDelay -> R.string.mihomo_proxies_option_sort_delay
            else -> R.string.mihomo_proxies_option_sort_default
        },
    )
    val groupLayoutLabel = stringResource(
        if (groupLayout == MihomoProxyGroupLayoutExpandable) {
            R.string.mihomo_proxies_option_group_layout_expandable
        } else {
            R.string.mihomo_proxies_option_group_layout_tabs
        },
    )
    val menuSpatialMotion = AsteriskMotion.fastSpatial<IntOffset>()
    val menuSizeMotion = AsteriskMotion.fastSpatial<IntSize>()
    val menuEffectsMotion = AsteriskMotion.fastEffects<Float>()
    Box {
        AsteriskOverflowMenuButton(
            onClick = { expanded = true },
            contentDescription = stringResource(R.string.mihomo_proxies_options),
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = dismissMenu,
            modifier = Modifier.width(MihomoProxyOptionsMenuWidth),
        ) {
            AnimatedContent(
                targetState = level,
                modifier = Modifier.fillMaxWidth(),
                transitionSpec = AsteriskMotion.horizontalSlideFade(
                    spatialSpec = menuSpatialMotion,
                    effectsSpec = menuEffectsMotion,
                    sizeSpec = menuSizeMotion,
                ) {
                    if (targetState == ProxyOptionsLevel.Main) -1 else 1
                },
                contentAlignment = Alignment.TopStart,
                label = "proxy-options-level",
            ) { currentLevel ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    when (currentLevel) {
                ProxyOptionsLevel.Main -> {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.mihomo_proxies_option_interrupt_connections)) },
                        onClick = { onInterruptConnectionsChange(!interruptConnections) },
                        leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null) },
                        trailingIcon = {
                            AsteriskCheckbox(
                                checked = interruptConnections,
                                onCheckedChange = null,
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.mihomo_proxies_option_filter_not_selectable)) },
                        onClick = { onExcludeNotSelectableChange(!excludeNotSelectable) },
                        leadingIcon = { Icon(Icons.Rounded.FilterAlt, contentDescription = null) },
                        trailingIcon = {
                            AsteriskCheckbox(
                                checked = excludeNotSelectable,
                                onCheckedChange = null,
                            )
                        },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(stringResource(R.string.mihomo_proxies_option_group_layout))
                                Text(
                                    groupLayoutLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = { level = ProxyOptionsLevel.GroupLayout },
                        leadingIcon = { Icon(Icons.Rounded.ViewAgenda, contentDescription = null) },
                        trailingIcon = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                    )
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(stringResource(R.string.mihomo_proxies_option_layout))
                                Text(
                                    layoutLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = { level = ProxyOptionsLevel.Layout },
                        leadingIcon = { Icon(Icons.Rounded.ViewModule, contentDescription = null) },
                        trailingIcon = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                    )
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(stringResource(R.string.mihomo_proxies_option_sort))
                                Text(
                                    sortLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = { level = ProxyOptionsLevel.Sort },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null) },
                        trailingIcon = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                    )
                }

                ProxyOptionsLevel.GroupLayout -> {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.mihomo_proxies_option_group_layout)) },
                        onClick = { level = ProxyOptionsLevel.Main },
                        leadingIcon = { Icon(Icons.Rounded.ChevronLeft, contentDescription = null) },
                    )
                    HorizontalDivider()
                    listOf(
                        MihomoProxyGroupLayoutTabs to R.string.mihomo_proxies_option_group_layout_tabs,
                        MihomoProxyGroupLayoutExpandable to R.string.mihomo_proxies_option_group_layout_expandable,
                    ).forEach { [value, label] ->
                        AsteriskDropdownMenuItem(
                            text = stringResource(label),
                            selected = groupLayout == value,
                            onClick = {
                                dismissMenu()
                                onGroupLayoutChange(value)
                            },
                        )
                    }
                }

                ProxyOptionsLevel.Layout -> {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.mihomo_proxies_option_layout)) },
                        onClick = { level = ProxyOptionsLevel.Main },
                        leadingIcon = { Icon(Icons.Rounded.ChevronLeft, contentDescription = null) },
                    )
                    HorizontalDivider()
                    listOf(
                        Triple(
                            MihomoProxyLayoutAuto,
                            R.string.mihomo_proxies_option_layout_auto,
                            Icons.Rounded.AutoAwesome,
                        ),
                        Triple(
                            MihomoProxyLayoutSingle,
                            R.string.mihomo_proxies_option_layout_single,
                            Icons.Rounded.ViewAgenda,
                        ),
                        Triple(
                            MihomoProxyLayoutDouble,
                            R.string.mihomo_proxies_option_layout_double,
                            Icons.Rounded.ViewColumn,
                        ),
                        Triple(
                            MihomoProxyLayoutMultiple,
                            R.string.mihomo_proxies_option_layout_multiple,
                            Icons.Rounded.GridView,
                        ),
                    ).forEach { [value, label, _] ->
                        AsteriskDropdownMenuItem(
                            text = stringResource(label),
                            selected = layout == value,
                            onClick = {
                                dismissMenu()
                                onLayoutChange(value)
                            },
                        )
                    }
                }

                ProxyOptionsLevel.Sort -> {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.mihomo_proxies_option_sort)) },
                        onClick = { level = ProxyOptionsLevel.Main },
                        leadingIcon = { Icon(Icons.Rounded.ChevronLeft, contentDescription = null) },
                    )
                    HorizontalDivider()
                    listOf(
                        Triple(
                            MihomoProxySortDefault,
                            R.string.mihomo_proxies_option_sort_default,
                            Icons.AutoMirrored.Rounded.Sort,
                        ),
                        Triple(
                            MihomoProxySortName,
                            R.string.mihomo_proxies_option_sort_name,
                            Icons.Rounded.SortByAlpha,
                        ),
                        Triple(
                            MihomoProxySortDelay,
                            R.string.mihomo_proxies_option_sort_delay,
                            Icons.Rounded.Speed,
                        ),
                    ).forEach { [value, label, _] ->
                        AsteriskDropdownMenuItem(
                            text = stringResource(label),
                            selected = sort == value,
                            onClick = {
                                dismissMenu()
                                onSortChange(value)
                            },
                        )
                    }
                }
                    }
                }
            }
        }
    }
}

private enum class ProxyOptionsLevel {
    Main,
    GroupLayout,
    Layout,
    Sort,
}

private val MihomoProxyOptionsMenuWidth = 224.dp

@Composable
private fun MihomoProxyNodeCard(
    node: MihomoProxyNode,
    selected: Boolean,
    selectionEnabled: Boolean,
    delayTestEnabled: Boolean,
    layout: ProxyNodeLayout,
    testing: Boolean,
    onSelect: () -> Unit,
    onDelayTest: () -> Unit,
    modifier: Modifier = Modifier,
    pulseHighlightId: Long = 0L,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    val compact = layout.compact
    val titleStyle = if (compact) {
        MaterialTheme.typography.titleSmall.copy(
            fontSize = 13.sp,
            lineHeight = 17.sp,
        )
    } else {
        MaterialTheme.typography.titleMedium
    }
    val titleLineHeight = with(LocalDensity.current) { titleStyle.lineHeight.toDp() }
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxSize().padding(layout.cardPadding),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = node.title.ifBlank { node.name },
                    modifier = Modifier.weight(1f),
                    style = titleStyle,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (selected) {
                    // Center the icon on the title's first line.
                    Box(
                        modifier = Modifier
                            .padding(end = layout.selectedIconEndInset(titleLineHeight))
                            .height(titleLineHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.requiredSize(MihomoProxyNodeSelectedIconSize),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            ProtocolDelayLine(
                protocol = node.type,
                providerName = node.providerName.orEmpty(),
                delay = node.delay,
                delayStatus = node.delayStatus,
                selected = selected,
                testing = testing,
                enabled = delayTestEnabled,
                layout = layout,
                onClick = onDelayTest,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel,
            )
        }
    }
    val cardModifier = modifier
        .height(layout.cardHeight(titleLineHeight))
        .semantics { this.selected = selected }
    AsteriskSelectionCard(
        selected = selected,
        enabled = selectionEnabled,
        onClick = onSelect,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel,
        highlightTrigger = pulseHighlightId,
        modifier = cardModifier,
    ) {
        content()
    }
}

@Composable
private fun ProtocolDelayLine(
    protocol: String,
    providerName: String,
    delay: Int?,
    delayStatus: MihomoDelayStatus?,
    selected: Boolean,
    testing: Boolean,
    enabled: Boolean,
    layout: ProxyNodeLayout,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    val compact = layout.compact
    val delayText = when {
        testing -> ""
        delayStatus == MihomoDelayStatus.Timeout -> stringResource(R.string.mihomo_proxies_delay_timeout)
        delayStatus == MihomoDelayStatus.Failed -> stringResource(R.string.mihomo_proxies_delay_failed)
        delayStatus == null || delay == null -> stringResource(R.string.mihomo_proxies_delay_not_tested)
        else -> "$delay ms"
    }.trim()
    val viewConfiguration = LocalViewConfiguration.current
    val chipTouchTargetViewConfiguration = remember(viewConfiguration) {
        object : ViewConfiguration by viewConfiguration {
            override val minimumTouchTargetSize = DpSize.Zero
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides chipTouchTargetViewConfiguration) {
        val interactionModifier = when {
            onLongClick != null && enabled && !testing -> Modifier.combinedClickable(
                enabled = true,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel,
                hapticFeedbackEnabled = true,
            )
            onLongClick != null -> {
                val delayInteractionSource = remember { MutableInteractionSource() }
                val currentOnLongClick = rememberUpdatedState(onLongClick)
                val hapticFeedback = LocalHapticFeedback.current
                Modifier.asteriskLongPressOnly(
                    interactionSource = delayInteractionSource,
                    indication = LocalIndication.current,
                    onLongClickLabel = onLongClickLabel,
                    hapticFeedback = hapticFeedback,
                    onLongClickState = currentOnLongClick,
                )
            }
            else -> Modifier.clickable(enabled = enabled, onClick = { if (!testing) onClick() })
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Center the chip in the footer and limit the tap area and ripple to its height.
                .height(layout.delaySlotHeight)
                .wrapContentHeight()
                .clip(ui.theme.AsteriskShapeTokens.Pill)
                // Keep the delay hit target while testing; a second tap must never select the card.
                .then(interactionModifier),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsteriskInfoChip(
                    text = protocol.displayMihomoProtocolName(compact = compact),
                    modifier = Modifier.weight(1f, fill = false),
                    emphasized = selected,
                    horizontalPadding = layout.chipPadding,
                    textStyle = if (compact) {
                        MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        )
                    } else {
                        MaterialTheme.typography.labelSmall
                    },
                )
                if (providerName.isNotBlank()) {
                    Text(
                        text = providerName,
                        modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier.padding(end = layout.delayEndPadding),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                    )
                } else {
                    Text(
                        text = delayText,
                        style = if (compact) {
                            MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                            )
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                        fontWeight = FontWeight.Medium,
                        color = mihomoDelayTint(delay, delayStatus),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

@Composable
private fun MihomoProxyEmptyCard(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.common_empty),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 16.dp),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun MihomoProxyNoConfigurationCard(
    onAddConfiguration: () -> Unit,
) {
    AsteriskPageCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = ui.theme.AsteriskShapeTokens.SmallContainer,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                    )
                }
            }
            Text(
                text = stringResource(R.string.mihomo_proxies_no_profile_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.mihomo_proxies_no_profile_summary),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AsteriskTonalButton(
                text = stringResource(R.string.mihomo_profile_add),
                icon = Icons.Rounded.Add,
                onClick = onAddConfiguration,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

@Composable
private fun MihomoProxyLoadingCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 3.dp,
        )
        Text(
            text = stringResource(R.string.mihomo_proxies_loading),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val MihomoDelaySortRefreshMillis = 3_000L
private const val MihomoProxyArrivalSettleDelayMillis = 120L
private const val MihomoProxyPulseHighlightTotalDurationMillis = 1_150L
private val MihomoProxyNodeSelectedIconSize = 20.dp

private class ProxyNodeLayout(columns: Int) {
    val compact = columns > 1
    val rowSpacing = if (compact) 10.dp else 12.dp
    val columnSpacing = if (compact) 8.dp else 12.dp
    private val topPadding = if (compact) 10.dp else 14.dp
    private val endPadding = 10.dp
    val cardPadding = PaddingValues(
        start = if (columns == 2) 12.dp else 10.dp,
        top = topPadding,
        end = endPadding,
        bottom = if (columns >= 3) 8.dp else 10.dp,
    )
    val chipPadding = if (columns >= 3) 4.dp else 6.dp
    val delaySlotHeight = 24.dp
    val delayEndPadding = when (columns) {
        1 -> 8.dp
        2 -> 2.dp
        else -> 0.dp
    }

    // Split 14dp around the 24dp footer: 4/10dp in two columns, 6/8dp in three.
    fun cardHeight(titleLineHeight: Dp): Dp = if (compact) {
        maxOf(82.dp, topPadding + titleLineHeight * 2 + delaySlotHeight + 14.dp)
    } else {
        112.dp
    }

    fun selectedIconEndInset(titleLineHeight: Dp): Dp =
        (topPadding - endPadding + (titleLineHeight - MihomoProxyNodeSelectedIconSize) / 2)
            .coerceAtLeast(0.dp)
}
