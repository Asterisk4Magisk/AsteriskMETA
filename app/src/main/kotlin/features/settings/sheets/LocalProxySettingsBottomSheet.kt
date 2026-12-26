// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.settings.sheets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.R
import app.modes.RunModeBpf2Socks
import app.modes.RunModeTproxy
import app.modes.usesRootSocksBridge
import features.settings.LocalProxySettingsDraft
import features.settings.SettingsSwitchRow
import ui.components.AsteriskCancelButton
import ui.components.AsteriskSaveButton
import ui.icons.AsteriskIcons as Icons


@Composable
internal fun LocalProxySettingsBottomSheet(
    show: Boolean,
    runMode: Int,
    lockInboundProxyPort: Boolean,
    bridgeOnly: Boolean,
    draft: LocalProxySettingsDraft,
    onDraftChange: (LocalProxySettingsDraft) -> Unit,
    onDismissRequest: () -> Unit,
    onSave: () -> Unit,
) {
    val showTproxy = runMode == RunModeTproxy
    val showBpfBridge = runMode == RunModeBpf2Socks
    val showSocks = runMode.usesRootSocksBridge()
    val invalidPort = stringResource(R.string.settings_local_proxy_port_invalid)
    fun inboundError(visible: Boolean, value: String) =
        invalidPort.takeIf { visible && !lockInboundProxyPort && !isPort(value) }

    val tproxyError = inboundError(showTproxy, draft.transparentProxyPort)
    val bpfBridgeError = inboundError(showBpfBridge, draft.bpf2SocksBridgePort)
    val conflict = stringResource(R.string.settings_proxy_ports_conflict)
    val socksPort = draft.socks5ProxyPort.trim().toIntOrNull().takeIf { showSocks }
    val inboundPort = when {
        showBpfBridge -> draft.bpf2SocksBridgePort
        showTproxy -> draft.transparentProxyPort
        else -> null
    }?.trim()?.toIntOrNull()
    val socksError = inboundError(showSocks, draft.socks5ProxyPort)
        ?: conflict.takeIf { !lockInboundProxyPort && socksPort != null && socksPort == inboundPort }
    val localPort = draft.port.trim().toIntOrNull()
    val portError = when {
        bridgeOnly -> null
        !isPort(draft.port) -> invalidPort
        !draft.enableDynamicPort && localPort != null && (localPort == socksPort || localPort == inboundPort) -> conflict
        else -> null
    }
    val canSave = (!bridgeOnly || !lockInboundProxyPort) &&
        tproxyError == null && bpfBridgeError == null && socksError == null && portError == null

    SettingsModalBottomSheet(
        show = show,
        title = stringResource(if (bridgeOnly) R.string.settings_root_socks5_port else R.string.settings_local_proxy),
        startAction = {
            AsteriskCancelButton(
                onClick = onDismissRequest,
            )
        },
        endAction = {
            AsteriskSaveButton(
                enabled = canSave,
                onClick = onSave,
            )
        },
        onDismissRequest = onDismissRequest,
    ) {
        key(show, runMode) {
            SettingsSheetContent {
                if (showTproxy) {
                    InboundProxyPortTextField(
                        value = draft.transparentProxyPort,
                        onValueChange = { onDraftChange(draft.copy(transparentProxyPort = it)) },
                        label = stringResource(R.string.settings_transparent_proxy_port),
                        errorText = tproxyError,
                        enabled = !lockInboundProxyPort,
                    )
                }
                if (showBpfBridge) {
                    InboundProxyPortTextField(
                        value = draft.bpf2SocksBridgePort,
                        onValueChange = { onDraftChange(draft.copy(bpf2SocksBridgePort = it)) },
                        label = stringResource(R.string.settings_bpf2socks_bridge_port),
                        errorText = bpfBridgeError,
                        enabled = !lockInboundProxyPort,
                    )
                }
                if (showSocks) {
                    InboundProxyPortTextField(
                        value = draft.socks5ProxyPort,
                        onValueChange = { onDraftChange(draft.copy(socks5ProxyPort = it)) },
                        label = stringResource(R.string.settings_root_socks5_port),
                        errorText = socksError,
                        enabled = !lockInboundProxyPort,
                    )
                }
                if (bridgeOnly) return@SettingsSheetContent
                SettingsTextField(
                    value = draft.port,
                    onValueChange = { onDraftChange(draft.copy(port = it)) },
                    label = stringResource(R.string.settings_local_proxy_port),
                    errorText = portError,
                    keyboardOptions = fiveDigitKeyboardOptions(),
                    sanitizeInput = ::sanitizeFiveDigitInput,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_local_proxy_dynamic_port),
                    icon = Icons.Rounded.Refresh,
                    summary = stringResource(R.string.settings_local_proxy_dynamic_port_summary),
                    checked = draft.enableDynamicPort,
                    onCheckedChange = { onDraftChange(draft.copy(enableDynamicPort = it)) },
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_local_proxy_listen_all_interfaces),
                    icon = Icons.Rounded.Lan,
                    summary = stringResource(R.string.settings_local_proxy_listen_all_interfaces_summary),
                    checked = draft.listenAllInterfaces,
                    onCheckedChange = { onDraftChange(draft.copy(listenAllInterfaces = it)) },
                )
                SettingsTextField(
                    value = draft.username,
                    onValueChange = { onDraftChange(draft.copy(username = it)) },
                    label = stringResource(R.string.settings_local_proxy_username),
                    errorText = null,
                )
                SettingsTextField(
                    value = draft.password,
                    onValueChange = { onDraftChange(draft.copy(password = it)) },
                    label = stringResource(R.string.settings_local_proxy_password),
                    errorText = null,
                )
            }
        }
    }
}

@Composable
private fun InboundProxyPortTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    errorText: String?,
    enabled: Boolean,
) {
    if (enabled) {
        SettingsTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            errorText = errorText,
            keyboardOptions = fiveDigitKeyboardOptions(),
            sanitizeInput = ::sanitizeFiveDigitInput,
        )
    } else {
        SheetTextField(
            value = value,
            onValueChange = {},
            label = label,
            enabled = false,
            keyboardOptions = fiveDigitKeyboardOptions(),
            sanitizeInput = ::sanitizeFiveDigitInput,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
        )
    }
}
