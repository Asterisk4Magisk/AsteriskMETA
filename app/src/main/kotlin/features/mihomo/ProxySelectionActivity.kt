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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.AppState
import app.AsteriskApplication
import app.LocalAppChromeState
import app.LocalIsWideScreen
import app.R
import app.collectAppChromeState
import app.collectAppState
import app.effects.MihomoRuntimeSynchronizer
import app.effects.ProxyStatusSynchronizer
import app.modes.QuickSettingsTileLongPressOpenApp
import app.observeScreenshotProtection
import data.AppSettingsPreferences
import features.quicksettings.ProxyQuickSettingsTileService
import features.settings.locale.ProvideAppLanguage
import features.settings.locale.localizedAppContext
import system.AndroidLauncherIcon
import system.currentSystemUiSnapshot
import system.setRecentTasksHidden
import ui.AppTheme
import ui.components.AsteriskModalBottomSheet
import ui.components.LocalSheetDragHandleModifier
import ui.feedback.AndroidToastTipNotifier
import ui.icons.AsteriskIcons as Icons
import ui.keyColorFor
import ui.layout.LocalAdaptiveWindow
import ui.layout.rememberAdaptiveWindow
import ui.theme.AsteriskShapeTokens

class ProxySelectionActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val settings = AppSettingsPreferences(newBase).load()
        super.attachBaseContext(newBase.localizedAppContext(settings.languageMode, settings.colorMode))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (shouldOpenMain(intent)) {
            openMain()
            return
        }
        setRecentTasksHidden(true)
        enableEdgeToEdge()
        observeScreenshotProtection()
        setContent {
            ProxySelectionSheet(
                application = application as AsteriskApplication,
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

    companion object {
        fun launchIntent(context: Context): Intent =
            Intent(context, ProxySelectionActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

@Composable
private fun ProxySelectionSheet(
    application: AsteriskApplication,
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
                LocalAppChromeState provides chromeState,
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
