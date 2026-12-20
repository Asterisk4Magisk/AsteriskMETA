// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo

import ui.layout.CodeEditorFocusLayout
import ui.layout.rememberCodeEditorFocusState
import androidx.compose.foundation.layout.BoxWithConstraints
import ui.components.AsteriskCancelButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import ui.components.AsteriskOverflowMenuButton
import ui.components.AsteriskScaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import ui.components.AsteriskTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.DefaultMihomoOverrideScript
import app.DefaultMihomoOverrideScriptId
import app.DefaultMihomoProfileId
import app.LocalAppServices
import app.LocalAppStateStore
import app.LocalIsWideScreen
import app.LocalNavigator
import app.LocalUpdateAppState
import app.MihomoOverrideScriptState
import app.MihomoProfileState
import app.R
import app.collectAppState
import app.navigation.Route
import app.nextAvailableMihomoOverrideScriptId
import engine.mihomo.MihomoProfileEmptyErrorMessage
import engine.mihomo.MihomoProfileMissingErrorMessage
import engine.mihomo.MihomoProfileFactory
import engine.mihomo.MihomoProfileScriptDebugResult
import engine.mihomo.debugMihomoProfileScriptOverride
import engine.mihomo.effectiveRuleOverride
import features.settings.SettingsDropdownRow
import features.subscription.runtime.toMihomoFetchOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.clipboard.setPlainText
import ui.components.AsteriskCodeSearchHost
import ui.components.rememberAsteriskCodeSearchState
import ui.components.AsteriskCodePreviewDialog
import ui.components.AsteriskCodePreviewTabs
import ui.components.AsteriskCodeActionButton
import ui.components.AsteriskActionButton
import ui.components.AsteriskExpressiveCard
import ui.components.AsteriskExtendedFab
import ui.components.AsteriskListRow
import ui.components.WarningConfirmDialog
import ui.layout.EditorListItem
import ui.layout.EditorListPane
import ui.layout.LocalAdaptiveWindow
import ui.layout.pageContentPaddingWithCutout
import ui.layout.pageListPadding
import ui.layout.pageReadableWidth
import ui.layout.singleColumnPageWidth
import ui.text.formatTemplate
import ui.theme.AsteriskMotion
import ui.theme.ExpressiveShapeRole
import ui.icons.AsteriskIcons as Icons
import ui.theme.AsteriskShapeTokens

