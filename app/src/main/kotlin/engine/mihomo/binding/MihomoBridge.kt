package engine.mihomo.binding

import libclash.*
import android.app.Application
import android.os.Build
import androidx.core.net.toUri
import engine.mihomo.binding.model.*
import engine.mihomo.binding.util.parseInetSocketAddress
import features.resources.runtime.mihomoResourceFilesDir
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException

internal object MihomoBridge {
    private lateinit var application: Application
    private val initialized by lazy {
        AndroidPlatform.initialize(application)
        val home = application.mihomoResourceFilesDir().apply { mkdirs() }
        Libclash.init(home.absolutePath, app.ProjectInfo.VERSION_NAME, Build.VERSION.SDK_INT
        ) { uri ->
            val parsed = uri.toUri()
            require(parsed.scheme == "content") { "Unsupported content scheme" }
            application.contentResolver.openFileDescriptor(parsed, "r")?.detachFd()
                ?: throw java.io.FileNotFoundException("Content provider returned no descriptor")
        }
        AndroidMihomoPlatformContext.start(application)
        true
    }

    fun initialize(application: Application) {
        this.application = application
    }

    private fun ensureInitialized() { check(initialized) }

    fun capabilities(): String {
        ensureInitialized()
        return Libclash.capabilities()
    }

    fun queryProvider(type: Provider.Type, name: String): String {
        ensureInitialized()
        return Libclash.queryProvider(type.toString(), name)
    }

    private val ConfigurationOverrideJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun reset() {
        ensureInitialized()
        Libclash.reset()
    }

    fun queryMode(): String {
        ensureInitialized()
        return Libclash.queryMode()
    }

    fun queryTrafficNow(): Traffic {
        ensureInitialized()
        return Libclash.queryTrafficNow()
    }

    fun queryTrafficTotal(): Traffic {
        ensureInitialized()
        return Libclash.queryTrafficTotal()
    }

    fun queryMemory(): Long {
        ensureInitialized()
        return Libclash.queryMemory()
    }

    fun queryConnections(): String {
        ensureInitialized()
        return Libclash.queryConnections()
    }

    fun closeConnection(id: String): Boolean {
        ensureInitialized()
        return Libclash.closeConnection(id)
    }

    fun closeAllConnections() {
        ensureInitialized()
        Libclash.closeAllConnections()
    }

    fun startTun(
        fd: Int,
        stack: String,
        gateway: String,
        dns: String,
        congestionController: String,
        mtu: Int,
        markSocket: (Int) -> Boolean,
        querySocketUid: (protocol: Int, source: InetSocketAddress, target: InetSocketAddress) -> Int,
        onFailure: () -> Unit,
    ) {
        ensureInitialized()
        val callback = tunInterface(markSocket, querySocketUid, onFailure)
        Libclash.startTun(fd, stack, gateway, dns, congestionController, mtu, callback)
    }

    fun stopTun() {
        ensureInitialized()
        Libclash.stopTun()
    }

    fun startTunContext(
        markSocket: (Int) -> Boolean,
        querySocketUid: (protocol: Int, source: InetSocketAddress, target: InetSocketAddress) -> Int
    ) {
        ensureInitialized()
        Libclash.startTunContext(tunInterface(markSocket, querySocketUid))
    }

    private fun tunInterface(
        protect: (Int) -> Boolean,
        lookupUid: (Int, InetSocketAddress, InetSocketAddress) -> Int,
        onFailure: () -> Unit = {},
    ) = object : TunInterface {
        override fun onTunFailure() = onFailure()

        override fun markSocket(fd: Int) {
            check(protect(fd)) { "VpnService.protect failed" }
        }

        override fun querySocketUid(protocol: Int, source: String, target: String): Int {
            return lookupUid(protocol, parseInetSocketAddress(source), parseInetSocketAddress(target))
        }
    }

    fun stopTunContext() {
        ensureInitialized()
        Libclash.stopTunContext()
    }

    fun queryProxies(): String {
        ensureInitialized()
        return Libclash.queryProxies()
    }

    fun queryProxyDelay(
        name: String,
        url: String,
        timeoutMillis: Int,
        expectedStatus: String = "",
    ): Int {
        ensureInitialized()
        return Libclash.queryProxyDelay(name, url, timeoutMillis, expectedStatus)
    }

    fun queryProviderProxyDelay(
        providerName: String,
        name: String,
        url: String,
        timeoutMillis: Int,
        expectedStatus: String,
    ): Int {
        ensureInitialized()
        return Libclash.queryProviderProxyDelay(providerName, name, url, timeoutMillis, expectedStatus)
    }

