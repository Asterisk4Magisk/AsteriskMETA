// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.resources

import ui.layout.LocalAdaptiveWindow
import androidx.compose.ui.platform.LocalDensity
import ui.components.AsteriskCancelButton
import ui.components.AsteriskDropdownAnchor
import ui.components.AsteriskDropdownMenuItem
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.R
import app.ResourceFileKind
import app.ResourceFileStatus
import features.resources.runtime.managedByCurrentCore
import ui.components.AsteriskChipTone
import ui.components.AsteriskInfoChip
import ui.components.AsteriskModalBottomSheet
import ui.components.sheetBottomInsetPadding
import ui.components.AsteriskOverflowMenuButton
import ui.components.AsteriskSaveButton
import ui.components.AsteriskStatusCard
import ui.components.AsteriskStatusCardHeader
import ui.components.AsteriskTonalButton
import ui.text.formatTemplate
import utils.ReadableByteUnit
import utils.toReadableBytes
import utils.toReadableDateTimeOrDash
import ui.icons.AsteriskIcons as Icons
import ui.theme.AsteriskShapeTokens

@Composable
internal fun settingsResourceFileSourceOptions() = listOf(
    stringResource(R.string.settings_resource_files_source_metacubex_github),
    stringResource(R.string.settings_resource_files_source_custom),
)

@Composable
internal fun ResourceOverviewCard(
    overview: ResourceOverviewState,
    sourceOptions: List<String>,
    selectedSource: Int,
    lastUpdatedAtMillis: Long,
    updating: Boolean,
    onSourceChange: (Int) -> Unit,
    onUpdate: () -> Unit,
    onCancel: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    actionsEnabled: Boolean = true,
) {
    var sourceMenuExpanded by remember { mutableStateOf(false) }
    val safeSource = selectedSource.coerceIn(sourceOptions.indices)
    val sourceText = stringResource(R.string.settings_resource_files_source_value, sourceOptions[safeSource])
    val lastCheckText = stringResource(R.string.settings_resource_files_last_check)
        .formatTemplate("time" to lastUpdatedAtMillis.toReadableDateTimeOrDash())
    val wideContent = LocalAdaptiveWindow.current.supportsWideContent
    val inlineSource = wideContent && LocalDensity.current.fontScale <= 1.3f
    val sourceAction: @Composable (Modifier) -> Unit = { actionModifier ->
        TextButton(
            onClick = { sourceMenuExpanded = true },
            enabled = actionsEnabled && !updating,
            modifier = actionModifier,
        ) {
            Text(stringResource(R.string.settings_resource_files_source))
            Spacer(Modifier.width(4.dp))
            AsteriskDropdownAnchor(
                expanded = sourceMenuExpanded,
                onDismissRequest = { sourceMenuExpanded = false },
            ) {
                sourceOptions.forEachIndexed { index, option ->
                    AsteriskDropdownMenuItem(
                        text = option,
                        selected = index == safeSource,
                        onClick = {
                            sourceMenuExpanded = false
                            onSourceChange(index)
                        },
                    )
                }
            }
        }
    }
    AsteriskStatusCard(
        modifier = modifier,
        status = "$sourceText\n$lastCheckText",
        statusRowOffset = if (wideContent) 0.dp else 3.dp,
        controls = {
            if (inlineSource) sourceAction(Modifier)
            if (updating) {
                AsteriskTonalButton(
                    text = stringResource(R.string.common_cancel),
                    icon = Icons.Rounded.Close,
                    onClick = onCancel,
                )
            } else {
                AsteriskTonalButton(
                    text = stringResource(R.string.settings_resource_files_update),
                    icon = Icons.Rounded.Refresh,
                    onClick = onUpdate,
                    enabled = actionsEnabled,
                )
            }
        },
    ) {
        AsteriskStatusCardHeader(
            action = { buttonModifier ->
                IconButton(onClick = onSettings, modifier = buttonModifier) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.Storage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.settings_resource_files_overview),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text = pluralStringResource(
                R.plurals.settings_resource_files_overview_ready,
                overview.readyCount,
                overview.readyCount,
                overview.totalCount,
                overview.totalSizeBytes.toReadableBytes(maxUnit = ReadableByteUnit.GiB),
            ),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        if (updating) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (!inlineSource) {
            Box(Modifier.align(Alignment.End)) {
                sourceAction(if (wideContent) Modifier else Modifier.offset(x = 12.dp))
            }
        }
    }
}

@Composable
internal fun CustomResourceSourceEditorSheet(
    show: Boolean,
    geoIpUrlState: TextFieldState,
    geoSiteUrlState: TextFieldState,
    mmdbUrlState: TextFieldState,
    countryMmdbUrlState: TextFieldState,
    asnUrlState: TextFieldState,
    directCidrIpv4UrlState: TextFieldState,
    directCidrIpv6UrlState: TextFieldState,
    onDismissRequest: () -> Unit,
    onSave: () -> Unit,
) {
    AsteriskModalBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.settings_resource_files_source_custom_title),
        startAction = {
            AsteriskCancelButton(
                onClick = onDismissRequest,
            )
        },
        endAction = {
            AsteriskSaveButton(
                onClick = onSave,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .sheetBottomInsetPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (ResourceFileKind.GeoIp.managedByCurrentCore()) {
                    ResourceUrlField(geoIpUrlState, ResourceFileGeoIpName)
                }
                ResourceUrlField(geoSiteUrlState, ResourceFileGeoSiteName)
                if (ResourceFileKind.Mmdb.managedByCurrentCore()) {
                    ResourceUrlField(mmdbUrlState, ResourceFileMmdbName)
                }
                if (ResourceFileKind.CountryMmdb.managedByCurrentCore()) {
                    ResourceUrlField(countryMmdbUrlState, ResourceFileCountryMmdbName)
                }
                ResourceUrlField(asnUrlState, ResourceFileAsnName)
                ResourceUrlField(directCidrIpv4UrlState, ResourceFileDirectCidrIpv4Name)
                ResourceUrlField(directCidrIpv6UrlState, ResourceFileDirectCidrIpv6Name)
            }
        }
    }
}