@Composable
fun MihomoOverrideScriptListPage(
    padding: PaddingValues,
) {
    val stateStore = LocalAppStateStore.current
    val appState by stateStore.collectAppState()
    val isWideScreen = LocalIsWideScreen.current
    val navigator = LocalNavigator.current
    val updateAppState = LocalUpdateAppState.current
    val services = LocalAppServices.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val transfer = rememberMihomoScriptImportOperation()
    val deletedMessage = stringResource(R.string.mihomo_override_script_deleted)
    val duplicateNameTemplate = stringResource(R.string.mihomo_override_script_duplicate_name)
    val importedMessage = stringResource(R.string.mihomo_override_script_imported)
    val updatedMessage = stringResource(R.string.mihomo_override_script_updated)
    val unchangedMessage = stringResource(R.string.mihomo_override_script_current)
    val changedMessage = stringResource(R.string.mihomo_override_script_changed)
    val updateAllResult = stringResource(R.string.mihomo_override_script_update_all_result)
    val updateAllCancelled = stringResource(R.string.mihomo_override_script_update_all_cancelled)
    val fallbackName = stringResource(R.string.mihomo_override_script_import_default_name)
    var showAddSheet by remember { mutableStateOf(false) }
    var pendingDeletion by remember { mutableStateOf<MihomoOverrideScriptState?>(null) }
    var pendingReplacement by remember { mutableStateOf<PendingMihomoScriptContentChange?>(null) }
    val hasUrlScripts = appState.mihomoOverrideScripts.any { it.sourceUrl != null }

    fun importFile() {
        transfer.start(MihomoScriptImportAction.ImportFile) {
            val uri = pickMihomoScriptFile(services.mihomoDocumentPicker) ?: return@start
            transfer.showReading()
            val imported = readMihomoScriptFile(context.contentResolver, uri, transfer::showValidating)
            val name = imported.name ?: fallbackName
            validateMihomoScriptImportSize(name, imported.content)
            updateAppState { it.withNewMihomoOverrideScript(name, imported.content) }
            services.tipNotifier.show(importedMessage)
        }
    }

    fun importReplacement(script: MihomoOverrideScriptState) {
        transfer.start(MihomoScriptImportAction.ReplaceFile) {
            val uri = pickMihomoScriptFile(services.mihomoDocumentPicker) ?: return@start
            transfer.showReading()
            val imported = readMihomoScriptFile(context.contentResolver, uri, transfer::showValidating)
            validateMihomoScriptImportSize(script.name, imported.content, script.sourceUrl)
            pendingReplacement = PendingMihomoScriptContentChange(script, imported.content)
        }
    }

    suspend fun downloadUpdate(script: MihomoOverrideScriptState): PendingMihomoScriptContentChange? {
        val url = parseMihomoScriptUrl(script.sourceUrl.orEmpty())
            ?: throw MihomoScriptImportException(R.string.mihomo_override_script_invalid_url)
        val fetchOptions = stateStore.state.value.toMihomoFetchOptions(script.updateViaProxy)
        val incoming = downloadMihomoScript(url, fetchOptions, transfer::showValidating)
        validateMihomoScriptImportSize(script.name, incoming.content, script.sourceUrl)
        return if (incoming.content == script.content) null else PendingMihomoScriptContentChange(script, incoming.content)
    }

    fun applyContentChange(change: PendingMihomoScriptContentChange): Boolean {
        var applied = false
        val original = change.original
        updateAppState { state ->
            val current = state.mihomoOverrideScripts.firstOrNull { it.id == original.id }
            if (current != original) return@updateAppState state
            applied = true
            state.copy(
                mihomoOverrideScripts = state.mihomoOverrideScripts.map { script ->
                    if (script.id == original.id) script.copy(content = change.content) else script
                },
            )
        }
        return applied
    }

    fun fetchUpdate(script: MihomoOverrideScriptState) {
        transfer.start(MihomoScriptImportAction.UpdateUrl, R.string.mihomo_override_script_downloading) {
            val update = downloadUpdate(script)
            currentCoroutineContext().ensureActive()
            val message = when {
                update == null -> unchangedMessage
                applyContentChange(update) -> updatedMessage
                else -> changedMessage
            }
            services.tipNotifier.show(message)
        }
    }

    fun confirmContentChange(change: PendingMihomoScriptContentChange) {
        val applied = applyContentChange(change)
        scope.launch { services.tipNotifier.show(if (applied) updatedMessage else changedMessage) }
    }

    fun updateAllScripts() {
        val scripts = stateStore.state.value.mihomoOverrideScripts.filter { it.sourceUrl != null }
        if (scripts.isEmpty()) return
        transfer.start(MihomoScriptImportAction.UpdateAllUrls, R.string.mihomo_override_script_downloading) {
            var updated = 0
            var unchanged = 0
            var failed = 0
            try {
                scripts.forEachIndexed { index, script ->
                    currentCoroutineContext().ensureActive()
                    transfer.showBatchDownload(script.name, index + 1, scripts.size)
                    try {
                        val update = downloadUpdate(script)
                        currentCoroutineContext().ensureActive()
                        when {
                            update == null -> unchanged += 1
                            applyContentChange(update) -> updated += 1
                            else -> failed += 1
                        }
                    } catch (_: MihomoScriptImportException) {
                        currentCoroutineContext().ensureActive()
                        failed += 1
                    }
                }
                services.tipNotifier.show(
                    updateAllResult.formatTemplate(
                        "updatedCount" to updated,
                        "unchangedCount" to unchanged,
                        "failedCount" to failed,
                    ),
                )
            } catch (error: CancellationException) {
                withContext(NonCancellable) {
                    services.tipNotifier.show(
                        updateAllCancelled.formatTemplate(
                            "updatedCount" to updated,
                            "unchangedCount" to unchanged,
                            "failedCount" to failed,
                            "remainingCount" to scripts.size - updated - unchanged - failed,
                        ),
                    )
                }
                throw error
            }
        }
    }

    fun deleteScript(script: MihomoOverrideScriptState) {
        updateAppState { state ->
            state.copy(
                mihomoOverrideScripts = state.mihomoOverrideScripts.filterNot { item -> item.id == script.id },
                mihomoProfiles = state.mihomoProfiles.map { profile ->
                    if (profile.overrideScriptId == script.id) {
                        profile.copy(overrideScriptId = DefaultMihomoOverrideScriptId)
                    } else {
                        profile
                    }
                },
            )
        }
        scope.launch {
            services.tipNotifier.show(deletedMessage)
        }
    }

    fun duplicateScript(script: MihomoOverrideScriptState) {
        updateAppState { state ->
            val nextId = state.nextAvailableMihomoOverrideScriptId()
            state.copy(
                mihomoOverrideScripts = state.mihomoOverrideScripts + script.copy(
                    id = nextId,
                    name = duplicateNameTemplate.formatTemplate("name" to script.name),
                ),
                nextMihomoOverrideScriptId = nextId + 1,
            )
        }
    }

    AsteriskScaffold(
        topBar = {
            AsteriskTopAppBar(
                title = { Text(stringResource(R.string.mihomo_override_scripts_title)) },
                navigationIcon = {
                    IconButton(onClick = { navigator.pop() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = ::updateAllScripts,
                        enabled = hasUrlScripts && transfer.stage == null,
                    ) {
                        Icon(Icons.Rounded.Sync, stringResource(R.string.common_update))
                    }
                },
            )
        },
        floatingActionButton = {
            AsteriskExtendedFab(
                onClick = { showAddSheet = true },
                icon = Icons.Rounded.Add,
                text = stringResource(R.string.mihomo_override_script_add),
            )
        },
    ) { innerPadding ->
        val contentPadding = pageContentPaddingWithCutout(
            innerPadding = innerPadding,
            outerPadding = padding,
            isWideScreen = isWideScreen,
        )
        val scripts = appState.mihomoOverrideScripts
        val useTwoColumns = scripts.size > 1 && LocalAdaptiveWindow.current.showTwoColumns &&
            LocalDensity.current.fontScale <= 1.3f
        val pageWidth = if (useTwoColumns) Modifier.pageReadableWidth() else Modifier.singleColumnPageWidth()
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (useTwoColumns) 2 else 1),
            modifier = pageWidth.fillMaxSize(),
            contentPadding = pageListPadding(contentPadding, bottomExtra = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (scripts.isEmpty()) {
                item(key = "script_empty", contentType = "empty") {
                    MihomoOverrideScriptEmptyState()
                }
            } else {
                items(
                    items = scripts,
                    key = { script -> script.id },
                ) { script ->
                    MihomoOverrideScriptCard(
                        script = script,
                        inGrid = useTwoColumns,
                        referenceCount = appState.mihomoProfiles.count { profile ->
                            profile.overrideScriptId == script.id
                        },
                        onEdit = { navigator.push(Route.MihomoOverrideScriptEdit(script.id)) },
                        onReplace = { importReplacement(script) },
                        onDuplicate = { duplicateScript(script) },
                        onDelete = { pendingDeletion = script },
                        onUpdate = script.sourceUrl?.let { { fetchUpdate(script) } },
                    )
                }
            }
        }
        MihomoOverrideScriptAddSheet(
            show = showAddSheet,
            onDismiss = { showAddSheet = false },
            onManual = {
                showAddSheet = false
                navigator.push(Route.MihomoOverrideScriptEdit(draftId = System.nanoTime()))
            },
            onFile = {
                showAddSheet = false
                importFile()
            },
            onUrl = {
                showAddSheet = false
                navigator.push(Route.MihomoOverrideScriptUrlImport)
            },
        )
        MihomoScriptImportDialogs(transfer)
        pendingReplacement?.let { replacement ->
            AlertDialog(
                onDismissRequest = { pendingReplacement = null },
                title = { Text(stringResource(R.string.mihomo_override_script_replace_title)) },
                text = {
                    Text(stringResource(R.string.mihomo_override_script_replace_message, replacement.original.name))
                },
                dismissButton = { AsteriskCancelButton(onClick = { pendingReplacement = null }) },
                confirmButton = {
                    AsteriskActionButton(
                        text = stringResource(R.string.common_replace),
                        icon = Icons.Rounded.FileUpload,
                        onClick = {
                            pendingReplacement = null
                            confirmContentChange(replacement)
                        },
                    )
                },
            )
        }
        pendingDeletion?.let { script ->
            val referenceCount = appState.mihomoProfiles.count { profile ->
                profile.overrideScriptId == script.id
            }
            AlertDialog(
                onDismissRequest = { pendingDeletion = null },
                title = { Text(stringResource(R.string.mihomo_override_script_delete_title)) },
                text = {
                    Text(
                        pluralStringResource(
                            R.plurals.mihomo_override_script_delete_message,
                            referenceCount,
                            script.name,
                            referenceCount,
                        ),
                    )
                },
                dismissButton = {
                    AsteriskCancelButton(
                        onClick = { pendingDeletion = null },
                    )
                },
                confirmButton = {
                    AsteriskActionButton(
                        text = stringResource(R.string.common_delete),
                        icon = Icons.Rounded.Delete,
                        onClick = {
                            pendingDeletion = null
                            deleteScript(script)
                        },
                    )
                },
            )
        }
    }
}

