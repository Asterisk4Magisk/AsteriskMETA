// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.LocalAppServices
import app.LocalAppStateStore
import app.LocalIsWideScreen
import app.LocalNavigator
import app.LocalUpdateAppState
import app.R
import app.collectAppState
import engine.mihomo.hasUsableMihomoProfile
import engine.mihomo.selectedMihomoProfileOrNull
import features.logs.AndroidAppLogger
import features.mihomo.context.AppProxyGroupBinding
import features.mihomo.context.withBinding
import features.mihomo.hasCurrentProxySnapshot
import features.mihomo.linkableGroupNames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import system.ANDROID_PACKAGE_SCOPE_ALL
import system.currentUserSerial
import system.hasUsageAccess
import system.openUsageAccessSettings
import ui.components.AndroidAppIcon
import ui.components.AsteriskActionButton
import ui.components.AsteriskCancelButton
import ui.components.AsteriskListRow
import ui.components.AsteriskModalBottomSheet
import ui.components.AsteriskPullToRefreshBox
import ui.components.AsteriskScaffold
import ui.components.AsteriskSearchField
import ui.components.AsteriskSearchTopAppBar
import ui.components.sheetBottomInsetPadding
import ui.icons.AsteriskIcons as Icons
import ui.layout.pageContentPaddingWithCutout
import ui.layout.pageListPadding

private const val LogTag = "AppProxyGroups"

private enum class UsageAccessRequest {
    Enable,
    Manage,
}

private data class BindingApp(
    val packageName: String,
    val label: String,
)

