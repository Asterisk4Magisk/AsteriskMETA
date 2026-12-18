// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.mihomo

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import app.AppState
import app.AsteriskApplication
import app.LocalIsWideScreen
import app.OpenAppProxyGroupsAction
import app.R
import app.collectAppChromeState
import app.collectAppState
import app.effects.MihomoRuntimeSynchronizer
import app.effects.ProxyStatusSynchronizer
import app.modes.QuickSettingsTileLongPressOpenApp
import app.observeScreenshotProtection
import data.AppSettingsPreferences
import features.quicksettings.ProxyQuickSettingsTileService
import features.mihomo.context.ProxyGroupPositionRequest
import features.mihomo.context.ProxyGroupPositionResult
import features.settings.locale.ProvideAppLanguage
import features.settings.locale.localizedAppContext
import kotlinx.coroutines.launch
import system.AndroidForegroundAppResolver
import system.AndroidLauncherIcon
import system.ForegroundAppResult
import system.currentSystemUiSnapshot
import system.currentUserSerial
import system.getApplicationInfoCompat
import system.setRecentTasksHidden
import ui.AppTheme
import ui.components.AsteriskModalBottomSheet
import ui.components.LocalSheetDragHandleModifier
import ui.components.AndroidAppIcon
import ui.feedback.AndroidToastTipNotifier
import ui.icons.AsteriskIcons as Icons
import ui.keyColorFor
import ui.layout.LocalAdaptiveWindow
import ui.layout.rememberAdaptiveWindow
import ui.theme.AsteriskShapeTokens

class ProxySelectionActivity : ComponentActivity() {
    private var foregroundApp by mutableStateOf<ForegroundAppResult>(ForegroundAppResult.Loading)
    private var captureStarted = false
    private var openedAtMillis = 0L
    private var openingProfileId = 0

