// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.mihomo.runtime

import utils.intValue
import utils.longValue
import utils.objectValue
import utils.stringValue
import utils.jsonArrayOrNull
import utils.jsonObjectOrNull
import engine.mihomo.binding.MihomoBridge as Clash
import engine.mihomo.binding.model.LogMessage
import engine.mihomo.binding.model.Provider
import engine.mihomo.DefaultMihomoDelayTestUrl
import engine.mihomo.DefaultMihomoDelayTimeoutMillis
import engine.mihomo.MihomoAutoSwitchOptions
import engine.mihomo.MihomoControlConfig
import engine.mihomo.MihomoProviderRefreshResult
import engine.network.DnsEventUpdate
import engine.network.DnsEventsUnavailable
import engine.network.ProxyIpProbeException
import engine.network.ProxyIpProbeRequest
import engine.network.ProxyIpProbeResponse
import engine.network.decodeDnsEvent
import engine.proxy.RuntimeRouteRule
import engine.vpn.AndroidMihomoRuntime
import features.tailscale.TailscaleStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.EOFException
import java.io.IOException
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLEncoder
import kotlin.time.Duration.Companion.milliseconds

internal typealias MihomoBridgeProviderProxyDelay = (
    providerName: String,
    proxyName: String,
    url: String,
    timeoutMillis: Int,
    expectedStatus: String,
) -> Int

internal typealias MihomoBridgeGroupDelay = (
    groupName: String,
    url: String,
    timeoutMillis: Int,
    expectedStatus: String,
) -> Map<String, Int>

internal data class LogRecord(
    val level: String,
    val message: String,
    val timestampMillis: Long,
)

internal const val StreamReconnectDelayMillis = 1_000L

