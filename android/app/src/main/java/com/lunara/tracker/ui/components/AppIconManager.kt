package com.lunara.tracker.ui.components

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Switches the Android launcher icon between Lumi's default Lunar Gold icon
 * and Lumi's warm red period icon.
 *
 * Updates are deferred until the app moves to the background (ON_STOP) so
 * toggling the active launcher alias never freezes or kills the foreground UI.
 */
object AppIconManager {

    private const val DEFAULT_ALIAS = "com.lunara.tracker.MainActivityDefault"
    private const val PERIOD_ALIAS = "com.lunara.tracker.MainActivityPeriod"

    @Volatile
    private var pendingPeriodActive: Boolean? = null

    fun scheduleIconSync(isPeriodActive: Boolean) {
        pendingPeriodActive = isPeriodActive
    }

    fun hasPendingSync(): Boolean = pendingPeriodActive != null

    fun applyPendingIconIfNeeded(context: Context) {
        val desired = pendingPeriodActive ?: return
        pendingPeriodActive = null
        syncLauncherIcon(context, desired)
    }

    fun syncLauncherIcon(context: Context, isPeriodActive: Boolean) {
        runCatching {
            val pm = context.packageManager
            val defaultComp = ComponentName(context.packageName, DEFAULT_ALIAS)
            val periodComp = ComponentName(context.packageName, PERIOD_ALIAS)

            val desiredDefault = if (isPeriodActive) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            val desiredPeriod = if (isPeriodActive) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }

            if (pm.getComponentEnabledSetting(defaultComp) != desiredDefault ||
                pm.getComponentEnabledSetting(periodComp) != desiredPeriod
            ) {
                // Enable the target alias first so the launcher always has an active entry.
                if (isPeriodActive) {
                    pm.setComponentEnabledSetting(periodComp, desiredPeriod, PackageManager.DONT_KILL_APP)
                    pm.setComponentEnabledSetting(defaultComp, desiredDefault, PackageManager.DONT_KILL_APP)
                } else {
                    pm.setComponentEnabledSetting(defaultComp, desiredDefault, PackageManager.DONT_KILL_APP)
                    pm.setComponentEnabledSetting(periodComp, desiredPeriod, PackageManager.DONT_KILL_APP)
                }
            }
        }
    }
}