    override fun attachBaseContext(newBase: Context) {
        val settings = AppSettingsPreferences(newBase).load()
        super.attachBaseContext(newBase.localizedAppContext(settings.languageMode, settings.colorMode))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        openedAtMillis = System.currentTimeMillis()
        super.onCreate(savedInstanceState)
        if (shouldOpenMain(intent)) {
            openMain()
            return
        }
        val state = (application as AsteriskApplication).stateStore.state.value
        openingProfileId = savedInstanceState?.getInt("openingProfileId") ?: state.selectedMihomoProfileId
        if (savedInstanceState != null) {
            captureStarted = true
            foregroundApp = savedInstanceState.getString("foregroundPackage")?.let { ForegroundAppResult.Resolved(it) }
                ?: ForegroundAppResult.Unknown
        }
        setRecentTasksHidden(true)
        enableEdgeToEdge()
        observeScreenshotProtection()
        setContent {
            ProxySelectionSheet(
                application = application as AsteriskApplication,
                foregroundApp = foregroundApp,
                openingProfileId = openingProfileId,
                onManageAssociations = {
                    startActivity(AndroidLauncherIcon.launchIntent(this).setAction(OpenAppProxyGroupsAction))
                    finishAndRemoveTask()
                },
                onDismiss = ::finishAndRemoveTask,
                onOpenMain = ::openMain,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (shouldOpenMain(intent)) openMain()
    }

    private fun shouldOpenMain(intent: Intent): Boolean {
        if (intent.action != TileService.ACTION_QS_TILE_PREFERENCES) return false
        val action = (application as AsteriskApplication).stateStore.state.value.quickSettingsTileLongPress
        return action == QuickSettingsTileLongPressOpenApp || !ProxyQuickSettingsTileService.isTileActive
    }

    private fun openMain() {
        startActivity(AndroidLauncherIcon.launchIntent(this))
        finishAndRemoveTask()
    }

    override fun onResume() {
        super.onResume()
        if (captureStarted) return
        captureStarted = true
        val state = (application as AsteriskApplication).stateStore.state.value
        if (!state.enableAppProxyGroupSelection) {
            foregroundApp = ForegroundAppResult.Disabled
            return
        }
        if (isInMultiWindowMode || isInPictureInPictureMode) {
            foregroundApp = ForegroundAppResult.Unknown
            return
        }
        lifecycleScope.launch {
            foregroundApp = AndroidForegroundAppResolver(applicationContext).resolve(openedAtMillis, this@ProxySelectionActivity.javaClass.name)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("openingProfileId", openingProfileId)
        (foregroundApp as? ForegroundAppResult.Resolved)?.let { outState.putString("foregroundPackage", it.packageName) }
    }

    companion object {
        fun launchIntent(context: Context): Intent =
            Intent(context, ProxySelectionActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

@Composable
private fun ProxySelectionSheet(
    application: AsteriskApplication,
    foregroundApp: ForegroundAppResult,
    openingProfileId: Int,
    onManageAssociations: () -> Unit,
    onDismiss: () -> Unit,
    onOpenMain: () -> Unit,
) {
    val stateStore = application.stateStore
    val appState by stateStore.collectAppState()
    val chromeState by stateStore.collectAppChromeState()
    val systemUi = application.currentSystemUiSnapshot()
    val window = rememberAdaptiveWindow()
    val updateAppState: ((AppState) -> AppState) -> Unit = remember(stateStore) {
        { transform -> stateStore.update(transform) }
    }
    val notifier = remember(application) { AndroidToastTipNotifier(application) }
    val userSerial = remember(application) { application.currentUserSerial() }
    val sourcePackage = (foregroundApp as? ForegroundAppResult.Resolved)?.packageName
    val sourceLabel = remember(sourcePackage) {
        sourcePackage?.let { name -> runCatching {
            application.packageManager.getApplicationLabel(application.packageManager.getApplicationInfoCompat(name)).toString()
        }.getOrDefault(name) }
    }
    val binding = appState.appProxyGroupBindings.firstOrNull {
        it.profileId == openingProfileId && it.userSerial == userSerial && it.packageName == sourcePackage
    }
    var positionResult by rememberSaveable { mutableStateOf(ProxyGroupPositionResult.Waiting) }
    val positionRequest = if (appState.enableAppProxyGroupSelection) binding?.groupName?.let {
        ProxyGroupPositionRequest(openingProfileId, it)
    } else null

    // The sheet can be the first UI opened after the app process was reclaimed.
    MihomoRuntimeSynchronizer(stateStore, application.mihomoRuntimeLifecycle, application.mihomoProviderUsage)
    ProxyStatusSynchronizer(stateStore, application.proxyEngine, updateAppState)

    ProvideAppLanguage(chromeState.languageMode, systemUi.locale) {
        AppTheme(
            colorMode = chromeState.colorMode,
            keyColor = keyColorFor(chromeState.seedIndex),
            systemDark = systemUi.isDark,
            transparentWindow = true,
        ) {
            CompositionLocalProvider(
                LocalAdaptiveWindow provides window,
                LocalIsWideScreen provides false,
            ) {
                val sheetColor = MaterialTheme.colorScheme.surface
                val sheetHeightFraction = if (window.width > window.height) {
                    ProxySelectionLandscapeHeightFraction
                } else {
                    ProxySelectionPortraitHeightFraction
                }
                AsteriskModalBottomSheet(
                    show = true,
                    onDismissRequest = onDismiss,
                    containerColor = sheetColor,
                    foldedDismissGestures = true,
                    showDragHandle = false,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(window.height * sheetHeightFraction)
                            .clip(AsteriskShapeTokens.Sheet),
                    ) {
                        MihomoProxyContent(
                            padding = PaddingValues(0.dp),
                            appState = appState,
                            updateAppState = updateAppState,
                            runtime = application.mihomoRuntime,
                            appScope = application.appScope,
                            tipNotifier = notifier,
                            isWideScreen = false,
                            onOpenProviders = null,
                            onOpenConfigurations = onOpenMain,
                            containerColor = sheetColor,
                            trackAutomaticPosition = appState.enableAppProxyGroupSelection,
                            groupPositionRequest = positionRequest,
                            onGroupPositionResult = { positionResult = it },
                            contextMenuContent = { dismissMenu ->
                                if (appState.enableAppProxyGroupSelection) {
                                    val message = when {
                                        appState.selectedMihomoProfileId != openingProfileId -> stringResource(R.string.app_proxy_groups_profile_changed)
                                        foregroundApp == ForegroundAppResult.Loading -> stringResource(R.string.app_proxy_groups_detecting)
                                        foregroundApp == ForegroundAppResult.PermissionRequired -> stringResource(R.string.app_proxy_groups_not_granted)
                                        sourceLabel == null -> stringResource(R.string.app_proxy_groups_unknown)
                                        binding == null -> stringResource(R.string.app_proxy_groups_not_set)
                                        binding.groupName == null -> stringResource(R.string.app_proxy_groups_disabled)
                                        positionResult == ProxyGroupPositionResult.Missing -> stringResource(R.string.app_proxy_groups_missing, binding.groupName)
                                        else -> binding.groupName
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(sourceLabel ?: stringResource(R.string.app_proxy_groups_title),
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(message, style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        },
                                        leadingIcon = { AndroidAppIcon(sourcePackage, size = 24.dp) },
                                        onClick = { dismissMenu(); onManageAssociations() },
                                    )
                                    HorizontalDivider()
                                }
                            },
                            topBarHeader = {
                                CompactSheetDragHandle(
                                    onDismiss = onDismiss,
                                    modifier = LocalSheetDragHandleModifier.current,
                                )
                            },
                            extraActions = {
                                IconButton(onClick = onOpenMain) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                        stringResource(R.string.mihomo_proxies_open_main),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private const val ProxySelectionPortraitHeightFraction = 0.75f
private const val ProxySelectionLandscapeHeightFraction = 0.85f

@Composable
private fun CompactSheetDragHandle(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val closeLabel = stringResource(R.string.common_close)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = closeLabel
                dismiss(label = closeLabel) {
                    onDismiss()
                    true
                }
            }
            .padding(top = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            shape = MaterialTheme.shapes.extraLarge,
        ) {
            Box(Modifier.size(width = 32.dp, height = 4.dp))
        }
    }
}
