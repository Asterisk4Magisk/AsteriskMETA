// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.mihomo

import android.content.Context
import app.AppState
import app.MihomoProfileState
import app.ResourceFileKind
import engine.mihomo.binding.MihomoBridge
import engine.network.ProxyCredentials
import features.resources.runtime.mihomoResourceFilesDir
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import utils.writeAtomically
import kotlin.time.Duration.Companion.milliseconds

internal data class ImportProvider(val kind: MihomoProviderType, val name: String)
internal data class ImportProgress(
    val providers: List<ImportProvider>,
    val ready: Set<ImportProvider> = emptySet(),
    val current: ImportProvider? = null,
    val failures: Map<ImportProvider, String> = emptyMap(),
)

/**
 * A candidate owns its private configuration and cache until the user accepts it.
 * Neither JNI session overrides nor the current controller are changed here.
 */
internal class MihomoProviderImport(private val context: Context) {
    private val live = context.mihomoResourceFilesDir().canonicalFile
    private val home = Files.createTempDirectory(context.cacheDir.toPath(), "profile-import-").toFile()
    private val providerRoot = File(live, CmfaProvidersDirectory).canonicalFile.toPath()
    private val files = linkedMapOf<ImportProvider, String>()
    private val requiredGroups = mutableMapOf<ImportProvider, List<ImportProvider>>()
    private val ready = mutableSetOf<ImportProvider>()
    private val original = mutableMapOf<String, Long>()
    private val order = mutableListOf<ImportProvider>()

    fun close() {
        home.deleteRecursively()
    }

    private fun String.profileText(key: String): String =
        if (startsWith("-----BEGIN AGE")) MihomoBridge.decryptAge(this, key) else this

    fun stage(state: AppState, profile: MihomoProfileState, source: String) {
        val content = source.profileText(profile.ageSecretKey)
        val config = if (profile.disableOverrides) {
            requireNotNull(content.loadMihomoProfileObject())
        } else {
            MihomoProfileFactory.compilePreview(context, state, profile, content, forImport = true).finalConfig
        }
        stageProviders(config.toMutableMap())
    }

    // A manual refresh must use the chosen download proxy, independently of
    // the profile's own groups and rules. Start with an empty cache.
    fun stageRefresh(source: String, key: String, proxy: ProxyCredentials?) {
        val kind = MihomoProviderType.Proxy
        val declarations = source.profileText(key).loadMihomoProfileObject()?.get(kind.topLevelKey).asProviderMap()
        val providers = linkedMapOf<String, Any?>()
        val paths = mutableSetOf<String>()
        val route = if (proxy == null) "DIRECT" else "subscription-download"
        for ([name, value] in declarations) {
            val entry = value.asProviderMap().normalizedProviderMap()
            if (name !is String || entry["type"] != "http" || entry["url"].asProviderTextOrNull() == null) continue
            val path = entry.cmfaProviderPath(kind.cmfaPrefix) ?: continue
            if (!paths.add(path)) continue
            val item = ImportProvider(kind, name)
            val target = "$CmfaProvidersDirectory/$path"
            registerProvider(item, target)
            order += item
            entry["path"] = target
            entry["proxy"] = route
            providers[name] = entry
        }
        if (providers.isEmpty()) return
        val config = linkedMapOf<String, Any?>(kind.topLevelKey to providers)
        if (proxy != null) {
            config["proxies"] = listOf(
                mapOf(
                    "name" to route, "type" to "socks5", "server" to proxy.host, "port" to proxy.port,
                    "username" to proxy.username, "password" to proxy.password,
                ),
            )
        }
        writePlan(config)
    }

    private fun registerProvider(item: ImportProvider, path: String) {
        val target = File(live, path).canonicalFile.toPath()
        require(target != providerRoot && target.startsWith(providerRoot)) { "Invalid provider path for ${item.name}" }
        // Usage headers arrive before the first provider payload.
        File(home, path).parentFile?.mkdirs()
        files[item] = path
    }

    private fun stageProviders(config: MutableMap<String, Any?>) {
        config.putCmfaRootProviderPaths(CmfaProvidersDirectory)
        val now = System.currentTimeMillis()
        val via = mutableMapOf<ImportProvider, String>()
        for (kind in MihomoProviderType.entries) {
            for ([name, value] in config[kind.topLevelKey].asProviderMap()) {
                val entry = value.asProviderMap()
                val type = entry["type"] as? String
                if (name !is String || (type != "http" && type != "file")) continue
                val path = entry["path"] as? String ?: continue
                val key = ImportProvider(kind, name)
                registerProvider(key, path)
                via[key] = entry["proxy"] as? String ?: ""
                val interval = entry["interval"]?.toString()?.toLongOrNull() ?: 0
                val age = (now - File(live, path).lastModified()) / 1000L
                if (type == "file" || interval <= 0 || age < interval) {
                    stageFile(path)
                    if (kind == MihomoProviderType.Proxy) stageFile(path + UsageSuffix)
                }
            }
        }
        if (files.isEmpty()) return
        // A provider may use a group backed by another provider. Publish its
        // dependencies first. Cycles are attempted once and never forced direct.
        val groups = (config["proxy-groups"] as? List<*>).orEmpty()
            .map { it.asProviderMap() }.associateBy { it["name"] }
        val visited = mutableSetOf<ImportProvider>()
        fun visit(item: ImportProvider) {
            if (item !in files || !visited.add(item)) return
            val proxy = via.getValue(item)
            val seen = mutableSetOf<String>()
            fun group(name: String) {
                if (!seen.add(name)) return
                val spec = groups[name] ?: return
                val members = (spec["use"] as? List<*>).orEmpty().filterIsInstance<String>()
                    .map { ImportProvider(MihomoProviderType.Proxy, it) }
                val proxies = (spec["proxies"] as? List<*>).orEmpty()
                // Mihomo can report EOF when the named group has no usable provider yet.
                if (name == proxy && proxies.isEmpty() && members.isNotEmpty() && members.all { it in files } &&
                    spec["include-all"] != true && spec["include-all-proxies"] != true
                ) requiredGroups[item] = members
                members.forEach(::visit)
                proxies.filterIsInstance<String>().forEach(::group)
            }
            group(proxy)
            order += item
        }
        files.keys.forEach(::visit)
        geo.forEach { stageFile(it.fileName) }
        writePlan(config)
    }

