// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.monitoring

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.LocalAppServices
import ui.navigation.LocalSceneLifecycle

internal enum class MonitoringIntent {
    Home,
    Connections,
    ConnectionOverlay,
    Rules,
    Dns,
    Resource,
    Traffic,
    Network,
}

internal data class MonitoringPlan(
    val observeRuntimeSummary: Boolean = false,
    val observeDnsEvents: Boolean = false,
    val connectionIntervalMillis: Long? = null,
    val ruleIntervalMillis: Long? = null,
    val resourceIntervalMillis: Long? = null,
    val trafficIntervalMillis: Long? = null,
    val collectConnectionDetails: Boolean = false,
    val recordResourceHistory: Boolean = false,
    val refreshLocalNetworkOnEnter: Boolean = false,
    val networkPageVisible: Boolean = false,
)

internal fun resolveMonitoringPlan(counts: Map<MonitoringIntent, Int>): MonitoringPlan {
    fun observes(intent: MonitoringIntent): Boolean = counts[intent]?.let { count -> count > 0 } == true

    val home = observes(MonitoringIntent.Home)
    val connectionOverlay = observes(MonitoringIntent.ConnectionOverlay)
    val connections = observes(MonitoringIntent.Connections)
    val resource = observes(MonitoringIntent.Resource)
    val traffic = observes(MonitoringIntent.Traffic)
    val network = observes(MonitoringIntent.Network)
    val rules = observes(MonitoringIntent.Rules)
    val any = home || connections || rules || resource || traffic || network

    return MonitoringPlan(
        observeRuntimeSummary = any || connectionOverlay,
        observeDnsEvents = connectionOverlay || observes(MonitoringIntent.Dns),
        // The resource page only shows the connection count and today's traffic, so it uses the
        // lightweight home cadence: polling connection details would load the core it is measuring.
        connectionIntervalMillis = when {
            connections -> DetailMonitoringIntervalMillis
            home || resource -> HomeMonitoringIntervalMillis
            else -> null
        },
        ruleIntervalMillis = RuleMonitoringIntervalMillis.takeIf { rules },
        resourceIntervalMillis = when {
            resource || traffic -> DetailMonitoringIntervalMillis
            home || connectionOverlay -> HomeMonitoringIntervalMillis
            else -> null
        },
        trafficIntervalMillis = when {
            traffic -> DetailMonitoringIntervalMillis
            home || resource -> HomeMonitoringIntervalMillis
            else -> null
        },
        collectConnectionDetails = connections,
        recordResourceHistory = resource,
        refreshLocalNetworkOnEnter = home && !network,
        networkPageVisible = network,
    )
}

internal class MonitoringObserverRegistry(
    private val onChanged: (Map<MonitoringIntent, Int>) -> Unit = {},
) {
    private val counts = mutableMapOf<MonitoringIntent, Int>()

    @Synchronized
    fun acquire(intent: MonitoringIntent) {
        counts[intent] = counts.getOrDefault(intent, 0) + 1
        onChanged(counts.toMap())
    }

    @Synchronized
    fun release(intent: MonitoringIntent) {
        val current = counts[intent] ?: return
        if (current <= 1) {
            counts.remove(intent)
        } else {
            counts[intent] = current - 1
        }
        onChanged(counts.toMap())
    }

    @Synchronized
    fun snapshot(): Map<MonitoringIntent, Int> = counts.toMap()
}

internal class MonitoringObservation(
    private val onClose: () -> Unit,
) : AutoCloseable {
    private var closed = false

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        onClose()
    }
}

internal fun MonitoringRepository.observeWhileStarted(
    intent: MonitoringIntent,
    lifecycle: Lifecycle,
    pageSessionId: String? = null,
): MonitoringObservation {
    var observation: MonitoringObservation? = null
    fun synchronizeObservation() {
        val started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (started && observation == null) {
            observation = observe(intent, pageSessionId)
        } else if (!started) {
            observation?.close()
            observation = null
        }
    }
    val observer = LifecycleEventObserver { _, _ -> synchronizeObservation() }
    lifecycle.addObserver(observer)
    synchronizeObservation()
    return MonitoringObservation {
        lifecycle.removeObserver(observer)
        observation?.close()
    }
}

@Composable
internal fun ObserveMonitoring(
    intent: MonitoringIntent,
    pageSessionId: String? = null,
    repository: MonitoringRepository = LocalAppServices.current.monitoring,
) {
    val lifecycle = LocalSceneLifecycle.current
    DisposableEffect(repository, intent, pageSessionId, lifecycle) {
        val observation = repository.observeWhileStarted(intent, lifecycle, pageSessionId)
        onDispose { observation.close() }
    }
}

private const val RuleMonitoringIntervalMillis = 4_000L
private const val DetailMonitoringIntervalMillis = 1_000L
private const val HomeMonitoringIntervalMillis = 4_000L
