// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import features.mihomo.context.AppProxyGroupBinding
import features.mihomo.context.hasSameKey
import features.mihomo.context.withBinding
import features.mihomo.isMihomoProxyGroupSelectable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import system.currentUserSerial
import system.getInstalledApplicationsCompat
import system.hasUsageAccess
import system.usageAccessIntent
import ui.components.AsteriskScaffold
import ui.components.AsteriskSearchTopAppBar
import ui.components.AsteriskSearchField
import ui.components.AsteriskPullToRefreshBox
import ui.components.AndroidAppIcon
import ui.layout.pageContentPaddingWithCutout
import ui.layout.pageListPadding
import ui.icons.AsteriskIcons as Icons

private data class BindingApp(val packageName: String, val label: String)

@Composable
internal fun AppProxyGroupAssociationsPage(padding: PaddingValues, packageName: String? = null) {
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
    var showPermission by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<BindingApp>?>(null) }
    var appsLoading by remember { mutableStateOf(true) }
    val profileId = state.selectedMihomoProfileId
    val profile = state.selectedMihomoProfileOrNull()
    var editingApp by rememberSaveable(profileId) { mutableStateOf<String?>(null) }
    var groupNames by remember(profileId) { mutableStateOf(emptyList<String>()) }
    var groupsLoading by remember(profileId) { mutableStateOf(true) }
    var groupsFailed by remember(profileId) { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    var openedRequestedApp by rememberSaveable(packageName) { mutableStateOf(false) }
    val bindings = state.appProxyGroupBindings.filter { it.profileId == profileId && it.userSerial == userSerial }
    val permissionFailedMessage = stringResource(R.string.app_proxy_groups_permission_failed)
    fun requestPermission() {
        runCatching { requireNotNull(activity).startActivity(context.usageAccessIntent()) }
            .onFailure { scope.launch { services.tipNotifier.show(permissionFailedMessage) } }
    }
    LaunchedEffect(context, profileId, packageName, refresh) {
        appsLoading = true
        val linkedPackages = bindings.filter { it.groupName != null }.map { it.packageName }.toSet()
        apps = withContext(Dispatchers.IO) {
            val manager = context.packageManager
            val installed = manager.getInstalledApplicationsCompat().filter { info ->
                info.packageName == packageName ||
                    info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 ||
                    manager.getLaunchIntentForPackage(info.packageName) != null
            }.map { info ->
                BindingApp(info.packageName, manager.getApplicationLabel(info).toString())
            }
            val missing = bindings.filter { binding -> installed.none { it.packageName == binding.packageName } }
                .map { BindingApp(it.packageName, it.packageName) }
            // Keep this order until the next refresh, even when a link changes.
            (installed + missing).sortedWith(
                compareByDescending<BindingApp> { it.packageName in linkedPackages }
                    .thenBy(String.CASE_INSENSITIVE_ORDER, BindingApp::label),
            )
        }
        appsLoading = false
    }
    LaunchedEffect(profileId, profile?.contentSha256, profile?.contentPath, state.runMode, state.mihomoMode, refresh) {
        groupNames = emptyList()
        groupsLoading = true
        groupsFailed = false
        if (state.hasUsableMihomoProfile()) {
            val result = services.mihomoRuntime.refreshProxies(state)
            groupsFailed = result.isFailure
            if (result.isSuccess) groupNames = services.mihomoRuntime.state.value.proxies.groups
                .filter { !it.hidden && isMihomoProxyGroupSelectable(it) }.map { it.name }
        }
        groupsLoading = false
    }
    val labels = remember(apps) { apps.orEmpty().associate { it.packageName to it.label } }
    val visibleApps = remember(apps, query) {
        apps.orEmpty().filter {
            it.label.contains(query, true) || it.packageName.contains(query, true)
        }
    }
    LaunchedEffect(packageName, apps, visibleApps) {
        if (packageName == null || openedRequestedApp || apps == null) return@LaunchedEffect
        val index = visibleApps.indexOfFirst { it.packageName == packageName }
        if (index >= 0) {
            listState.scrollToItem(index + 1)
            editingApp = packageName
            openedRequestedApp = true
        }
    }
    AsteriskScaffold(topBar = {
        AsteriskSearchTopAppBar(
            query = query, onQueryChange = { query = it },
            placeholder = stringResource(R.string.app_proxy_groups_search),
            title = { Text(stringResource(R.string.app_proxy_groups_title)) },
            navigationIcon = {
                IconButton(onClick = { navigator.pop() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.common_back))
                }
            },
        )
    }) { innerPadding ->
        val listPadding = pageListPadding(pageContentPaddingWithCutout(innerPadding, padding, wide), bottomExtra = 16.dp)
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
                                if (enabled && !granted) showPermission = true
                                else update { it.copy(enableAppProxyGroupSelection = enabled) }
                            },
                            icon = Icons.Rounded.Apps,
                        )
                        SettingsActionRow(
                            title = stringResource(R.string.app_proxy_groups_permission),
                            icon = Icons.Rounded.Tune,
                            summary = stringResource(if (granted) R.string.app_proxy_groups_granted else R.string.app_proxy_groups_not_granted),
                            onClick = { showPermission = true },
                        )
                    }
                    Text(
                        stringResource(R.string.app_proxy_groups_scope,
                            profile?.name ?: stringResource(R.string.mihomo_dashboard_no_profile)),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    if (groupsLoading || apps == null) CircularProgressIndicator(Modifier.padding(12.dp))
                    if (groupsFailed) TextButton(onClick = { refresh++ }) {
                        Text(stringResource(R.string.common_retry))
                    }
                    if (!groupsLoading && groupNames.isEmpty()) Text(
                        stringResource(R.string.app_proxy_groups_no_groups), modifier = Modifier.padding(12.dp),
                    )
                }
                items(visibleApps, key = BindingApp::packageName) { app ->
                    val binding = bindings.firstOrNull { it.packageName == app.packageName }
                    val summary = when {
                        binding?.groupName == null -> stringResource(R.string.app_proxy_groups_no_link)
                        !groupsLoading && !groupsFailed && binding.groupName !in groupNames ->
                            stringResource(R.string.app_proxy_groups_missing, binding.groupName)
                        else -> binding.groupName
                    }
                    SettingsSectionCard(bottomPadding = 0.dp) {
                        SettingsActionRow(
                            title = app.label, summary = "${app.packageName}\n$summary",
                            summaryContent = {
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (binding?.groupName != null) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            },
                            icon = Icons.Rounded.Tune,
                            leadingContent = { AndroidAppIcon(app.packageName) },
                            enabled = profile != null && userSerial >= 0L,
                            onClick = { editingApp = app.packageName },
                        )
                    }
                }
            }
        }
    }
    if (showPermission) AlertDialog(
        onDismissRequest = { showPermission = false },
        title = { Text(stringResource(R.string.app_proxy_groups_permission)) },
        text = { Text(stringResource(R.string.app_proxy_groups_permission_explanation)) },
        confirmButton = { TextButton(onClick = {
            showPermission = false
            update { it.copy(enableAppProxyGroupSelection = true) }
            requestPermission()
        }) { Text(stringResource(R.string.app_proxy_groups_open_permission)) } },
        dismissButton = { TextButton(onClick = { showPermission = false }) { Text(stringResource(R.string.common_cancel)) } },
    )
    editingApp?.let { packageName ->
        var groupQuery by rememberSaveable(packageName) { mutableStateOf("") }
        val visibleGroups = remember(groupNames, groupQuery) {
            groupNames.filter { it.contains(groupQuery.trim(), ignoreCase = true) }
        }
        val binding = bindings.firstOrNull { it.packageName == packageName }
        fun save(group: String?) {
            val value = AppProxyGroupBinding(profileId, userSerial, packageName, group)
            update { it.copy(appProxyGroupBindings = if (group == null) {
                it.appProxyGroupBindings.filterNot { saved -> saved.hasSameKey(value) }
            } else it.appProxyGroupBindings.withBinding(value)) }
            editingApp = null
        }
        AlertDialog(
            onDismissRequest = { editingApp = null },
            title = { Text(labels[packageName] ?: packageName) },
            text = {
                Column(Modifier.heightIn(max = 360.dp)) {
                    AsteriskSearchField(
                        query = groupQuery,
                        onQueryChange = { groupQuery = it },
                        placeholder = stringResource(R.string.app_proxy_groups_search_groups),
                    )
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        GroupChoice(stringResource(R.string.app_proxy_groups_no_link), binding?.groupName == null) { save(null) }
                        visibleGroups.forEach { group -> GroupChoice(group, binding?.groupName == group) { save(group) } }
                        if (visibleGroups.isEmpty() && groupQuery.isNotBlank()) Text(
                            stringResource(R.string.app_proxy_groups_no_match),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editingApp = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun GroupChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp)) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, modifier = Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