    fun queryGroupDelay(
        name: String,
        url: String,
        timeoutMillis: Int,
        expectedStatus: String = "",
    ): Map<String, Int> {
        ensureInitialized()
        return Json.decodeFromString(Libclash.queryGroupDelay(name, url, timeoutMillis, expectedStatus))
    }

    fun patchSelector(selector: String, name: String) {
        ensureInitialized()
        Libclash.patchSelector(selector, name)
    }

    fun queryAutoSwitch(): String {
        ensureInitialized()
        return Libclash.queryAutoSwitch()
    }

    fun patchAutoSwitch(settingsJson: String) {
        ensureInitialized()
        Libclash.patchAutoSwitch(settingsJson)
    }

    suspend fun prepareProfile(
        path: File,
        url: String,
        options: ProfileOptions = ProfileOptions(),
        reportStatus: (FetchStatus) -> Unit
    ) {
        ensureInitialized()
        val taskId = nextFetchTaskId.getAndIncrement()
        val completion = CompletableDeferred<Unit>()
        Libclash.prepareProfile(
            object : FetchCallback {
                override fun report(statusJson: String) {
                    reportStatus(
                        Json.decodeFromString(
                            FetchStatus.serializer(),
                            statusJson
                        )
                    )
                }

                override fun complete(error: String) {
                    if (error.isNotEmpty()) {
                        completion.completeExceptionally(MihomoCoreException(error))
                    } else {
                        completion.complete(Unit)
                    }
                }
            },
            taskId,
            path.absolutePath,
            url,
            Json.encodeToString(ProfileOptions.serializer(), options),
        )
        try {
            completion.await()
        } catch (error: CancellationException) {
            Libclash.cancelProfilePreparation(taskId)
            withContext(NonCancellable) {
                runCatching { completion.await() }
            }
            throw error
        }
    }

    fun load(path: File): CompletableDeferred<Unit> {
        ensureInitialized()
        return CompletableDeferred<Unit>().apply {
            Libclash.load(this.asCompletion(), path.absolutePath)
        }
    }

    fun load(path: File, content: ByteArray): CompletableDeferred<Unit> {
        ensureInitialized()
        return CompletableDeferred<Unit>().apply {
            Libclash.loadFromBytes(this.asCompletion(), path.absolutePath, content)
        }
    }

    fun queryProviders(): List<Provider> {
        ensureInitialized()
        return Json.decodeFromString(Libclash.queryProviders())
    }

    fun updateProvider(type: Provider.Type, name: String): CompletableDeferred<Unit> {
        ensureInitialized()
        return CompletableDeferred<Unit>().apply {
            Libclash.updateProvider(this.asCompletion(), type.toString(), name)
        }
    }

    fun readSessionOverride(): ConfigurationOverride {
        ensureInitialized()
        return ConfigurationOverrideJson.decodeFromString(Libclash.readSessionOverride())
    }

    fun writeSessionOverride(configuration: ConfigurationOverride) {
        ensureInitialized()
        Libclash.writeSessionOverride(
            ConfigurationOverrideJson.encodeToString(ConfigurationOverride.serializer(), configuration)
        )
    }

    fun subscribeLogcat(): ReceiveChannel<LogMessage> {
        ensureInitialized()
        return Channel<LogMessage>(32).apply {
            val subscription = Libclash.subscribeLogcat(object : LogcatInterface {
                override fun received(jsonPayload: String): Boolean {
                    val message = runCatching {
                        Json.decodeFromString(LogMessage.serializer(), jsonPayload)
                    }.getOrNull() ?: return true

                    return !trySend(message).isClosed
                }
            })
            invokeOnClose { subscription.close() }
        }
    }

    fun setAgeSecretKey(key: String) {
        ensureInitialized()
        Libclash.setAgeSecretKey(key.trim())
    }

    fun decryptAge(content: String, secretKey: String?): String {
        ensureInitialized()
        return Libclash.decryptAge(content, secretKey.orEmpty())
    }

    fun validateAgeKeys(keys: String): Boolean {
        ensureInitialized()
        return Libclash.validateAgeKeys(keys)
    }
}

private val nextFetchTaskId = AtomicLong(1L)

private class MihomoCoreException(message: String) : Exception(message)

private fun CompletableDeferred<Unit>.asCompletion(): Completion = Completion { errorText ->
    if (errorText.isEmpty()) this@asCompletion.complete(Unit)
    else this@asCompletion.completeExceptionally(MihomoCoreException(errorText))
}
