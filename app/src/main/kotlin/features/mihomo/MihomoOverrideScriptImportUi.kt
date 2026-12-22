// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.AppState
import app.LocalAppServices
import app.LocalAppStateStore
import app.LocalIsWideScreen
import app.LocalNavigator
import app.LocalUpdateAppState
import app.MihomoOverrideScriptState
import app.R
import app.nextAvailableMihomoOverrideScriptId
import features.subscription.runtime.toMihomoFetchOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import ui.components.AsteriskActionButton
import ui.components.AsteriskCancelButton
import ui.components.AsteriskCodeActionButton
import ui.components.AsteriskModalBottomSheet
import ui.components.sheetBottomInsetPadding
import ui.components.AsteriskScaffold
import ui.components.AsteriskTopAppBar
import ui.icons.AsteriskIcons as Icons
import ui.layout.pageContentPaddingWithCutout
import ui.layout.pageReadableWidth
import ui.layout.rememberPageGutter
import ui.theme.AsteriskShapeTokens

internal fun AppState.withNewMihomoOverrideScript(
    name: String,
    content: String,
    sourceUrl: String? = null,
    updateViaProxy: Boolean = false,
): AppState {
    val id = nextAvailableMihomoOverrideScriptId()
    return copy(
        mihomoOverrideScripts = mihomoOverrideScripts + MihomoOverrideScriptState(
            id = id,
            name = name,
            content = content,
            sourceUrl = sourceUrl,
            updateViaProxy = updateViaProxy,
        ),
        nextMihomoOverrideScriptId = id + 1,
    )
}

@Composable
internal fun MihomoOverrideScriptAddSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onManual: () -> Unit,
    onFile: () -> Unit,
    onUrl: () -> Unit,
) {
    AsteriskModalBottomSheet(show = show, onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .sheetBottomInsetPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.mihomo_override_scripts_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            )
            MihomoImportOption(
                title = stringResource(R.string.common_new),
                summary = stringResource(R.string.mihomo_override_script_add_manual_summary),
                icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = onManual,
            )
            MihomoImportOption(
                title = stringResource(R.string.mihomo_profile_add_file),
                summary = stringResource(R.string.mihomo_override_script_add_file_summary),
                icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                onClick = onFile,
            )
            MihomoImportOption(
                title = stringResource(R.string.mihomo_profile_add_url),
                summary = stringResource(R.string.mihomo_override_script_add_url_summary),
                icon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                onClick = onUrl,
            )
        }
    }
}