@Composable
internal fun AppProxyGroupAssociationsPage(
    padding: PaddingValues,
    packageName: String? = null,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val store = LocalAppStateStore.current
    val state by store.collectAppState()
    val update = LocalUpdateAppState.current
    val services = LocalAppServices.current
    val scope = rememberCoroutineScope()
    val navigator = LocalNavigator.current
    val wide = LocalIsWideScreen.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val userSerial = remember(context) { context.currentUserSerial() }
    var granted by remember { mutableStateOf(context.hasUsageAccess()) }

    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = context.hasUsageAccess()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    var permissionRequest by rememberSaveable { mutableStateOf<UsageAccessRequest?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var apps by remember { mutableStateOf(emptyList<BindingApp>()) }
    var appsLoading by remember { mutableStateOf(true) }
    var appsFailed by remember { mutableStateOf(false) }
    val profileId = state.selectedMihomoProfileId
    val profile = state.selectedMihomoProfileOrNull()
    val canEdit = profile != null && userSerial >= 0L
    var editingApp by rememberSaveable(profileId) { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    var openedRequestedApp by rememberSaveable(packageName) { mutableStateOf(false) }
    val linkedGroups = remember(state.appProxyGroupBindings, profileId, userSerial) {
        state.appProxyGroupBindings.asSequence()
            .filter {
                it.profileId == profileId && it.userSerial == userSerial && it.packageName != context.packageName
            }
            .mapNotNull { binding -> binding.groupName?.let { binding.packageName to it } }
            .toMap()
    }

    // Preserve the current order while editing. Only a refresh should move linked apps to the top.
    LaunchedEffect(context, profileId, packageName, refresh) {
        appsLoading = true
        appsFailed = false
        try {
            apps = withContext(Dispatchers.IO) {
                val manager = context.packageManager
                val installed = services.packageCatalog.getCurrentUserPackagesInfo(ANDROID_PACKAGE_SCOPE_ALL)
                    .filterNot { it.packageName == context.packageName }
                    .filter { info ->
                        !info.isSystem || info.packageName == packageName ||
                            manager.getLaunchIntentForPackage(info.packageName) != null
                    }
                    .associate { it.packageName to BindingApp(it.packageName, it.appLabel) }
                val missing = (linkedGroups.keys - installed.keys).map { BindingApp(it, it) }
                (installed.values + missing).sortedWith(
                    compareByDescending<BindingApp> { it.packageName in linkedGroups }
                        .thenBy(String.CASE_INSENSITIVE_ORDER, BindingApp::label),
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AndroidAppLogger.warn(LogTag, "Failed to load installed applications", error)
            appsFailed = true
        } finally {
            appsLoading = false
        }
    }

    val runtime = services.mihomoRuntime
    val requiresService = profile?.disableOverrides == true && !state.proxyRunning
    val canLoadGroups = state.hasUsableMihomoProfile() && !requiresService
    var groupsLoading by remember(profileId) { mutableStateOf(true) }
    val currentGroups by remember(runtime) {
        runtime.state.map { if (it.hasCurrentProxySnapshot) it.proxies.groups else null }
            .distinctUntilChanged()
            .map { it?.linkableGroupNames() }
    }.collectAsState(initial = null)

    LaunchedEffect(
        profileId,
        profile?.contentSha256,
        profile?.contentPath,
        profile?.contentSizeBytes,
        profile?.disableOverrides,
        profile?.overrideScriptId,
        state.proxyRunning,
        state.runMode,
        state.mihomoMode,
        refresh,
    ) {
        groupsLoading = true
        if (canLoadGroups) runtime.refreshProxies(state)
        groupsLoading = false
    }

    val groupNames = currentGroups.takeIf { canLoadGroups && !groupsLoading }
    val groupStatus = when {
        groupsLoading -> null
        requiresService -> stringResource(R.string.app_proxy_groups_start_service)
        groupNames.isNullOrEmpty() -> stringResource(R.string.app_proxy_groups_no_groups)
        else -> null
    }
    val retryGroups: (() -> Unit)? = if (canLoadGroups && groupStatus != null) {
        { refresh++ }
    } else null
    val visibleApps = remember(apps, query) {
        val term = query.trim()
        apps.filter { it.label.contains(term, true) || it.packageName.contains(term, true) }
    }

    LaunchedEffect(packageName, canEdit, appsLoading, visibleApps) {
        if (packageName == null || openedRequestedApp || !canEdit || appsLoading) return@LaunchedEffect
        val index = visibleApps.indexOfFirst { it.packageName == packageName }
        if (index >= 0) {
            listState.scrollToItem(index + 1)
            editingApp = packageName
            openedRequestedApp = true
        }
    }

    AsteriskScaffold(
        topBar = {
            AsteriskSearchTopAppBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.app_proxy_groups_search),
                title = { Text(stringResource(R.string.app_proxy_groups_title)) },
                navigationIcon = {
                    IconButton(onClick = { navigator.pop() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val listPadding = pageListPadding(
            pageContentPaddingWithCutout(innerPadding, padding, wide),
            bottomExtra = 16.dp,
        )
        AsteriskPullToRefreshBox(
            isRefreshing = refresh > 0 && (appsLoading || groupsLoading),
            onRefresh = { if (!appsLoading && !groupsLoading) refresh++ },
            indicatorTopPadding = listPadding.calculateTopPadding(),
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = listPadding,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    SettingsSectionCard {
                        SettingsSwitchRow(
                            title = stringResource(R.string.app_proxy_groups_enable),
                            summary = stringResource(R.string.app_proxy_groups_summary),
                            checked = state.enableAppProxyGroupSelection,
                            onCheckedChange = { enabled ->
                                if (enabled && !granted) {
                                    permissionRequest = UsageAccessRequest.Enable
                                } else {
                                    update { it.copy(enableAppProxyGroupSelection = enabled) }
                                }
                            },
                            icon = Icons.Rounded.Apps,
                        )
                        SettingsActionRow(
                            title = stringResource(R.string.app_proxy_groups_permission),
                            icon = Icons.Rounded.Tune,
                            summary = stringResource(
                                if (granted) {
                                    R.string.app_proxy_groups_granted
                                } else {
                                    R.string.app_proxy_groups_not_granted
                                },
                            ),
                            onClick = { permissionRequest = UsageAccessRequest.Manage },
                        )
                    }
                    Text(
                        stringResource(
                            R.string.app_proxy_groups_scope,
                            profile?.name ?: stringResource(R.string.mihomo_dashboard_no_profile),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    if (groupsLoading || appsLoading) CircularProgressIndicator(Modifier.padding(12.dp))
                    if (appsFailed) {
                        AssociationStatus(stringResource(R.string.proxy_app_list_load_failed)) { refresh++ }
                    } else if (!appsLoading && visibleApps.isEmpty()) {
                        AssociationStatus(stringResource(R.string.common_no_matches))
                    }
                    if (groupStatus != null) AssociationStatus(groupStatus, retryGroups)
                }
                items(visibleApps, key = BindingApp::packageName) { app ->
                    val linkedGroup = linkedGroups[app.packageName]
                    val summary = when {
                        linkedGroup == null -> stringResource(R.string.app_proxy_groups_no_link)
                        groupNames != null && linkedGroup !in groupNames ->
                            stringResource(R.string.app_proxy_groups_missing, linkedGroup)
                        else -> linkedGroup
                    }
                    SettingsSectionCard(bottomPadding = 0.dp) {
                        SettingsActionRow(
                            title = app.label,
                            icon = Icons.Rounded.Tune,
                            enabled = canEdit,
                            onClick = { editingApp = app.packageName },
                            leadingContent = { AndroidAppIcon(app.packageName) },
                            summaryContent = {
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (linkedGroup != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    val permissionFailedMessage = stringResource(R.string.app_proxy_groups_permission_failed)
    permissionRequest?.let { request ->
        AlertDialog(
            onDismissRequest = { permissionRequest = null },
            title = { Text(stringResource(R.string.app_proxy_groups_permission)) },
            text = { Text(stringResource(R.string.app_proxy_groups_permission_explanation)) },
            confirmButton = {
                AsteriskActionButton(
                    text = stringResource(R.string.app_proxy_groups_open_permission),
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    onClick = {
                        permissionRequest = null
                        if (activity?.openUsageAccessSettings() != true) {
                            scope.launch { services.tipNotifier.show(permissionFailedMessage) }
                        } else if (request == UsageAccessRequest.Enable) {
                            update { it.copy(enableAppProxyGroupSelection = true) }
                        }
                    },
                )
            },
            dismissButton = { AsteriskCancelButton(onClick = { permissionRequest = null }) },
        )
    }

    editingApp?.let { name ->
        GroupPicker(
            title = apps.firstOrNull { it.packageName == name }?.label ?: name,
            groupNames = groupNames.orEmpty(),
            selected = linkedGroups[name],
            loading = groupsLoading,
            status = groupStatus,
            onRetry = retryGroups,
            onDismiss = { editingApp = null },
            onSelect = { group ->
                val value = AppProxyGroupBinding(profileId, userSerial, name, group)
                update { it.copy(appProxyGroupBindings = it.appProxyGroupBindings.withBinding(value)) }
                editingApp = null
            },
        )
    }
}

@Composable
private fun AssociationStatus(message: String, onRetry: (() -> Unit)? = null) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(12.dp),
    )
    if (onRetry != null) {
        AsteriskActionButton(
            text = stringResource(R.string.common_retry),
            icon = Icons.Rounded.Refresh,
            onClick = onRetry,
        )
    }
}

@Composable
private fun GroupPicker(
    title: String,
    groupNames: Set<String>,
    selected: String?,
    loading: Boolean,
    status: String?,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visibleGroups = remember(groupNames, query) {
        val term = query.trim()
        groupNames.filter { it.contains(term, ignoreCase = true) }
    }
    AsteriskModalBottomSheet(
        show = true,
        title = title,
        startAction = { AsteriskCancelButton(onClick = onDismiss) },
        onDismissRequest = onDismiss,
    ) {
        AsteriskSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(R.string.app_proxy_groups_search_groups),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().sheetBottomInsetPadding().selectableGroup()) {
            item {
                GroupChoice(stringResource(R.string.app_proxy_groups_no_link), selected == null) { onSelect(null) }
            }
            when {
                loading -> item { CircularProgressIndicator(Modifier.padding(16.dp)) }
                status != null -> item { AssociationStatus(status, onRetry) }
                visibleGroups.isEmpty() -> item {
                    AssociationStatus(stringResource(R.string.app_proxy_groups_no_match))
                }
                else -> items(visibleGroups, key = { it }) { group ->
                    GroupChoice(group, selected == group) { onSelect(group) }
                }
            }
        }
    }
}

@Composable
private fun GroupChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    AsteriskListRow(
        title = label,
        selected = selected,
        role = Role.RadioButton,
        onClick = onClick,
    ) {
        RadioButton(selected = selected, onClick = null)
    }
}
