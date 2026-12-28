// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package system

import android.app.Activity
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal fun Context.hasUsageAccess(): Boolean =
    getSystemService(AppOpsManager::class.java).checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        packageName,
    ) == AppOpsManager.MODE_ALLOWED

internal fun Context.currentUserSerial(): Long =
    getSystemService(UserManager::class.java).getSerialNumberForUser(Process.myUserHandle())

internal fun Activity.openUsageAccessSettings(): Boolean {
    // The app-specific screen was added in Android 10 and is absent on some ROMs.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val details = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, "package:$packageName".toUri())
        if (runCatching { startActivity(details) }.isSuccess) return true
    }
    return runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }.isSuccess
}

internal sealed interface ForegroundAppResult {
    data object Disabled : ForegroundAppResult
    data object Loading : ForegroundAppResult
    data object PermissionRequired : ForegroundAppResult
    data object Unknown : ForegroundAppResult
    data class Resolved(val packageName: String) : ForegroundAppResult
}

internal class AndroidForegroundAppResolver(private val context: Context) {
    suspend fun resolve(openedAtMillis: Long, panelClass: String): ForegroundAppResult = withContext(Dispatchers.IO) {
        if (!context.hasUsageAccess()) return@withContext ForegroundAppResult.PermissionRequired
        val users = context.getSystemService(UserManager::class.java)
        if (!users.isUserUnlocked || context.getSystemService(KeyguardManager::class.java).isDeviceLocked) {
            return@withContext ForegroundAppResult.Unknown
        }
        // Usage events are sent through a system handler after lifecycle changes.
        for (waitMillis in listOf(150L, 350L)) {
            delay(waitMillis)
            val events = query(openedAtMillis) ?: return@withContext ForegroundAppResult.Unknown
            val source = resolveForegroundAppTransition(events, context.packageName, panelClass, openedAtMillis)
            if (source != null) return@withContext ForegroundAppResult.Resolved(source)
        }
        ForegroundAppResult.Unknown
    }

    private fun query(openedAtMillis: Long): List<ForegroundAppEvent>? {
        val now = System.currentTimeMillis()
        if (now < openedAtMillis || now - openedAtMillis > MaxQueryDelayMillis) return null
        val startMillis = openedAtMillis - ForegroundAppLookbackMillis
        val manager = context.getSystemService(UsageStatsManager::class.java)
        val events = try {
            if (Build.VERSION.SDK_INT >= 35) {
                val query = UsageEventsQuery.Builder(startMillis, now + 1L)
                    .setEventTypes(
                        UsageEvents.Event.ACTIVITY_RESUMED,
                        UsageEvents.Event.ACTIVITY_PAUSED,
                        UsageEvents.Event.ACTIVITY_STOPPED,
                        UsageEvents.Event.KEYGUARD_SHOWN,
                        UsageEvents.Event.DEVICE_SHUTDOWN,
                    )
                    .build()
                manager.queryEvents(query)
            } else {
                @Suppress("DEPRECATION")
                manager.queryEvents(startMillis, now + 1L)
            }
        } catch (_: SecurityException) {
            return null
        } ?: return null
        val result = mutableListOf<ForegroundAppEvent>()
        val event = UsageEvents.Event()
        var count = 0
        while (events.hasNextEvent()) {
            if (++count > MaxUsageEvents) return null
            events.getNextEvent(event)
            val type = when (event.eventType) {
                ActivityResumed -> ForegroundEventType.Resumed
                ActivityPaused -> ForegroundEventType.Paused
                ActivityStopped -> ForegroundEventType.Stopped
                KeyguardShown, DeviceShutdown -> ForegroundEventType.Barrier
                else -> continue
            }
            result += ForegroundAppEvent(event.packageName.orEmpty(), event.className.orEmpty(), type, event.timeStamp)
        }
        return result
    }
}

private const val MaxQueryDelayMillis = 5_000L
private const val MaxUsageEvents = 4_096

// The resume/pause values also cover MOVE_TO_FOREGROUND/BACKGROUND on API 26–28.
private const val ActivityResumed = 1
private const val ActivityPaused = 2
private const val ActivityStopped = 23
private const val KeyguardShown = 17
private const val DeviceShutdown = 26
