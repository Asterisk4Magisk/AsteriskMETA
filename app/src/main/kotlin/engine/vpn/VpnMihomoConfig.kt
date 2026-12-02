// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.vpn

import android.content.Context
import android.os.Process
import app.effectiveLocalDnsEnabled
import engine.hevtun.HevSocks5TunnelConfig
import engine.hevtun.HevSocks5TunnelConfigFileName
import engine.hevtun.HevSocks5TunnelLogFileName
import engine.hevtun.hevSocks5TunnelLogFile
import engine.hevtun.hevSocks5TunnelSocksTargetAddress
import engine.mihomo.DefaultMihomoTunCongestionController
import engine.mihomo.MihomoCoreLogPaths
import engine.mihomo.MihomoProfileFactory
import engine.mihomo.binding.model.ConfigurationOverride
import engine.mihomo.effectiveMihomoTunCongestionController
import engine.mihomo.mihomoControllerSocket
import engine.mihomo.prepareMihomoCoreLogPaths
import engine.mihomo.raw.MihomoRawControllerConfig
import engine.mihomo.raw.provesDnsHijack
import engine.mihomo.raw.runtimeIpv6Enabled
import engine.mihomo.selectedMihomoProfileOrNull
import utils.sha256Hex
import engine.proxy.LocalProxyLoopbackAddress
import engine.proxy.LocalProxyOptions
import engine.proxy.ProxyEngineStartRequest
import engine.proxy.flowMetadataOptions
import engine.proxy.toLocalProxyOptions
import engine.proxy.toLocalProxyOptionsOrNull
import features.resources.runtime.prepareMihomoResourceFilePaths
import java.io.File
import system.toAndroidUserId
import utils.writeAtomically

internal class VpnServiceStartConfig(
    val sessionName: String,
    val mtu: Int = VpnDefaults.MTU,
    val ipv4Address: String = defaultIpv4TunAddress.address,
    val ipv4PrefixLength: Int = defaultIpv4TunAddress.prefixLength,
    val ipv6Address: String? = null,
    val ipv6PrefixLength: Int = defaultIpv6TunAddress.prefixLength,
    val enableIpv6: Boolean = false,
    val bypassPrivateAddresses: Boolean = false,
    val enableLocalDns: Boolean = true,
    val dnsServers: List<String>,
    val mihomoProfilePath: String,
    val mihomoProfileSignature: String,
    val ageSecretKey: String = "",
    val mihomoTunStack: String,
    val mihomoTunCongestionController: String = DefaultMihomoTunCongestionController,
    val applicationPolicy: VpnApplicationPolicy,
    val localProxyOptions: LocalProxyOptions,
    val appendHttpProxyOptions: VpnAppendHttpProxyOptions,
    val coreLogPaths: MihomoCoreLogPaths,
    val dataDir: String = "",
    val hevSocks5TunnelConfig: HevSocks5TunnelConfig? = null,
    // Standby is loaded in-process; it must not replace the ROOT/boot service profile.
    val standbyProfileContent: ByteArray? = null,
    val sessionOverride: ConfigurationOverride? = null,
)

