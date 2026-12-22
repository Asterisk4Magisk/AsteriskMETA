// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package engine.mihomo.runtime

import app.modes.isRootRunMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class MihomoRuntimeBackend {
    Bridge,
    Api,
}

internal suspend fun resolveMihomoInteractiveBackend(
    runMode: Int,
    backend: MihomoRuntimeBackend,
    isApiAvailable: () -> Boolean,
): MihomoRuntimeBackend {
    if (backend == MihomoRuntimeBackend.Api || !runMode.isRootRunMode()) return backend
    // A cold app may not have discovered the running ROOT core yet. Probe off the UI thread.
    return withContext(Dispatchers.IO) {
        if (isApiAvailable()) MihomoRuntimeBackend.Api else backend
    }
}