private data class PendingMihomoScriptContentChange(val original: MihomoOverrideScriptState, val content: String)

@Composable
private fun MihomoOverrideScriptEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Icon(
                imageVector = Icons.Rounded.Code,
                contentDescription = null,
                modifier = Modifier.padding(18.dp).size(32.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Text(
            text = stringResource(R.string.common_empty),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.mihomo_override_script_empty_summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MihomoOverrideScriptCard(
    script: MihomoOverrideScriptState,
    inGrid: Boolean,
    referenceCount: Int,
    onEdit: () -> Unit,
    onReplace: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onUpdate: (() -> Unit)?,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val lineCount = remember(script.content) { script.content.count { it == '\n' } + 1 }
    val typography = MaterialTheme.typography
    val minHeight = if (inGrid) {
        with(LocalDensity.current) {
            val textHeight = typography.titleMedium.lineHeight.toDp() * 2 + typography.bodySmall.lineHeight.toDp()
            maxOf(84.dp, textHeight + 16.dp)
        }
    } else {
        66.dp
    }
    AsteriskExpressiveCard(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        role = ExpressiveShapeRole.ContentCard,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = minHeight)
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Code,
                    contentDescription = null,
                    modifier = Modifier.padding(10.dp).size(22.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = script.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (inGrid) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        script.sourceUrl?.let { stringResource(R.string.mihomo_profile_url) },
                        pluralStringResource(
                            R.plurals.mihomo_override_script_profile_count,
                            referenceCount,
                            referenceCount,
                        ),
                        pluralStringResource(
                            R.plurals.mihomo_override_script_line_count,
                            lineCount,
                            lineCount,
                        ),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Box {
                AsteriskOverflowMenuButton(
                    onClick = { menuExpanded = true },
                    contentDescription = stringResource(R.string.mihomo_override_script_actions),
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_edit)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    if (onUpdate != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.common_update)) },
                            leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onUpdate()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_replace)) },
                        leadingIcon = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onReplace()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_copy)) },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDuplicate()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_delete)) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun MihomoOverrideScriptEditPage(
    padding: PaddingValues,
    scriptId: Int,
) {
    val appState by LocalAppStateStore.current.collectAppState()
    val isWideScreen = LocalIsWideScreen.current
    val navigator = LocalNavigator.current
    val updateAppState = LocalUpdateAppState.current
    val services = LocalAppServices.current
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var activeScriptId by rememberSaveable { mutableIntStateOf(scriptId) }
    val isNew = activeScriptId <= DefaultMihomoOverrideScriptId
    val targetScript = remember(appState.mihomoOverrideScripts, activeScriptId) {
        appState.mihomoOverrideScripts.firstOrNull { script -> script.id == activeScriptId }
    }
    val title = stringResource(
        if (isNew) {
            R.string.common_new
        } else {
            R.string.mihomo_override_script_edit
        },
    )
    val nameRequiredMessage = stringResource(R.string.mihomo_override_script_name_required)
    val nameState = key(activeScriptId) {
        rememberTextFieldState(initialText = targetScript?.name.orEmpty())
    }
    val savedSourceUrl = targetScript?.sourceUrl
    val sourceUrlState = key(activeScriptId) {
        rememberTextFieldState(initialText = savedSourceUrl.orEmpty())
    }
    var urlSubmitted by rememberSaveable(activeScriptId) { mutableStateOf(false) }
    var showHttpWarning by rememberSaveable(activeScriptId) { mutableStateOf(false) }
    var updateViaProxy by rememberSaveable(targetScript?.id) {
        mutableStateOf(targetScript?.updateViaProxy ?: false)
    }
    val scriptEditorState = remember(targetScript?.id, isNew) {
        MihomoCodeEditorState(targetScript?.content ?: DefaultMihomoOverrideScript)
    }
    var pendingSwitchId by rememberSaveable { mutableStateOf<Int?>(null) }
    var debugRunning by remember { mutableStateOf(false) }
    var debugResult by remember { mutableStateOf<MihomoProfileScriptDebugResult?>(null) }
    var debugProfileId by remember {
        mutableIntStateOf(
            appState.mihomoProfiles.firstOrNull { profile ->
                profile.id == appState.selectedMihomoProfileId
            }?.id ?: appState.mihomoProfiles.firstOrNull()?.id ?: DefaultMihomoProfileId,
        )
    }
    val copiedMessage = stringResource(R.string.logs_copied_to_clipboard)

    fun saveScript(allowPlainHttp: Boolean = false) {
        val cleanName = nameState.text.toString().trim()
        if (cleanName.isBlank()) {
            scope.launch { services.tipNotifier.show(nameRequiredMessage) }
            return
        }
        val canSave = isNew || targetScript != null
        if (!canSave) return
        val sourceUri = if (savedSourceUrl != null) {
            urlSubmitted = true
            parseMihomoScriptUrl(sourceUrlState.text.toString()) ?: return
        } else {
            null
        }
        val sourceUrl = sourceUri?.toString()
        val scriptContent = scriptEditorState.snapshotText()
        if (sourceUri != null && sourceUrl != savedSourceUrl) {
            try {
                validateMihomoScriptImportSize(cleanName, scriptContent, sourceUrl)
            } catch (error: MihomoScriptImportException) {
                val message = error.messageArgument?.let { resources.getString(error.messageId, it) }
                    ?: resources.getString(error.messageId)
                scope.launch { services.tipNotifier.show(message) }
                return
            }
            if (!allowPlainHttp && sourceUri.scheme.equals("http", ignoreCase = true)) {
                showHttpWarning = true
                return
            }
        }
        val editedScriptId = targetScript?.id
        updateAppState { state ->
            if (isNew) {
                val scriptId = state.nextAvailableMihomoOverrideScriptId()
                val savedScript = MihomoOverrideScriptState(
                    id = scriptId,
                    name = cleanName,
                    content = scriptContent,
                )
                state.copy(
                    mihomoOverrideScripts = state.mihomoOverrideScripts + savedScript,
                    nextMihomoOverrideScriptId = scriptId + 1,
                )
            } else {
                state.copy(
                    mihomoOverrideScripts = state.mihomoOverrideScripts.map { script ->
                        if (script.id == editedScriptId) {
                            script.copy(
                                name = cleanName,
                                content = scriptContent,
                                sourceUrl = sourceUrl,
                                updateViaProxy = sourceUrl != null && updateViaProxy,
                            )
                        } else {
                            script
                        }
                    },
                )
            }
        }
        navigator.pop()
    }
    val rawDebugProfileMessage = stringResource(R.string.mihomo_override_script_debug_raw_profile)
    fun runScriptDebug() {
        if (debugRunning) return
        val profile = appState.mihomoProfiles.firstOrNull { item -> item.id == debugProfileId }
        if (profile == null) {
            debugResult = MihomoProfileScriptDebugResult(error = MihomoProfileMissingErrorMessage)
            return
        }
        if (!profile.hasContent) {
            debugResult = MihomoProfileScriptDebugResult(error = MihomoProfileEmptyErrorMessage)
            return
        }
        if (profile.disableOverrides) {
            // A raw profile never runs a script, so a result here would describe nothing real.
            debugResult = MihomoProfileScriptDebugResult(error = rawDebugProfileMessage)
            return
        }
        scope.launch {
            debugRunning = true
            debugResult = null
            val scriptContent = scriptEditorState.snapshotText()
            val debugAppState = appState
            try {
                debugResult = withContext(Dispatchers.Default) {
                    val rawProfile = services.mihomoProfileContentStore.read(profile)
                    debugMihomoProfileScriptOverride(
                        rawProfileContent = rawProfile,
                        scriptContent = scriptContent,
                        // The script runs after the profile's saved rule override, as in a real compile.
                        ruleOverride = profile.effectiveRuleOverride(),
                        // The output shows what the core would receive in the current run mode.
                        managedStage = MihomoProfileFactory.managedStage(context.applicationContext, debugAppState),
                    )
                }
            } finally {
                debugRunning = false
            }
        }
    }

    val codeSearch = rememberAsteriskCodeSearchState()
    val editorFocus = rememberCodeEditorFocusState(
        editorFocused = scriptEditorState.isFocused,
        clearEditorFocus = codeSearch::clearEditorFocus,
        searchActive = codeSearch.active,
    )

    fun switchToScript(targetId: Int) {
        pendingSwitchId = null
        if (appState.mihomoOverrideScripts.none { it.id == targetId }) return
        codeSearch.close()
        editorFocus.exit()
        activeScriptId = targetId
    }

    fun requestScriptSwitch(targetId: Int) {
        if (targetId == activeScriptId) return
        val dirty = nameState.text.toString() != targetScript?.name.orEmpty() ||
            sourceUrlState.text.toString().trim() != savedSourceUrl.orEmpty() ||
            updateViaProxy != (targetScript?.updateViaProxy ?: false) ||
            scriptEditorState.snapshotText() != (targetScript?.content ?: DefaultMihomoOverrideScript)
        if (dirty) {
            pendingSwitchId = targetId
        } else {
            switchToScript(targetId)
        }
    }

    val currentScriptSwitch by rememberUpdatedState { targetId: Int -> requestScriptSwitch(targetId) }
    val scriptEntries = remember(appState.mihomoOverrideScripts) {
        appState.mihomoOverrideScripts.map { EditorListItem(it.id, it.name) }
    }
    AsteriskCodeSearchHost(
        state = codeSearch,
        modifier = Modifier.fillMaxSize(),
        enabled = isNew || targetScript != null,
        editorTools = { searchButton ->
            searchButton()
            MihomoCodeFormatButton(scriptEditorState, MihomoCodeLanguage.JavaScript)
        },
    ) { _, editorModifier, backdrop ->
        AsteriskScaffold(
            backdrop = backdrop,
            topBar = {
                AsteriskTopAppBar(
                    title = { Text(title, maxLines = 1) },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                when {
                                    codeSearch.active -> codeSearch.close()
                                    editorFocus.expanded -> editorFocus.exit()
                                    else -> navigator.pop()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.common_back),
                            )
                        }
                    },
                    actions = {
                        AsteriskCodeActionButton(
                            icon = Icons.Rounded.BugReport,
                            label = stringResource(
                                if (debugRunning) R.string.mihomo_override_script_debug_running
                                else R.string.mihomo_override_script_debug_run,
                            ),
                            onClick = ::runScriptDebug,
                            loading = debugRunning,
                        )
                        AsteriskCodeActionButton(
                            icon = Icons.Rounded.Save,
                            label = stringResource(R.string.common_save),
                            onClick = { saveScript() },
                        )
                    },
                )
            },
        ) { innerPadding ->
            val contentPadding = pageContentPaddingWithCutout(
                innerPadding = innerPadding,
                outerPadding = padding,
                isWideScreen = isWideScreen,
            )

            EditorListPane(
                title = stringResource(R.string.mihomo_override_scripts_title),
                entries = scriptEntries,
                selectedId = targetScript?.id,
                padding = contentPadding,
                show = !editorFocus.expanded,
                animateFocusLayout = true,
                onSelect = { targetId -> currentScriptSwitch(targetId) },
                selectionEnabled = !debugRunning,
            ) {
                val editorPadding = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 12.dp)
                if (!isNew && targetScript == null) {
                    Box(
                        modifier = editorPadding,
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.mihomo_profile_missing),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    key(targetScript?.id, isNew) {
                        CodeEditorFocusLayout(
                            expanded = editorFocus.expanded,
                            modifier = editorPadding.consumeWindowInsets(contentPadding),
                            supportingContent = {
                                OutlinedTextField(
                                    shape = AsteriskShapeTokens.InnerContainer,
                                    state = nameState,
                                    label = { Text(stringResource(R.string.mihomo_override_script_name)) },
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                )
                                if (savedSourceUrl != null) {
                                    MihomoScriptUrlField(
                                        state = sourceUrlState,
                                        invalidUrl = urlSubmitted && parseMihomoScriptUrl(sourceUrlState.text.toString()) == null,
                                        modifier = Modifier.padding(bottom = 12.dp),
                                    )
                                    MihomoUpdateViaProxyOption(
                                        checked = updateViaProxy,
                                        onCheckedChange = { updateViaProxy = it },
                                        modifier = Modifier.padding(bottom = 12.dp),
                                    )
                                }
                                DebugProfileSelector(
                                    profiles = appState.mihomoProfiles,
                                    selectedProfileId = debugProfileId,
                                    onSelectedProfileIdChange = { debugProfileId = it },
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                )
                            },
                        ) { modifier ->
                            JavaScriptCodeEditor(
                                state = scriptEditorState,
                                showFormatButton = false,
                                searchState = codeSearch,
                                modifier = modifier.then(editorModifier),
                            )
                        }
                    }
                }
            }
            MihomoHttpSourceWarningDialog(
                show = showHttpWarning,
                title = R.string.mihomo_override_script_http_warning_title,
                message = R.string.mihomo_override_script_http_warning_save_message,
                confirmText = R.string.common_save,
                onDismissRequest = { showHttpWarning = false },
                onConfirm = {
                    showHttpWarning = false
                    saveScript(allowPlainHttp = true)
                },
            )
            MihomoOverrideScriptDebugDialog(
                result = debugResult,
                onDismissRequest = { debugResult = null },
                onCopy = { report ->
                    scope.launch {
                        clipboard.setPlainText(report)
                        services.tipNotifier.show(copiedMessage)
                    }
                },
            )
        }
    }
    pendingSwitchId?.let { targetId ->
        WarningConfirmDialog(
            show = true,
            title = stringResource(R.string.editor_switch_unsaved_title),
            summary = stringResource(R.string.editor_switch_unsaved_message),
            dismissText = stringResource(R.string.editor_switch_cancel),
            confirmText = stringResource(R.string.editor_switch_discard),
            onDismissRequest = { pendingSwitchId = null },
            onConfirm = { switchToScript(targetId) },
        )
    }
}