internal object VpnMihomoConfigFactory {
    fun create(
        context: Context,
        request: ProxyEngineStartRequest,
        exposePorts: Boolean = true,
    ): VpnServiceStartConfig {
        val appState = request.appState
        val rawConfig = request.rawConfig
        val coreLogPaths = context.prepareMihomoCoreLogPaths()
        val resourceFilePaths = context.prepareMihomoResourceFilePaths()
        val tunOptions = appState.toTunOptions()
        val localProxyOptions = rawConfig?.toLocalProxyOptionsOrNull()
            ?: appState.toLocalProxyOptions().takeIf { rawConfig == null }
            ?: LocalProxyOptions(LocalProxyLoopbackAddress, 0, "", "")
        val appendHttpProxyOptions = if (exposePorts && localProxyOptions.port > 0) {
            appState.toVpnAppendHttpProxyOptions(localProxyOptions)
        } else {
            VpnAppendHttpProxyOptions.Disabled
        }
        val profilePath = File(resourceFilePaths.dataDir, "config.yaml").absolutePath
        val profileBytes = request.preparedMihomoProfileBytes
            ?: MihomoProfileFactory.buildProfileBytes(
                context, appState, exposePorts = exposePorts, useRootProviderPaths = false,
            )
        val profileSignature = profileBytes.sha256Hex()
        val ageSecretKey = appState.selectedMihomoProfileOrNull()?.ageSecretKey.orEmpty()
        val runtimeIpv6 = rawConfig.runtimeIpv6Enabled(appState.enableIpv6)
        if (exposePorts) {
            writeAtomically(File(profilePath)) { output ->
                output.write(profileBytes)
            }
        }

        return VpnServiceStartConfig(
            sessionName = "AsteriskMETA",
            mtu = tunOptions.mtu,
            ipv4Address = tunOptions.ipv4Address.address,
            ipv4PrefixLength = tunOptions.ipv4Address.prefixLength,
            enableIpv6 = runtimeIpv6,
            ipv6Address = if (runtimeIpv6) tunOptions.ipv6Address.address else null,
            ipv6PrefixLength = tunOptions.ipv6Address.prefixLength,
            bypassPrivateAddresses = appState.enableVpnPrivateAddressBypass,
            enableLocalDns = if (rawConfig == null) {
                appState.effectiveLocalDnsEnabled
            } else {
                appState.enableLocalDns && rawConfig.provesDnsHijack(appState.runMode, appState.enableVpnHevTun)
            },
            dnsServers = tunOptions.dnsServers,
            mihomoProfilePath = profilePath,
            mihomoProfileSignature = profileSignature,
            standbyProfileContent = profileBytes.takeUnless { exposePorts },
            ageSecretKey = ageSecretKey,
            sessionOverride = rawConfig?.controller?.vpnSessionOverride(context.mihomoControllerSocket()),
            mihomoTunStack = rawConfig?.tunInbound?.value?.stack ?: MihomoProfileFactory.tunStack(appState),
            mihomoTunCongestionController = if (rawConfig == null) {
                appState.effectiveMihomoTunCongestionController
            } else {
                rawConfig.tunInbound.value?.congestionController.orEmpty()
            },
            applicationPolicy = appState.toVpnApplicationPolicy(Process.myUid().toAndroidUserId()),
            localProxyOptions = localProxyOptions,
            appendHttpProxyOptions = appendHttpProxyOptions,
            coreLogPaths = coreLogPaths,
            dataDir = resourceFilePaths.dataDir,
            hevSocks5TunnelConfig = buildVpnHevSocks5TunnelConfig(
                dataDir = resourceFilePaths.dataDir,
                coreLogPaths = coreLogPaths,
                localProxyOptions = if (appState.enableVpnHevTun) {
                    context.flowMetadataOptions()
                } else {
                    localProxyOptions
                },
                tunOptions = tunOptions,
                enableIpv6 = runtimeIpv6,
                useHevTun = appState.enableVpnHevTun,
            ),
        )
    }
}

internal fun MihomoRawControllerConfig.vpnSessionOverride(defaultSocket: File): ConfigurationOverride {
    val configuredSocket = File(externalControllerUnix.ifBlank { defaultSocket.absolutePath })
    val socket = if (configuredSocket.isAbsolute) {
        configuredSocket
    } else {
        File(defaultSocket.parentFile, configuredSocket.path)
    }
    return ConfigurationOverride(
        externalController = externalController,
        externalControllerTLS = externalControllerTls,
        externalControllerUnix = socket.absolutePath,
        secret = secret,
    )
}

internal fun buildVpnHevSocks5TunnelConfig(
    dataDir: String,
    coreLogPaths: MihomoCoreLogPaths,
    localProxyOptions: LocalProxyOptions,
    tunOptions: TunOptions,
    enableIpv6: Boolean,
    useHevTun: Boolean = true,
): HevSocks5TunnelConfig? {
    if (!useHevTun) return null
    return HevSocks5TunnelConfig(
        configPath = File(dataDir, HevSocks5TunnelConfigFileName).absolutePath,
        logPath = coreLogPaths.hevSocks5TunnelLogFile(HevSocks5TunnelLogFileName).absolutePath,
        socksAddress = hevSocks5TunnelSocksTargetAddress(localProxyOptions),
        socksPort = localProxyOptions.port,
        socksUsername = localProxyOptions.username,
        socksPassword = localProxyOptions.password,
        mtu = tunOptions.mtu,
        ipv4Address = tunOptions.ipv4Address.address,
        ipv6Address = tunOptions.ipv6Address.address.takeIf { enableIpv6 },
        tunnelName = "asterisk0",
        enableMultiQueue = true,
        enableTcpFastOpen = true,
    )
}
