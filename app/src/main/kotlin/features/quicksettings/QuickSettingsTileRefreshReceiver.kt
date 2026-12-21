// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.quicksettings

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import features.boot.restoreTrafficStats

/** Runtime events the ROOT supervisor sends by explicit component; the intent carries no state. */
class QuickSettingsTileRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ProxyQuickSettingsTileService.refreshIfListening()
        restoreTrafficStats(context)
    }
}