@Composable
private fun DebugProfileSelector(
    profiles: List<MihomoProfileState>,
    selectedProfileId: Int,
    onSelectedProfileIdChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (profiles.isEmpty()) {
        AsteriskListRow(
            title = stringResource(R.string.mihomo_override_script_debug_profile),
            horizontalPadding = 0.dp,
            summary = stringResource(R.string.mihomo_override_script_debug_profile_none),
            leadingIcon = Icons.Rounded.Description,
            enabled = false,
            modifier = modifier,
        )
        return
    }
    val selectedIndex = profiles.indexOfFirst { profile -> profile.id == selectedProfileId }.coerceAtLeast(0)
    val rawProfileLabel = stringResource(R.string.mihomo_profile_raw_chip)
    SettingsDropdownRow(
        title = stringResource(R.string.mihomo_override_script_debug_profile),
        horizontalPadding = 0.dp,
        icon = Icons.Rounded.Description,
        items = profiles.map { profile ->
            if (profile.disableOverrides) "${profile.name} · $rawProfileLabel" else profile.name
        },
        selectedIndex = selectedIndex,
        onSelectedIndexChange = { index -> onSelectedProfileIdChange(profiles[index].id) },
        modifier = modifier,
    )
}

@Composable
private fun MihomoOverrideScriptDebugDialog(
    result: MihomoProfileScriptDebugResult?,
    onDismissRequest: () -> Unit,
    onCopy: (String) -> Unit,
) {
    if (result == null) return
    var showOutput by remember(result) { mutableStateOf(false) }
    val consoleText = result.logs.takeIf(List<*>::isNotEmpty)
        ?.joinToString(separator = "\n") { log -> "[${log.level}] ${log.message}" }
        ?: stringResource(R.string.mihomo_override_script_debug_no_logs)
    val outputText = result.outputYaml?.takeIf(String::isNotBlank)
        ?: stringResource(R.string.mihomo_override_script_debug_no_output)
    val outputEditorState = remember(result, outputText) {
        MihomoCodeEditorState().also { state ->
            state.replaceText(outputText, placeCursorAtEnd = false)
        }
    }
    val outputFocus = rememberCodeEditorFocusState(
        editorFocused = outputEditorState.isFocused,
        clearEditorFocus = outputEditorState::clearFocus,
    )
    val outputEffectsMotion = AsteriskMotion.fastEffects<Float>()
    val hasDiagnostics = !result.error.isNullOrBlank() || result.summary != null

    AsteriskCodePreviewDialog(
        title = stringResource(R.string.mihomo_override_script_debug_title),
        onDismissRequest = onDismissRequest,
        searchAvailable = showOutput,
        keepSearchButtonVisible = true,
        focusState = outputFocus,
        actions = {
            AsteriskCodeActionButton(
                icon = Icons.Rounded.ContentCopy,
                label = stringResource(R.string.mihomo_override_script_debug_copy),
                onClick = {
                    onCopy(
                        result.toClipboardReport(
                            outputText = outputEditorState.snapshotText()
                                .takeUnless { result.outputYaml.isNullOrBlank() && it == outputText }.orEmpty(),
                        ),
                    )
                },
            )
        },
        topBarContent = {
            AsteriskCodePreviewTabs(
                showOutput = showOutput,
                onShowOutputChange = { showOutput = it },
                consoleLabel = stringResource(R.string.mihomo_override_script_debug_logs),
                outputLabel = stringResource(R.string.mihomo_override_script_debug_output),
            )
        },
    ) { searchState, editorModifier ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
        ) {
            val diagnosticsMaxHeight = maxHeight * 0.35f
            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = !outputFocus.expanded,
                    enter = AsteriskMotion.contentEnter(),
                    exit = AsteriskMotion.contentExit(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .padding(bottom = if (hasDiagnostics) 8.dp else 0.dp)
                            .heightIn(max = diagnosticsMaxHeight)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        result.error?.takeIf(String::isNotBlank)?.let { error ->
                            DebugSection(
                                title = stringResource(R.string.mihomo_override_script_debug_error),
                                body = error,
                                error = true,
                            )
                        }
                        result.summary?.let { summary ->
                            val title = stringResource(R.string.mihomo_override_script_debug_summary_title)
                            val details = stringResource(
                                R.string.mihomo_override_script_debug_summary,
                                summary.inputProxyCount,
                                summary.outputProxyCount,
                                summary.inputProxyGroupCount,
                                summary.outputProxyGroupCount,
                                summary.inputRuleCount,
                                summary.outputRuleCount,
                            )
                            Text(
                                text = "$title · $details",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = if (!result.error.isNullOrBlank()) 8.dp else 0.dp),
                            )
                        }
                    }
                }
                AnimatedContent(
                    targetState = showOutput,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    transitionSpec = AsteriskMotion.fadeThrough(outputEffectsMotion),
                    contentAlignment = Alignment.TopStart,
                    label = "script-debug-output",
                ) { showingOutput ->
                    if (showingOutput) {
                        YamlCodeEditor(
                            state = outputEditorState,
                            showFormatButton = false,
                            searchState = searchState,
                            modifier = Modifier.fillMaxSize().then(editorModifier),
                        )
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            SelectionContainer {
                                Text(
                                    text = consoleText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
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
private fun DebugSection(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (error) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (error) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = if (error) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun MihomoProfileScriptDebugResult.toClipboardReport(
    outputText: String = outputYaml.orEmpty(),
): String {
    return buildString {
        appendLine(if (success) "Script debug: success" else "Script debug: failed")
        error?.takeIf(String::isNotBlank)?.let { error ->
            appendLine()
            appendLine("Error:")
            appendLine(error)
        }
        summary?.let { summary ->
            appendLine()
            appendLine("Summary:")
            appendLine("proxies: ${summary.inputProxyCount} -> ${summary.outputProxyCount}")
            appendLine("proxy-groups: ${summary.inputProxyGroupCount} -> ${summary.outputProxyGroupCount}")
            appendLine("rules: ${summary.inputRuleCount} -> ${summary.outputRuleCount}")
        }
        appendLine()
        appendLine("Console:")
        if (logs.isEmpty()) {
            appendLine("(empty)")
        } else {
            logs.forEach { log -> appendLine("[${log.level}] ${log.message}") }
        }
        outputText.takeIf(String::isNotBlank)?.let { output ->
            appendLine()
            appendLine("Final YAML:")
            appendLine(output)
        }
    }
}
