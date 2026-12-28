// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.logs

import android.content.Context
import features.resources.runtime.mihomoResourceFilesDir
import java.io.File

internal fun Context.androidCoreLogErrorFile(): File {
    return File(androidClashLogDirectory(), "error.log")
}

internal fun Context.androidAppLogcatFile(): File {
    return File(androidClashLogDirectory(), "logcat.log")
}

private fun Context.androidClashLogDirectory(): File {
    return File(mihomoResourceFilesDir(), "logs").apply {
        mkdirs()
    }
}