    private fun writePlan(config: Map<String, Any?>) {
        File(home, "config.yaml").writeText(dumpMihomoProfileYaml(config))
        File(home, "providers.json").writeText(JSONArray(order.map {
            JSONObject().put("name", it.name).put("kind", it.kind.name)
        }).toString())
    }

    private fun stageFile(path: String) {
        val source = File(live, path)
        val target = File(home, path)
        if (!source.isFile || target.exists()) return
        val modified = source.lastModified()
        source.copyTo(target)
        target.setLastModified(modified)
        original[path] = target.lastModified()
    }

    suspend fun load(key: String, progress: (ImportProgress) -> Unit): ImportProgress {
        if (order.isEmpty()) return ImportProgress(emptyList())
        val failures = linkedMapOf<ImportProvider, String>()
        fun snapshot() = ImportProgress(order, ready.toSet(), order.firstOrNull { it !in ready && it !in failures })
        progress(snapshot())
        val completed = withTimeoutOrNull(120_000L.milliseconds) {
            withContext(Dispatchers.IO) {
                val launcher = File(context.applicationInfo.nativeLibraryDir, BundledCore.launcherFileName)
                val builder = ProcessBuilder(launcher.path, "--prepare-providers", home.path)
                    .directory(home).redirectErrorStream(true)
                if (key.isNotBlank()) builder.environment()["CLASH_AGE_SECRET_KEY"] = key
                val child = builder.start()
                // A pipe read is blocking. Tear down the child from a different
                // coroutine even when cancellation occurs mid-request.
                val guard = launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        if (child.isAlive) child.destroyForcibly().waitFor()
                    }
                }
                try {
                    child.inputStream.bufferedReader().useLines { lines ->
                        for (line in lines) {
                            ensureActive()
                            if (!line.startsWith("provider\t")) continue
                            val event = JSONObject(line.substringAfter('\t'))
                            val item = ImportProvider(
                                MihomoProviderType.valueOf(event.getString("kind")), event.getString("name"),
                            )
                            val path = files[item] ?: continue
                            val error = event.getString("error")
                            if (error.isBlank() && File(home, path).isFile) {
                                ready += item
                            } else {
                                ready -= item
                                val group = requiredGroups[item]
                                failures[item] = if (group != null && group.none { it in ready } &&
                                    error.endsWith("EOF")
                                ) "proxy" else error.safeReason()
                            }
                            progress(snapshot())
                        }
                    }
                    child.waitFor()
                } finally {
                    guard.cancel()
                }
            }
        }
        for (item in order) {
            if (item !in ready) failures.putIfAbsent(item, if (completed == null) "timeout" else "unavailable")
        }
        return snapshot().copy(current = null, failures = failures)
    }

    // Publish only files accepted by the parser. Never copy the candidate
    // config, cache.db or a failed provider over the live profile.
    fun publish() {
        publishProviders()
        if (ready.isNotEmpty()) geo.forEach { publishFile(it.fileName) }
    }

    fun publishProviders() {
        for (provider in ready) {
            val path = files.getValue(provider)
            if (publishFile(path) && provider.kind == MihomoProviderType.Proxy) {
                publishFile(path + UsageSuffix)
            }
        }
    }

    private fun publishFile(path: String): Boolean {
        val source = File(home, path)
        if (!Files.isRegularFile(source.toPath(), LinkOption.NOFOLLOW_LINKS) ||
            source.lastModified() == original[path]
        ) return false
        val target = File(live, path)
        if (target.lastModified() > source.lastModified()) return false
        check(source.length() > 0) { "Empty provider resource" }
        target.parentFile?.mkdirs()
        // The child has exited. Move its validated files instead of copying large rule sets
        // while the subscription commit holds the state lock.
        try {
            Files.move(
                source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            writeAtomically(target) { output -> source.inputStream().use { it.copyTo(output) } }
        }
        return true
    }

    private companion object {
        const val UsageSuffix = ".subscription-userinfo"
        val geo = listOf(ResourceFileKind.GeoIp, ResourceFileKind.GeoSite, ResourceFileKind.Mmdb,
            ResourceFileKind.CountryMmdb, ResourceFileKind.Asn)
        val httpStatus = Regex("""\b[45]\d\d\b""")

        // Native download errors may include a subscription URL or credentials.
        fun String.safeReason(): String = when {
            contains("timeout", true) || contains("timed out", true) || contains("deadline exceeded", true) -> "timeout"
            contains("no proxy", true) || contains("no available proxy", true) -> "proxy"
            else -> httpStatus.find(this)?.value ?: "unavailable"
        }
    }
}