@Composable
internal fun MihomoOverrideScriptUrlImportPage(padding: PaddingValues) {
    val navigator = LocalNavigator.current
    val updateAppState = LocalUpdateAppState.current
    val stateStore = LocalAppStateStore.current
    val services = LocalAppServices.current
    val isWideScreen = LocalIsWideScreen.current
    val focusManager = LocalFocusManager.current
    val transfer = rememberMihomoScriptImportOperation()
    val name = rememberTextFieldState()
    val url = rememberTextFieldState()
    var submitted by rememberSaveable { mutableStateOf(false) }
    var showHttpWarning by rememberSaveable { mutableStateOf(false) }
    var updateViaProxy by rememberSaveable { mutableStateOf(false) }
    val invalidUrl = submitted && parseMihomoScriptUrl(url.text.toString()) == null
    val importing = transfer.stage != null
    val fallbackName = stringResource(R.string.mihomo_override_script_import_default_name)
    val importedMessage = stringResource(R.string.mihomo_override_script_imported)

    fun importUrl(allowPlainHttp: Boolean = false) {
        submitted = true
        val source = parseMihomoScriptUrl(url.text.toString()) ?: return
        focusManager.clearFocus()
        if (!allowPlainHttp && source.scheme.equals("http", ignoreCase = true)) {
            showHttpWarning = true
            return
        }
        val requestedName = name.text.toString().trim()
        val sourceUrl = source.toString()
        val useProxy = updateViaProxy
        transfer.start(MihomoScriptImportAction.ImportUrl, R.string.mihomo_override_script_downloading) {
            val fetchOptions = stateStore.state.value.toMihomoFetchOptions(useProxy)
            val imported = downloadMihomoScript(source, fetchOptions, transfer::showValidating)
            val scriptName = requestedName.ifEmpty { imported.name ?: fallbackName }
            validateMihomoScriptImportSize(scriptName, imported.content, sourceUrl)
            updateAppState { it.withNewMihomoOverrideScript(scriptName, imported.content, sourceUrl, useProxy) }
            services.tipNotifier.show(importedMessage)
            navigator.pop()
        }
    }

    AsteriskScaffold(
        topBar = {
            AsteriskTopAppBar(
                title = { Text(stringResource(R.string.mihomo_override_script_import_url)) },
                navigationIcon = {
                    IconButton(onClick = { navigator.pop() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.common_back))
                    }
                },
                actions = {
                    AsteriskCodeActionButton(
                        icon = Icons.Rounded.FileDownload,
                        label = stringResource(R.string.mihomo_override_script_import_action),
                        onClick = { importUrl() },
                        enabled = !importing,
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
        Column(
            modifier = Modifier
                .pageReadableWidth(maxWidth = 800.dp)
                .fillMaxSize()
                .padding(contentPadding)
                .consumeWindowInsets(contentPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = rememberPageGutter())
                .padding(top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                state = name,
                enabled = !importing,
                label = { Text(stringResource(R.string.mihomo_override_script_name)) },
                placeholder = { Text(stringResource(R.string.mihomo_override_script_name_placeholder)) },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                shape = AsteriskShapeTokens.InnerContainer,
                modifier = Modifier.fillMaxWidth(),
            )
            MihomoScriptUrlField(
                state = url,
                invalidUrl = invalidUrl,
                enabled = !importing,
            )
            MihomoUpdateViaProxyOption(
                checked = updateViaProxy,
                onCheckedChange = { updateViaProxy = it },
                enabled = !importing,
            )
        }
        MihomoHttpSourceWarningDialog(
            show = showHttpWarning,
            title = R.string.mihomo_override_script_http_warning_title,
            message = R.string.mihomo_override_script_http_warning_message,
            confirmText = R.string.mihomo_override_script_http_warning_confirm,
            onDismissRequest = { showHttpWarning = false },
            onConfirm = {
                showHttpWarning = false
                importUrl(allowPlainHttp = true)
            },
        )
        MihomoScriptImportDialogs(transfer)
    }
}

@Composable
internal fun MihomoScriptUrlField(
    state: TextFieldState,
    invalidUrl: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        state = state,
        enabled = enabled,
        label = { Text(stringResource(R.string.mihomo_profile_url)) },
        supportingText = if (invalidUrl) {
            { Text(stringResource(R.string.mihomo_override_script_invalid_url)) }
        } else {
            null
        },
        isError = invalidUrl,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        shape = AsteriskShapeTokens.InnerContainer,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
internal fun rememberMihomoScriptImportOperation(): MihomoScriptImportOperation {
    val scope = rememberCoroutineScope()
    return remember(scope) { MihomoScriptImportOperation(scope) }
}

internal enum class MihomoScriptImportAction(
    @StringRes val progressTitle: Int,
    @StringRes val failureTitle: Int,
    val opensFilePicker: Boolean = false,
) {
    ImportFile(
        R.string.mihomo_override_script_import_in_progress,
        R.string.mihomo_override_script_import_failed,
        opensFilePicker = true,
    ),
    ImportUrl(
        R.string.mihomo_override_script_import_in_progress,
        R.string.mihomo_override_script_import_failed,
    ),
    UpdateUrl(
        R.string.mihomo_override_script_update_in_progress,
        R.string.mihomo_override_script_update_failed,
    ),
    UpdateAllUrls(
        R.string.mihomo_override_script_update_all_in_progress,
        R.string.mihomo_override_script_update_failed,
    ),
    ReplaceFile(
        R.string.mihomo_override_script_replace_in_progress,
        R.string.mihomo_override_script_replace_failed,
        opensFilePicker = true,
    ),
}

internal class MihomoScriptImportOperation(private val scope: CoroutineScope) {
    var action by mutableStateOf<MihomoScriptImportAction?>(null)
        private set
    var stage by mutableStateOf<Int?>(null)
        private set
    var batchProgress by mutableStateOf<BatchProgress?>(null)
        private set
    var failure by mutableStateOf<Failure?>(null)
        private set
    var cancelling by mutableStateOf(false)
        private set
    private var job: Job? = null

    fun start(
        importAction: MihomoScriptImportAction,
        @StringRes initialStage: Int? = null,
        operation: suspend () -> Unit,
    ) {
        if (job != null) return
        failure = null
        action = importAction
        stage = initialStage
        job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                operation()
            } catch (error: MihomoScriptImportException) {
                if (job === coroutineContext.job && coroutineContext.job.isActive) {
                    failure = Failure(error) { start(importAction, initialStage, operation) }
                }
            } finally {
                if (job === coroutineContext.job) {
                    stage = null
                    batchProgress = null
                    cancelling = false
                    job = null
                }
            }
        }
        job?.start()
    }

    fun showReading() {
        stage = R.string.mihomo_override_script_reading
    }

    fun showBatchDownload(scriptName: String, currentIndex: Int, totalCount: Int) {
        batchProgress = BatchProgress(scriptName, currentIndex, totalCount)
        stage = R.string.mihomo_override_script_downloading
    }

    fun showValidating() {
        stage = R.string.mihomo_override_script_validating
    }

    fun cancel() {
        val currentJob = job ?: return
        cancelling = true
        currentJob.cancel()
    }

    fun dismissFailure() {
        failure = null
    }

    data class Failure(val error: MihomoScriptImportException, val retry: () -> Unit)
    data class BatchProgress(val scriptName: String, val currentIndex: Int, val totalCount: Int)
}

@Composable
internal fun MihomoScriptImportDialogs(transfer: MihomoScriptImportOperation) {
    val action = transfer.action ?: return
    transfer.stage?.let { stage ->
        AlertDialog(
            onDismissRequest = {},
            icon = { CircularProgressIndicator(modifier = Modifier.size(36.dp), strokeWidth = 3.dp) },
            title = { Text(stringResource(action.progressTitle)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val batch = transfer.batchProgress
                    batch?.let {
                        Text(
                            text = it.scriptName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(stringResource(stage))
                    batch?.let {
                        LinearProgressIndicator(
                            progress = { (it.currentIndex - 1).toFloat() / it.totalCount },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(R.string.mihomo_override_script_update_all_progress, it.currentIndex, it.totalCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = { AsteriskCancelButton(onClick = transfer::cancel, loading = transfer.cancelling) },
        )
    }
    transfer.failure?.let { failure ->
        AlertDialog(
            onDismissRequest = transfer::dismissFailure,
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null) },
            title = { Text(stringResource(action.failureTitle)) },
            text = {
                val error = failure.error
                Text(
                    error.messageArgument?.let { stringResource(error.messageId, it) }
                        ?: stringResource(error.messageId),
                )
            },
            confirmButton = {
                AsteriskActionButton(
                    text = stringResource(
                        if (action.opensFilePicker) R.string.mihomo_override_script_select_again
                        else R.string.common_retry,
                    ),
                    icon = if (action.opensFilePicker) Icons.Rounded.FolderOpen else Icons.Rounded.Refresh,
                    onClick = failure.retry,
                )
            },
            dismissButton = { AsteriskCancelButton(onClick = transfer::dismissFailure) },
        )
    }
}
