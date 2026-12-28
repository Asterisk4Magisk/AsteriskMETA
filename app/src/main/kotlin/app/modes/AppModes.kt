// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package app.modes

import android.os.Build

const val RunModeVpnService = 0
const val RunModeTproxy = 1
const val RunModeTun2Socks = 2
const val RunModeTun = 3
const val RunModeBpf2Socks = 4

fun Int.isRootRunMode(): Boolean {
    return supportsRootEbpfMatcher() ||
        this == RunModeTun ||
        this == RunModeBpf2Socks
}

internal fun Int.usesRootSocksBridge(): Boolean = this == RunModeTun2Socks || this == RunModeBpf2Socks

fun Int.supportsRootEbpfMatcher(): Boolean {
    return this == RunModeTproxy || this == RunModeTun2Socks
}

fun Int.isRootSleepSupportAvailable(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && isRootRunMode()

// AEN1 mode bits are independent of the application's run-mode identifiers.
internal fun Int.enhancementModeBit(): Int = when (this) {
    RunModeTproxy -> 1
    RunModeTun2Socks -> 2
    RunModeBpf2Socks -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) 4 else 0
    else -> 0
}

fun Int.supportsAppListEnhancement(): Boolean = enhancementModeBit() != 0


const val MihomoModeRule = 0
const val MihomoModeGlobal = 1
const val MihomoModeDirect = 2

const val MihomoTunStackGvisor = 1
const val MihomoTunStackMixed = 2
const val MihomoTunStackMips = 3

const val ProxyAppListModeBlacklist = 0
const val ProxyAppListModeWhitelist = 1
const val ProxyAppListModeGlobal = 2

const val MihomoProxyLayoutAuto = 0
const val MihomoProxyLayoutSingle = 1
const val MihomoProxyLayoutDouble = 2
const val MihomoProxyLayoutMultiple = 3

const val MihomoProxyGroupLayoutExpandable = 0
const val MihomoProxyGroupLayoutTabs = 1

const val MihomoProxySortDefault = 0
const val MihomoProxySortName = 1
const val MihomoProxySortDelay = 2
