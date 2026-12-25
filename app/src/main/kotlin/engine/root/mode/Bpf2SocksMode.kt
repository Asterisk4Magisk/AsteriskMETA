// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.root.mode

import engine.mihomo.raw.runtimeIpv6Enabled
import engine.proxy.toLocalProxyOptions
import engine.root.config.RootConfigBuildContext
import engine.root.config.RootModeStartConfig
import engine.root.config.bpf2SocksBridgePortValue
import engine.root.config.buildAsteriskdConfig
import engine.root.daemon.config.AsteriskdBpf2SocksHelper
import engine.root.daemon.config.AsteriskdMode
import engine.root.daemon.config.AsteriskdModeOptions

private const val RootBpf2SocksListenAddress = "0.0.0.0"

internal fun RootConfigBuildContext.buildBpf2SocksStartConfig(): RootModeStartConfig {
    val appState = appState
    val bridgePort = appState.bpf2SocksBridgePortValue()
    require(bridgePort != bridgeOptions.port) { "BPF bridge and SOCKS5 ports must differ" }
    val rootStartConfig = buildRootStartConfig()
    val iptablesConfig = buildRootIptablesConfig().copy(enableEbpfRules = true)
    require(rootStartConfig.enableIpv6 == rawConfig.runtimeIpv6Enabled(appState.enableIpv6))
    return RootModeStartConfig(
        root = rootStartConfig,
        localProxyOptions = appState.toLocalProxyOptions(rawConfig),
        asteriskdConfig = rootStartConfig.buildAsteriskdConfig(
            mode = AsteriskdMode.Bpf2Socks,
            iptablesConfig = iptablesConfig,
            virtualInterfaces = emptyList(),
            modeOptions = AsteriskdModeOptions(transparentPort = null, tunnelName = null),
            helper = AsteriskdBpf2SocksHelper(
                executablePath = rootStartConfig.runtimePaths.bpf2SocksExecutablePath,
                bridgeListenAddress = RootBpf2SocksListenAddress,
                bridgePort = bridgePort,
                socksHost = bridgeOptions.listenAddress,
                socksPort = bridgeOptions.port,
                flowMetadataToken = bridgeOptions.password,
            ),
        ),
    )
}