internal class MihomoControlClient(
    private val bridgeProviderProxyDelay: MihomoBridgeProviderProxyDelay =
        Clash::queryProviderProxyDelay,
    private val bridgeProxySnapshot: () -> String = Clash::queryProxies,
    private val bridgeGroupDelay: MihomoBridgeGroupDelay = Clash::queryGroupDelay,
    private val sharedDelayTasks: MihomoSharedDelayTasks<MihomoDelayTaskKey, MihomoDelayResult> =
        MihomoSharedDelayTasks(),
) {
    fun focusDelayTestOwner(owner: String?) {
        sharedDelayTasks.focus(owner)
    }

    fun isApiAvailable(config: MihomoControlConfig): Boolean {
        return runCatching {
            request(
                config = config,
                path = "/version",
                connectTimeoutMillis = ApiAvailabilityConnectTimeoutMillis,
                readTimeoutMillis = ApiAvailabilityReadTimeoutMillis,
            )
        }.isSuccess
    }

    suspend fun probeProxyIp(
        config: MihomoControlConfig,
        request: ProxyIpProbeRequest,
        token: String,
    ): ProxyIpProbeResponse {
        val [status, body] = postAsterisk(config, "/asterisk/proxy-ip-probe", RuntimeJson.encodeToString(request), token)
        if (status != HttpURLConnection.HTTP_OK) {
            val code = runCatching {
                RuntimeJson.parseToJsonElement(body).jsonObjectOrNull()?.stringValue("code")
            }.getOrNull()
            throw ProxyIpProbeException(
                code ?: if (status == HttpURLConnection.HTTP_NOT_FOUND) "UNSUPPORTED" else "TRANSPORT_FAILURE",
            )
        }
        return RuntimeJson.decodeFromString(body)
    }

    suspend fun postTailscale(
        config: MihomoControlConfig,
        token: String,
        tag: String,
        action: String,
        peerId: String,
    ): String {
        val request = buildJsonObject {
            put("name", tag)
            put("action", action)
            put("peerId", peerId)
        }
        // The core allows up to 15 seconds for a Tailscale control operation.
        val [status, body] = postAsterisk(config, "/asterisk/tailscale", request.toString(), token, 17_000)
        if (status != HttpURLConnection.HTTP_OK) throw IOException("Tailscale action HTTP $status")
        return body
    }

    private suspend fun postAsterisk(
        config: MihomoControlConfig,
        path: String,
        body: String,
        token: String,
        readTimeoutMillis: Int = 12_000,
    ): Pair<Int, String> = suspendCancellableCoroutine { continuation ->
        Dispatchers.IO.dispatch(continuation.context, Runnable {
            if (!continuation.isActive) return@Runnable
            continuation.resumeWith(runCatching {
                val connection = openConnection(
                    config = config,
                    path = path,
                    method = "POST",
                    readTimeoutMillis = readTimeoutMillis,
                    direct = true,
                )
                continuation.invokeOnCancellation { connection.disconnect() }
                try {
                    if (!continuation.isActive) throw CancellationException()
                    connection.instanceFollowRedirects = false
                    connection.setRequestProperty("Connection", "close")
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setRequestProperty("X-Asterisk-Probe-Token", token)
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    status to stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                } finally {
                    connection.disconnect()
                }
            })
        })
    }

    fun getConfigs(config: MihomoControlConfig, useBridge: Boolean): MihomoConfigsState {
        if (useBridge) {
            return MihomoConfigsState(mode = Clash.queryMode())
        }
        val root = requestJsonObject(config, "/configs")
        return MihomoConfigsState(
            mode = root.stringValue("mode").orEmpty(),
            mixedPort = root.intValue("mixed-port"),
        )
    }

    suspend fun getMemory(config: MihomoControlConfig, useBridge: Boolean): MihomoMemoryState {
        if (useBridge) {
            return MihomoMemoryState(inUseBytes = Clash.queryMemory())
        }
        val root = requestMemoryJsonObject(config)
        return MihomoMemoryState(
            inUseBytes = root.longValue("inuse") ?: root.longValue("inUse") ?: 0L,
            osLimitBytes = root.longValue("oslimit") ?: root.longValue("osLimit") ?: 0L,
        )
    }

    fun getConnections(
        config: MihomoControlConfig,
        useBridge: Boolean,
        proxies: MihomoProxiesState = MihomoProxiesState(),
    ): MihomoConnectionsState {
        val response = if (useBridge) {
            Clash.queryConnections()
        } else {
            request(config, "/connections")
        }
        return parseMihomoConnectionsJson(response, proxies = proxies)
    }

    fun getConnectionCounts(
        config: MihomoControlConfig,
        useBridge: Boolean,
        proxies: MihomoProxiesState,
    ): ConnectionCounts {
        val response = if (useBridge) {
            Clash.queryConnections()
        } else {
            request(config, "/connections")
        }
        return parseMihomoConnectionCountsJson(response, proxies)
    }

    fun closeConnection(
        config: MihomoControlConfig,
        connectionId: String,
        useBridge: Boolean,
    ): Boolean {
        if (useBridge) {
            return Clash.closeConnection(connectionId)
        }
        return try {
            request(config, "/connections/${connectionId.urlEncode()}", method = "DELETE")
            true
        } catch (error: MihomoApiException) {
            if (error.status == HttpURLConnection.HTTP_NOT_FOUND) false else throw error
        }
    }

    fun closeAllConnections(
        config: MihomoControlConfig,
        useBridge: Boolean,
    ) {
        if (useBridge) {
            Clash.closeAllConnections()
            return
        }
        request(config, "/connections", method = "DELETE")
    }

    fun getProxies(
        config: MihomoControlConfig,
        useBridge: Boolean,
        mode: String,
        includeProviderNodes: Boolean = false,
        groupSources: Map<String, MihomoProxyGroupSources> = emptyMap(),
    ): MihomoProxiesState {
        val response = if (useBridge) {
            bridgeProxySnapshot()
        } else {
            request(config, "/proxies")
        }
        val proxies = parseMihomoOfficialProxySnapshot(response)
        val snapshot = if (includeProviderNodes) {
            val compatibleGroupNames = proxies.allGroups.mapNotNull { group ->
                group.name.takeIf { groupSources[it]?.includeAllProxies == true }
            }
            val providers = getProxyProviders(config, useBridge, compatibleGroupNames)
            proxies.withProviderNodes(providers, groupSources)
        } else {
            proxies
        }
        val globalProxyNames = snapshot.groups
            .firstOrNull { group -> group.name == MihomoGlobalGroupName }
            ?.all
            ?.map(MihomoProxyNodeId::name)
            .orEmpty()
        return snapshot.copy(
            groups = snapshot.groups.filterVisibleForMode(mode, globalProxyNames),
        )
    }

    private fun getProxyProviders(
        config: MihomoControlConfig,
        useBridge: Boolean,
        compatibleGroupNames: List<String>,
    ): List<MihomoProxyProviderRuntimeDetail> {
        if (useBridge) {
            val providers = Clash.queryProviders()
                .filter { provider -> provider.type == Provider.Type.Proxy }
                .map { provider -> getProxyProvider(config, provider.name, useBridge = true) }
            // The bridge omits Compatible providers from its list but accepts detail queries.
            val compatible = compatibleGroupNames.mapNotNull { groupName ->
                runCatching { getProxyProvider(config, groupName, useBridge = true) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
                    ?.takeIf { it.isCompatible }
            }
            return providers + compatible
        }
        val providers = requestJsonObject(config, "/providers/proxies").objectValue("providers")
            ?: error("Invalid Mihomo API proxy provider response")
        return providers.mapNotNull { [name, value] ->
            value.jsonObjectOrNull()?.toProxyProviderRuntimeDetail(name)
        }
    }

    fun getProxyProvider(
        config: MihomoControlConfig,
        providerName: String,
        useBridge: Boolean,
    ): MihomoProxyProviderRuntimeDetail {
        val root = if (useBridge) {
            val response = Clash.queryProvider(Provider.Type.Proxy, providerName)
            RuntimeJson.parseToJsonElement(response).jsonObjectOrNull()
                ?: error("Invalid Mihomo bridge provider response for $providerName")
        } else {
            requestJsonObject(config, "/providers/proxies/${providerName.urlEncode()}")
        }
        root.errorMessageOrNull()?.let { message -> error(message) }
        return root.toProxyProviderRuntimeDetail(providerName)
    }

    fun getRuleProviders(
        config: MihomoControlConfig,
        useBridge: Boolean,
    ): Map<String, MihomoRuleProviderRuntimeSummary> {
        if (useBridge) {
            return Clash.queryProviders().queryMihomoRuleProviderSummaries { provider ->
                Clash.queryProvider(Provider.Type.Rule, provider.name)
            }
        }
        return requestJsonObject(config, "/providers/rules")
            .toMihomoRuleProviderRuntimeSummaries()
    }

    fun getRules(config: MihomoControlConfig): List<RuntimeRouteRule> {
        // The embedded bridge has no rules snapshot; /rules on the external controller is the
        // single source for the loaded configuration, which the rules monitor only reads while
        // the runtime is queryable.
        return parseMihomoRulesJson(request(config, "/rules"))
    }

    suspend fun updateProxyProvider(
        config: MihomoControlConfig,
        providerName: String,
        useBridge: Boolean,
    ) {
        if (useBridge) {
            Clash.updateProvider(Provider.Type.Proxy, providerName).await()
            return
        }
        request(config, "/providers/proxies/${providerName.urlEncode()}", method = "PUT")
    }

    fun hasUnavailableStandbyProviders(): Boolean = Clash.queryProviders().any { provider ->
        provider.vehicleType == Provider.VehicleType.HTTP && provider.updatedAt <= 0L
    }

    suspend fun updateHttpProxyProviders(
        config: MihomoControlConfig,
        useBridge: Boolean,
        requireAll: Boolean = true,
    ): MihomoProviderRefreshResult {
        return withContext(Dispatchers.IO) {
            val providerNames = if (useBridge) {
                Clash.queryProviders()
                    .filter { provider ->
                        provider.type == Provider.Type.Proxy && provider.vehicleType == Provider.VehicleType.HTTP
                    }
                    .map(Provider::name)
            } else {
                val providers = requestJsonObject(config, "/providers/proxies").objectValue("providers")
                    ?: throw IOException("Invalid Mihomo API response for /providers/proxies")
                providers.mapNotNull { [name, value] ->
                    val provider = value.jsonObjectOrNull() ?: return@mapNotNull null
                    val vehicleType = provider.stringValue("vehicleType") ?: provider.stringValue("VehicleType")
                    name.takeIf { vehicleType.equals("HTTP", ignoreCase = true) }
                }
            }
            val semaphore = Semaphore(4)
            val failures = providerNames.map { name ->
                async {
                    semaphore.withPermit {
                        currentCoroutineContext().ensureActive()
                        try {
                            updateProxyProvider(config, name, useBridge)
                            null
                        } catch (error: Throwable) {
                            if (error is CancellationException) throw error
                            error
                        }
                    }
                }
            }.awaitAll().filterNotNull()
            if (requireAll && failures.isNotEmpty()) {
                throw IOException(
                    "Failed to update ${failures.size} of ${providerNames.size} HTTP proxy providers",
                    failures.first(),
                )
            }
            MihomoProviderRefreshResult(
                totalCount = providerNames.size,
                successCount = providerNames.size - failures.size,
                failedCount = failures.size,
            )
        }
    }

    suspend fun updateRuleProvider(
        config: MihomoControlConfig,
        providerName: String,
        useBridge: Boolean,
    ) {
        if (useBridge) {
            Clash.updateProvider(Provider.Type.Rule, providerName).await()
            return
        }
        request(config, "/providers/rules/${providerName.urlEncode()}", method = "PUT")
    }

    suspend fun reloadProfile(
        config: MihomoControlConfig,
        profilePath: String,
        reloadLocally: Boolean,
    ) {
        if (reloadLocally) {
            AndroidMihomoRuntime.reloadProfile()
            return
        }
        val body = buildJsonObject {
            put("path", profilePath)
        }
        try {
            request(config, "/configs?force=true", method = "PUT", body = body.toString())
        } catch (error: MihomoApiException) {
            // Both bundled controllers answer 400 only while reading and parsing the file, before
            // anything is applied: Mihomo's handler returns before `executor.ApplyConfig`, Meow's
            // before it forwards the request.
            if (error.status == HttpURLConnection.HTTP_BAD_REQUEST) {
                throw MihomoConfigRejectedException(error.response.apiErrorMessage(), error)
            }
            throw error
        }
    }

    suspend fun patchMode(
        config: MihomoControlConfig,
        mode: String,
        useBridge: Boolean,
    ) {
        if (useBridge) {
            Clash.writeSessionOverride(Clash.readSessionOverride().copy(mode = mode))
            AndroidMihomoRuntime.reloadProfile()
            return
        }
        val body = buildJsonObject {
            put("mode", mode)
        }
        request(config, "/configs", method = "PATCH", body = body.toString())
    }

    suspend fun patchLogLevel(
        config: MihomoControlConfig,
        logLevel: String,
        useBridge: Boolean,
    ) {
        if (useBridge) {
            Clash.writeSessionOverride(Clash.readSessionOverride().copy(logLevel = logLevel.toLogMessageLevel()))
            AndroidMihomoRuntime.reloadProfile()
            return
        }
        val body = buildJsonObject {
            put("log-level", logLevel)
        }
        request(config, "/configs", method = "PATCH", body = body.toString())
    }

    fun selectProxy(
        config: MihomoControlConfig,
        groupName: String,
        proxyName: String,
        useBridge: Boolean,
    ) {
        if (useBridge) {
            Clash.patchSelector(groupName, proxyName)
            return
        }
        val body = buildJsonObject {
            put("name", proxyName)
        }
        request(config, "/proxies/${groupName.urlEncode()}", method = "PUT", body = body.toString())
    }

    fun getAutoSwitchState(config: MihomoControlConfig, useBridge: Boolean): MihomoAutoSwitchState {
        val response = if (useBridge) Clash.queryAutoSwitch() else autoSwitchRequest(config)
        return RuntimeJson.decodeFromString(MihomoAutoSwitchState.serializer(), response)
    }

    fun patchAutoSwitch(
        config: MihomoControlConfig,
        options: MihomoAutoSwitchOptions,
        useBridge: Boolean,
    ) {
        val body = RuntimeJson.encodeToString(MihomoAutoSwitchOptions.serializer(), options)
        if (useBridge) {
            Clash.patchAutoSwitch(body)
            return
        }
        autoSwitchRequest(config, method = "PATCH", body = body)
    }

    // A custom upstream core uploaded for ROOT has no AndroidLibClashLite route.
    private fun autoSwitchRequest(config: MihomoControlConfig, method: String = "GET", body: String? = null): String =
        try {
            request(config, AutoSwitchPath, method = method, body = body)
        } catch (error: MihomoApiException) {
            if (error.status == HttpURLConnection.HTTP_NOT_FOUND) throw MihomoAutoSwitchUnsupportedException()
            throw error
        }

    suspend fun testProxyDelay(
        config: MihomoControlConfig,
        proxyId: MihomoProxyNodeId,
        url: String = DefaultMihomoDelayTestUrl,
        timeoutMillis: Int = DefaultMihomoDelayTimeoutMillis,
        expectedStatus: String = "",
        groupFallbackName: String? = null,
        useBridge: Boolean,
    ): MihomoDelayResult {
        if (proxyId.providerName.isNullOrBlank() && !groupFallbackName.isNullOrBlank()) {
            return testGroupDelay(
                config = config,
                groupName = groupFallbackName,
                url = url,
                timeoutMillis = timeoutMillis,
                expectedStatus = expectedStatus,
                expectedProxyIds = listOf(proxyId),
                useBridge = useBridge,
            )
        }
        if (useBridge) {
            proxyId.providerName?.takeIf(String::isNotBlank)?.let { providerName ->
                return bridgeNodeDelayResult(proxyId, timeoutMillis) {
                    bridgeProviderProxyDelay(
                        providerName,
                        proxyId.name,
                        url,
                        timeoutMillis,
                        expectedStatus,
                    )
                }
            }
            return bridgeNodeDelayResult(proxyId, timeoutMillis) {
                Clash.queryProxyDelay(proxyId.name, url, timeoutMillis, expectedStatus)
            }
        }
        val basePath = proxyId.providerName?.takeIf(String::isNotBlank)?.let { provider ->
            "/providers/proxies/${provider.urlEncode()}/${proxyId.name.urlEncode()}/healthcheck"
        } ?: "/proxies/${proxyId.name.urlEncode()}/delay"
        val path = "$basePath?url=${url.urlEncode()}" +
            "&timeout=$timeoutMillis" +
            "&expected=${expectedStatus.urlEncode()}"
        return runCatching {
            parseMihomoOfficialNodeDelay(
                request(config, path, readTimeoutMillis = timeoutMillis + DelayResponseGraceMillis),
                proxyId,
            )
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            mihomoDelayFailureResult(
                ids = listOf(proxyId),
                status = error.mihomoDelayFailureStatus(),
                error = error.message.orEmpty(),
            )
        }
    }

    suspend fun testGroupDelay(
        config: MihomoControlConfig,
        groupName: String,
        url: String = DefaultMihomoDelayTestUrl,
        timeoutMillis: Int = DefaultMihomoDelayTimeoutMillis,
        expectedStatus: String = "",
        expectedProxyIds: List<MihomoProxyNodeId> = emptyList(),
        concurrency: Int = features.settings.DefaultConnectionTestConcurrent,
        owner: String? = null,
        individualTests: List<MihomoDelayTest> = emptyList(),
        onStarted: (List<MihomoProxyNodeId>) -> Unit = {},
        onResult: (MihomoDelayResult) -> Unit = {},
        useBridge: Boolean,
    ): MihomoDelayResult {
        if (individualTests.isNotEmpty()) {
            return testProxyDelays(
                config, individualTests, url, timeoutMillis, expectedStatus,
                concurrency, owner, onStarted, onResult, useBridge,
            )
        }
        onStarted(expectedProxyIds.distinct())
        if (useBridge) {
            val delays = runCatching {
                bridgeGroupDelay(groupName, url, timeoutMillis, expectedStatus)
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                return mihomoDelayFailureResult(
                    ids = expectedProxyIds,
                    status = MihomoDelayStatus.Timeout,
                    error = error.message.orEmpty(),
                )
            }
            return mihomoBridgeGroupDelayResult(
                delays = delays,
                expectedIds = expectedProxyIds,
                timeoutMillis = timeoutMillis,
            )
        }
        val path = "/group/${groupName.urlEncode()}/delay" +
            "?url=${url.urlEncode()}" +
            "&timeout=$timeoutMillis" +
            "&expected=${expectedStatus.urlEncode()}"
        return runCatching {
            parseMihomoOfficialGroupDelay(
                json = request(config, path, readTimeoutMillis = timeoutMillis + DelayResponseGraceMillis),
                expectedIds = expectedProxyIds,
            )
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            mihomoDelayFailureResult(
                ids = expectedProxyIds,
                status = error.mihomoDelayFailureStatus(),
                error = error.message.orEmpty(),
            )
        }
    }

    suspend fun testProviderDelay(
        config: MihomoControlConfig,
        providerName: String,
        url: String = DefaultMihomoDelayTestUrl,
        timeoutMillis: Int = DefaultMihomoDelayTimeoutMillis,
        expectedStatus: String = "",
        concurrency: Int = features.settings.DefaultConnectionTestConcurrent,
        onStarted: (List<MihomoProxyNodeId>) -> Unit = {},
        onResult: (MihomoDelayResult) -> Unit = {},
        useBridge: Boolean,
    ): MihomoDelayResult {
        val proxyIds = getProxyProvider(
            config = config,
            providerName = providerName,
            useBridge = useBridge,
        ).nodes
            .asSequence()
            .map(MihomoProxyProviderNode::name)
            .filter(String::isNotBlank)
            .map { name -> MihomoProxyNodeId(name, providerName) }
            .distinct()
            .toList()
        return testProxyDelays(
            config, proxyIds.map(::MihomoDelayTest), url, timeoutMillis, expectedStatus,
            concurrency, providerName, onStarted, onResult, useBridge,
        )
    }

    private suspend fun testProxyDelays(
        config: MihomoControlConfig,
        tests: List<MihomoDelayTest>,
        url: String,
        timeoutMillis: Int,
        expectedStatus: String,
        concurrency: Int,
        owner: String?,
        onStarted: (List<MihomoProxyNodeId>) -> Unit,
        onResult: (MihomoDelayResult) -> Unit,
        useBridge: Boolean,
    ): MihomoDelayResult {
        val resultIds = tests.map(MihomoDelayTest::resultId)
        onStarted(resultIds)
        // Every group member registers immediately; the shared scheduler owns the global limit and
        // can therefore reprioritize queued work when the visible group changes.
        val results = runMihomoDelayBatch(tests, onResult) { test ->
            sharedProxyDelay(
                config, test.measuredId, url, timeoutMillis, expectedStatus,
                concurrency, owner, useBridge,
            ).withResultId(test.resultId)
        }
        return MihomoDelayResult(
            results.flatMap { result -> result.measurements.entries }
                .associate { entry -> entry.key to entry.value },
        ).withMissingMeasurements(resultIds)
    }

    suspend fun sharedProxyDelay(
        config: MihomoControlConfig,
        proxyId: MihomoProxyNodeId,
        url: String,
        timeoutMillis: Int,
        expectedStatus: String,
        concurrency: Int,
        owner: String? = null,
        useBridge: Boolean,
    ): MihomoDelayResult {
        val key = MihomoDelayTaskKey(proxyId, url, timeoutMillis, expectedStatus, config, useBridge)
        return sharedDelayTasks.run(key, concurrency, owner) {
            testProxyDelay(
                config = config,
                proxyId = proxyId,
                url = url,
                timeoutMillis = timeoutMillis,
                expectedStatus = expectedStatus,
                useBridge = useBridge,
            )
        }
    }

    fun traffic(config: MihomoControlConfig, useBridge: Boolean): Flow<MihomoTrafficSample> = flow {
        while (currentCoroutineContext().isActive && useBridge) {
            val sample = runCatching {
                val now = Clash.queryTrafficNow().toTrafficBytes()
                val total = Clash.queryTrafficTotal().toTrafficBytes()
                MihomoTrafficSample(
                    up = now.up,
                    down = now.down,
                    totalUp = total.up,
                    totalDown = total.down,
                )
            }.getOrNull()
            if (sample == null) {
                break
            }
            emit(sample)
            delay(BridgeTrafficPollIntervalMillis.milliseconds)
        }
        if (useBridge) {
            return@flow
        }
        while (currentCoroutineContext().isActive) {
            val connection = openConnection(config, "/traffic", readTimeoutMillis = TrafficReadTimeoutMillis)
            try {
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                if (status !in 200..299) {
                    val response = stream?.bufferedReader()?.use { reader -> reader.readText() }.orEmpty()
                    error("Mihomo API GET /traffic failed with HTTP $status: $response")
                }
                BufferedReader(InputStreamReader(stream ?: error("Invalid Mihomo API response for /traffic"))).use { reader ->
                    while (currentCoroutineContext().isActive) {
                        val line = reader.readNextNonBlankLine() ?: break
                        val sample = parseTrafficLine(line) ?: continue
                        emit(sample)
                    }
                }
            } catch (error: IOException) {
                if (!(config.unixSocketPath != null && error is ConnectException) && !error.isExpectedMihomoStreamEnd()) {
                    throw error
                }
            } finally {
                connection.disconnect()
            }
            delay(StreamReconnectDelayMillis.milliseconds)
        }
    }

    fun dnsEvents(config: MihomoControlConfig, token: String): Flow<DnsEventUpdate> =
        asteriskEvents<DnsEventUpdate>(config, token, "/asterisk/dns-events", ::DnsEventsUnavailable, DnsEventUpdate.Ready) { line ->
            decodeDnsEvent(line)?.let { DnsEventUpdate.Received(it) }
        }

    fun tailscaleEvents(config: MihomoControlConfig, token: String, tag: String): Flow<TailscaleStatus> =
        asteriskEvents(config, token, "/asterisk/tailscale/events?name=${tag.urlEncode()}", {
            IOException("Tailscale events unavailable")
        }) { line -> decodeTailscaleStatus(line, tag) }

    private fun <T : Any> asteriskEvents(
        config: MihomoControlConfig,
        token: String,
        path: String,
        unavailable: () -> IOException,
        ready: T? = null,
        decode: (String) -> T?,
    ): Flow<T> = callbackFlow {
        val connection = openConnection(config, path, readTimeoutMillis = 0, direct = true)
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("X-Asterisk-Probe-Token", token)
        launch(Dispatchers.IO) {
            try {
                val status = connection.responseCode
                if (status == HttpURLConnection.HTTP_NOT_FOUND) throw unavailable()
                if (status != HttpURLConnection.HTTP_OK) throw IOException("Asterisk events HTTP $status")
                if (connection.contentType?.substringBefore(';') != "application/x-ndjson") {
                    throw unavailable()
                }
                if (ready != null) send(ready)
                connection.inputStream.bufferedReader().use { reader ->
                    while (currentCoroutineContext().isActive) {
                        val line = reader.readNextNonBlankLine() ?: break
                        send(decode(line) ?: continue)
                    }
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                close(error)
            } finally {
                connection.disconnect()
                close()
            }
        }
        awaitClose { connection.disconnect() }
    }

    fun streamLogs(config: MihomoControlConfig, level: String): Flow<LogRecord> = callbackFlow {
        val path = "/logs?level=${level.urlEncode()}"
        // Logs have no heartbeat. Keep the reader intact through idle periods and partial records.
        val connection = openConnection(config, path, readTimeoutMillis = 0)
        launch(Dispatchers.IO) {
            try {
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                if (status !in 200..299) {
                    val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw MihomoApiException("GET", path, status, response)
                }
                val reader = stream?.bufferedReader() ?: error("Invalid Mihomo API response for /logs")
                reader.use {
                    while (currentCoroutineContext().isActive) {
                        val line = reader.readNextNonBlankLine() ?: break
                        val record = parseLogLine(line) ?: continue
                        send(record)
                    }
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (error !is IOException || !error.isExpectedMihomoStreamEnd()) close(error)
            } finally {
                connection.disconnect()
                close()
            }
        }
        awaitClose { connection.disconnect() }
    }

    private fun parseLogLine(line: String): LogRecord? {
        val root = runCatching {
            RuntimeJson.parseToJsonElement(line).jsonObjectOrNull()
        }.getOrNull() ?: return null
        return LogRecord(
            level = root.stringValue("type") ?: return null,
            message = root.stringValue("payload") ?: return null,
            timestampMillis = System.currentTimeMillis(),
        )
    }

    private fun parseTrafficLine(line: String): MihomoTrafficSample? {
        val root = runCatching {
            RuntimeJson.parseToJsonElement(line).jsonObjectOrNull()
        }.getOrNull() ?: return null
        return MihomoTrafficSample(
            up = root.longValue("up") ?: 0L,
            down = root.longValue("down") ?: 0L,
            totalUp = root.longValue("upTotal"),
            totalDown = root.longValue("downTotal"),
        )
    }

    private fun requestJsonObject(
        config: MihomoControlConfig,
        path: String,
    ): JsonObject {
        return RuntimeJson.parseToJsonElement(request(config, path)).jsonObjectOrNull()
            ?: error("Invalid Mihomo API response for $path")
    }

    private suspend fun requestMemoryJsonObject(
        config: MihomoControlConfig,
    ): JsonObject = suspendCancellableCoroutine { continuation ->
        Dispatchers.IO.dispatch(continuation.context, Runnable {
            if (!continuation.isActive) return@Runnable
            continuation.resumeWith(runCatching {
                val connection = openConnection(config, "/memory", readTimeoutMillis = MemoryReadTimeoutMillis)
                continuation.invokeOnCancellation { connection.disconnect() }
                if (!continuation.isActive) throw CancellationException()
                readMemoryResponse(connection)
            })
        })
    }

    private fun readMemoryResponse(connection: HttpURLConnection): JsonObject {
        var latest: JsonObject? = null
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            if (status !in 200..299) {
                val response = stream?.bufferedReader()?.use { reader -> reader.readText() }.orEmpty()
                error("Mihomo API GET /memory failed with HTTP $status: $response")
            }

            val reader = stream?.bufferedReader() ?: error("Invalid Mihomo API response for /memory")
            reader.use {
                repeat(MemorySampleReadLimit) {
                    val line = reader.readNextNonBlankLine()
                        ?: return latest ?: EmptyMemoryJson
                    val root = RuntimeJson.parseToJsonElement(line).jsonObjectOrNull()
                        ?: error("Invalid Mihomo API response for /memory")
                    latest = root
                    val inUse = root.longValue("inuse") ?: root.longValue("inUse") ?: 0L
                    if (inUse > 0L) {
                        return root
                    }
                }
            }
            return latest ?: EmptyMemoryJson
        } catch (error: IOException) {
            if (!error.isStreamEnd()) {
                throw error
            }
            return latest ?: EmptyMemoryJson
        } finally {
            connection.disconnect()
        }
    }

    private fun request(
        config: MihomoControlConfig,
        path: String,
        method: String = "GET",
        body: String? = null,
        connectTimeoutMillis: Int = DefaultConnectTimeoutMillis,
        readTimeoutMillis: Int = DefaultReadTimeoutMillis,
    ): String {
        val connection = openConnection(
            config = config,
            path = path,
            method = method,
            connectTimeoutMillis = connectTimeoutMillis,
            readTimeoutMillis = readTimeoutMillis,
        )
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { output ->
                    output.write(body.toByteArray(Charsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status == HttpURLConnection.HTTP_CONFLICT) {
                response.toCoreRestartRequiredOrNull()?.let { throw it }
            }
            if (status !in 200..299) {
                throw MihomoApiException(method, path, status, response)
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(
        config: MihomoControlConfig,
        path: String,
        method: String = "GET",
        connectTimeoutMillis: Int = DefaultConnectTimeoutMillis,
        readTimeoutMillis: Int = DefaultReadTimeoutMillis,
        direct: Boolean = false,
    ): HttpURLConnection {
        val url = URI("${if (config.unixSocketPath != null) "http://localhost" else config.baseUrl}$path").toURL()
        val connection = (config.unixSocketPath?.let { LocalSocketHttpURLConnection(url, it) }
            ?: (if (direct) url.openConnection(Proxy.NO_PROXY) else url.openConnection()) as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMillis
            readTimeout = readTimeoutMillis
            setRequestProperty("Accept", "application/json")
            if (config.secret.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${config.secret}")
            }
        }
        return connection
    }

    private companion object {
        val RuntimeJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        val EmptyMemoryJson = buildJsonObject {
            put("inuse", 0L)
            put("oslimit", 0L)
        }
        const val AutoSwitchPath = "/asterisk/auto-switch"
        const val DefaultConnectTimeoutMillis = 2_500
        const val DefaultReadTimeoutMillis = 8_000
        const val DelayResponseGraceMillis = 1_000
        const val ApiAvailabilityConnectTimeoutMillis = 500
        const val ApiAvailabilityReadTimeoutMillis = 1_000
        const val TrafficReadTimeoutMillis = 3_000
        const val MemoryReadTimeoutMillis = 3_500
        const val MemorySampleReadLimit = 3
        const val BridgeTrafficPollIntervalMillis = 1_000L
    }
}

internal fun Iterable<Provider>.queryMihomoRuleProviderSummaries(
    query: (Provider) -> String?,
): Map<String, MihomoRuleProviderRuntimeSummary> {
    val runtimeJson = Json { ignoreUnknownKeys = true }
    return asSequence()
        .filter { provider -> provider.type == Provider.Type.Rule }
        .mapNotNull { provider ->
            try {
                val response = query(provider) ?: return@mapNotNull null
                val root = runtimeJson.parseToJsonElement(response).jsonObjectOrNull()
                    ?: return@mapNotNull null
                val summary = root.toMihomoRuleProviderRuntimeSummary(provider.name)
                summary.name to summary
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                null
            }
        }
        .toMap()
}

private suspend fun IOException.isExpectedMihomoStreamEnd(): Boolean {
    return currentCoroutineContext().isActive && isStreamEnd()
}

private fun IOException.isStreamEnd(): Boolean {
    return when (this) {
        is EOFException,
        is SocketTimeoutException -> true
        is SocketException -> message.isExpectedStreamCloseMessage()
        else -> message.isExpectedStreamCloseMessage()
    }
}

private fun BufferedReader.readNextNonBlankLine(): String? {
    while (true) {
        val line = readLine() ?: return null
        if (line.isNotBlank()) {
            return line
        }
    }
}

private fun String?.isExpectedStreamCloseMessage(): Boolean {
    val value = this?.lowercase().orEmpty()
    return ExpectedStreamCloseMessages.any(value::contains)
}

private fun String.toLogMessageLevel(): LogMessage.Level {
    return when (lowercase()) {
        "debug" -> LogMessage.Level.Debug
        "warning" -> LogMessage.Level.Warning
        "error" -> LogMessage.Level.Error
        "silent" -> LogMessage.Level.Silent
        else -> LogMessage.Level.Info
    }
}

private fun List<MihomoProxyGroup>.filterVisibleForMode(
    mode: String,
    globalProxyNames: List<String>,
): List<MihomoProxyGroup> {
    if (mode.equals("direct", ignoreCase = true)) {
        return emptyList()
    }

    val groupByName = associateBy(MihomoProxyGroup::name)
    val candidateNames = globalProxyNames.ifEmpty { map(MihomoProxyGroup::name) }
    val result = mutableListOf<MihomoProxyGroup>()
    val added = mutableSetOf<String>()

    if (mode.equals("global", ignoreCase = true)) {
        groupByName[MihomoGlobalGroupName]?.let { globalGroup ->
            result += globalGroup
            added += globalGroup.name
        }
    }

    candidateNames.forEach { name ->
        val group = groupByName[name] ?: return@forEach
        if (group.name in added || group.hidden) {
            return@forEach
        }
        result += group
        added += group.name
    }
    return result
}

private data class TrafficBytes(
    val up: Long,
    val down: Long,
)

private fun libclash.Traffic.toTrafficBytes(): TrafficBytes {
    return TrafficBytes(
        up = upload,
        down = download,
    )
}

private fun String.urlEncode(): String {
    return URLEncoder.encode(this, Charsets.UTF_8.name()).replace("+", "%20")
}

private fun JsonObject.latestDelay(): Int? {
    return this["history"].jsonArrayOrNull()?.lastOrNull()
        .jsonObjectOrNull()?.intValue("delay")?.toMihomoHistoryDelay()
}

private fun JsonObject.toProxyProviderRuntimeDetail(fallbackName: String): MihomoProxyProviderRuntimeDetail {
    val nodes = this["proxies"].jsonArrayOrNull()
        ?.mapNotNull { item -> item.jsonObjectOrNull()?.toMihomoProxyProviderNode() }
        .orEmpty()
    return MihomoProxyProviderRuntimeDetail(
        name = stringValue("name") ?: stringValue("Name") ?: fallbackName,
        type = stringValue("type") ?: stringValue("Type") ?: "",
        vehicleType = stringValue("vehicleType") ?: stringValue("VehicleType") ?: "",
        updatedAtMillis = mihomoProviderUpdatedAtMillis(),
        testUrl = stringValue("testUrl") ?: stringValue("TestUrl") ?: "",
        expectedStatus = stringValue("expectedStatus") ?: stringValue("ExpectedStatus") ?: "",
        subscriptionInfo = objectValue("subscriptionInfo")
            ?.toMihomoProviderSubscriptionInfo()
            ?: objectValue("SubscriptionInfo")?.toMihomoProviderSubscriptionInfo(),
        nodes = nodes,
    )
}

private fun JsonObject.toMihomoProxyProviderNode(): MihomoProxyProviderNode {
    val name = stringValue("name") ?: stringValue("Name") ?: ""
    val type = stringValue("type") ?: stringValue("Type") ?: ""
    val normalizedDelay = intValue("delay")?.toMihomoHistoryDelay()
        ?: intValue("Delay")?.toMihomoHistoryDelay()
        ?: latestDelay()
    return MihomoProxyProviderNode(
        name = name,
        title = stringValue("title") ?: stringValue("Title") ?: name,
        subtitle = stringValue("subtitle") ?: stringValue("Subtitle") ?: type,
        type = type,
        delay = normalizedDelay?.takeIf { delay -> delay > 0 },
        delayStatus = when {
            normalizedDelay == null -> null
            normalizedDelay < 0 -> MihomoDelayStatus.Timeout
            else -> MihomoDelayStatus.Success
        },
        delayUpdatedAtMillis = this["history"].jsonArrayOrNull()?.lastOrNull()
            .jsonObjectOrNull()?.stringValue("time")?.let { time ->
                runCatching { java.time.Instant.parse(time).toEpochMilli() }.getOrNull()
            },
    )
}

private fun JsonObject.toMihomoProviderSubscriptionInfo(): MihomoProviderSubscriptionInfo {
    return MihomoProviderSubscriptionInfo(
        upload = longValue("upload") ?: longValue("Upload") ?: 0L,
        download = longValue("download") ?: longValue("Download") ?: 0L,
        total = longValue("total") ?: longValue("Total") ?: 0L,
        expire = longValue("expire") ?: longValue("Expire") ?: 0L,
    )
}

private fun JsonObject.errorMessageOrNull(): String? {
    return stringValue("error") ?: stringValue("Error")
}

private fun Int.toMihomoHistoryDelay(): Int =
    if (this in 1 until MihomoOfficialUntestedDelay) this else MihomoTimeoutDelay

internal class CoreRestartRequiredException(
    val fields: List<String>,
    message: String,
) : IllegalStateException(message)

private fun String.toCoreRestartRequiredOrNull(): CoreRestartRequiredException? {
    val root = runCatching { Json.parseToJsonElement(this) }.getOrNull()?.jsonObjectOrNull() ?: return null
    val code = root["code"]?.jsonPrimitive?.contentOrNull
    if (code != "RESTART_REQUIRED") return null
    val fields = root["fields"]?.jsonArrayOrNull()
        ?.mapNotNull { element -> element.jsonPrimitive.contentOrNull }
        .orEmpty()
    val message = root["message"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
        ?: "Restart the core to apply startup-only configuration changes"
    return CoreRestartRequiredException(fields, message)
}

/**
 * The core read the configuration it was asked to load and refused it. The configuration it was
 * running is still in effect.
 */
internal class MihomoConfigRejectedException(
    message: String,
    cause: Throwable,
) : IllegalStateException(message, cause)

private fun String.apiErrorMessage(): String {
    val root = runCatching { Json.parseToJsonElement(this) }.getOrNull()?.jsonObjectOrNull()
    return root?.stringValue("message")?.takeIf(String::isNotBlank)
        ?: root?.errorMessageOrNull()
        ?: ifBlank { "The core rejected the configuration" }
}

private class MihomoApiException(
    method: String,
    path: String,
    val status: Int,
    val response: String,
) : IllegalStateException("Mihomo API $method $path failed with HTTP $status: $response")

private fun Throwable.mihomoDelayFailureStatus(): MihomoDelayStatus {
    return if (
        this is SocketTimeoutException ||
        this is MihomoApiException && status == HttpURLConnection.HTTP_GATEWAY_TIMEOUT
    ) {
        MihomoDelayStatus.Timeout
    } else {
        MihomoDelayStatus.Failed
    }
}

private const val MihomoTimeoutDelay = -1
private const val MihomoGlobalGroupName = "GLOBAL"
private val ExpectedStreamCloseMessages = listOf(
    "eof",
    "unexpected end of stream",
    "end of stream",
    "stream was reset",
    "connection reset",
    "socket closed",
)

/** A bridge node delay query; any failure other than cancellation reads as a timeout. */
private inline fun bridgeNodeDelayResult(
    proxyId: MihomoProxyNodeId,
    timeoutMillis: Int,
    query: () -> Int,
): MihomoDelayResult = runCatching(query).fold(
    onSuccess = { delay ->
        mihomoBridgeNodeDelayResult(proxyId, delay, timeoutMillis)
    },
    onFailure = { error ->
        if (error is CancellationException) throw error
        mihomoDelayFailureResult(
            ids = listOf(proxyId),
            status = MihomoDelayStatus.Timeout,
            error = error.message.orEmpty(),
        )
    },
)