@Composable
private fun ResourceUrlField(state: TextFieldState, label: String) {
    OutlinedTextField(
        shape = AsteriskShapeTokens.InnerContainer,
        state = state,
        label = { Text(label) },
        lineLimits = TextFieldLineLimits.SingleLine,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun ResourceFileCard(
    fileName: String,
    status: ResourceFileStatus,
    onReplace: () -> Unit,
    modifier: Modifier = Modifier,
    updateState: ResourceFileUpdateDisplayState = ResourceFileUpdateDisplayState.Idle,
    onUpdate: (() -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
    onModify: (() -> Unit)? = null,
    description: String? = null,
    actionsEnabled: Boolean = true,
    inGrid: Boolean = false,
) {
    val actions = buildList {
        onUpdate?.let { add(ResourceMenuEntry(ResourceDisplayAction.Update, it)) }
        add(ResourceMenuEntry(ResourceDisplayAction.Replace, onReplace))
        onModify?.let { add(ResourceMenuEntry(ResourceDisplayAction.Modify, it)) }
        onRestore?.let { add(ResourceMenuEntry(ResourceDisplayAction.Restore, it)) }
    }
    ResourceFileCardSurface(
        fileName = fileName,
        status = status,
        modifier = modifier,
        inGrid = inGrid,
        description = description,
        updateState = updateState,
        actionsEnabled = actionsEnabled,
        actions = actions,
    )
}

private data class ResourceMenuEntry(
    val action: ResourceDisplayAction,
    val onClick: () -> Unit,
)

@Composable
private fun ResourceFileCardSurface(
    fileName: String,
    status: ResourceFileStatus,
    updateState: ResourceFileUpdateDisplayState,
    actionsEnabled: Boolean,
    actions: List<ResourceMenuEntry>,
    inGrid: Boolean,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val updatingDescription = stringResource(R.string.settings_resource_file_updating)
    val primaryAction = if (actionsEnabled && updateState == ResourceFileUpdateDisplayState.Idle) {
        actions.firstOrNull { it.action == ResourceDisplayAction.Modify }
    } else {
        null
    }
    val clickModifier = if (primaryAction == null) {
        Modifier
    } else {
        Modifier.clip(CardDefaults.shape).clickable(
            onClickLabel = primaryAction.action.label(),
            role = Role.Button,
            onClick = primaryAction.onClick,
        )
    }
    Card(
        modifier = modifier.fillMaxWidth().heightIn(min = 84.dp).then(clickModifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .padding(
                    start = 14.dp,
                    end = 4.dp,
                    top = if (inGrid) 8.dp else 12.dp,
                    bottom = if (inGrid) 8.dp else 12.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Icon(
                    imageVector = resourceVisualKind(fileName).icon(),
                    contentDescription = null,
                    modifier = Modifier.padding(10.dp).size(22.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (inGrid) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!description.isNullOrBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (status.exists) {
                    Text(
                        text = status.sizeText(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!status.isBundledCore) {
                        Text(
                            text = status.updatedAtText(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            ResourceFileStatusChip(
                text = stringResource(
                    if (status.exists) {
                        R.string.settings_resource_files_ready
                    } else {
                        R.string.settings_resource_files_missing
                    },
                ),
                ready = status.exists,
            )
            Box {
                when (updateState) {
                    ResourceFileUpdateDisplayState.Idle -> AsteriskOverflowMenuButton(
                        onClick = { menuExpanded = true },
                        contentDescription = stringResource(R.string.mihomo_profile_actions),
                        enabled = actionsEnabled,
                    )

                    ResourceFileUpdateDisplayState.Queued -> IconButton(
                        onClick = {},
                        enabled = false,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(
                                R.string.settings_resource_file_update_queued,
                            ),
                        )
                    }

                    ResourceFileUpdateDisplayState.Running -> IconButton(
                        onClick = {},
                        enabled = false,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(20.dp)
                                .semantics { contentDescription = updatingDescription },
                            strokeWidth = 2.dp,
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    actions.forEach { entry ->
                        DropdownMenuItem(
                            text = { Text(entry.action.label()) },
                            leadingIcon = { Icon(entry.action.icon(), contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                entry.onClick()
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun ResourceVisualKind.icon(): ImageVector {
    return when (this) {
        ResourceVisualKind.Core -> Icons.Rounded.Memory
        ResourceVisualKind.GeoIp -> Icons.Rounded.Public
        ResourceVisualKind.GeoSite -> Icons.Rounded.TravelExplore
        ResourceVisualKind.Database -> Icons.Rounded.Storage
        ResourceVisualKind.Asn -> Icons.Rounded.Hub
        ResourceVisualKind.Cidr -> Icons.Rounded.Route
        ResourceVisualKind.Custom -> Icons.Rounded.DataObject
    }
}

private fun ResourceDisplayAction.icon(): ImageVector {
    return when (this) {
        ResourceDisplayAction.Modify -> Icons.Rounded.Code
        ResourceDisplayAction.Update -> Icons.Rounded.Refresh
        ResourceDisplayAction.Replace -> Icons.Rounded.FileUpload
        ResourceDisplayAction.Restore -> Icons.Rounded.History
    }
}

@Composable
private fun ResourceDisplayAction.label(): String {
    return stringResource(
        when (this) {
            ResourceDisplayAction.Modify -> R.string.settings_resource_files_modify
            ResourceDisplayAction.Update -> R.string.common_update
            ResourceDisplayAction.Replace -> R.string.common_replace
            ResourceDisplayAction.Restore -> R.string.common_restore
        },
    )
}

@Composable
private fun ResourceFileStatusChip(text: String, ready: Boolean) {
    AsteriskInfoChip(
        text = text,
        tone = if (ready) AsteriskChipTone.Primary else AsteriskChipTone.Error,
    )
}

@Composable
private fun ResourceFileStatus.updatedAtText(): String {
    return stringResource(R.string.settings_resource_files_updated_at)
        .formatTemplate("time" to updatedAtMillis.toReadableDateTimeOrDash())
}

@Composable
private fun ResourceFileStatus.sizeText(): String {
    return stringResource(R.string.settings_resource_files_size)
        .formatTemplate("size" to sizeBytes.toReadableBytes(maxUnit = ReadableByteUnit.MiB))
}
