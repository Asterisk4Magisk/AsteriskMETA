// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TrafficStatsRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> restoreTrafficStats(context, boot = true)
            Intent.ACTION_MY_PACKAGE_REPLACED -> restoreTrafficStats(context, packageUpdated = true)
        }
    }
}
