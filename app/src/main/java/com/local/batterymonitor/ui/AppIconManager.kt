package com.local.batterymonitor.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.local.batterymonitor.ui.theme.AppThemeId

/**
 * Safely switches between launcher activity-alias icons:
 * - Always enables the target alias BEFORE disabling the old one so exactly one is enabled.
 * - Uses DONT_KILL_APP.
 * - Skips any package manager write when the desired alias is already active.
 */
object AppIconManager {
    private const val ALIAS_DEFAULT = "com.local.batterymonitor.MainActivityDefault"
    private const val ALIAS_NOTHING = "com.local.batterymonitor.MainActivityNothing"

    fun syncLauncherIcon(
        context: Context,
        matchIconToTheme: Boolean,
        selectedTheme: AppThemeId
    ) {
        val useNothing = matchIconToTheme && selectedTheme == AppThemeId.NOTHING
        val targetName = if (useNothing) ALIAS_NOTHING else ALIAS_DEFAULT
        val oldName = if (useNothing) ALIAS_DEFAULT else ALIAS_NOTHING

        val pm = context.applicationContext.packageManager
        val pkg = context.packageName
        val targetComponent = ComponentName(pkg, targetName)
        val oldComponent = ComponentName(pkg, oldName)

        val targetState = pm.getComponentEnabledSetting(targetComponent)
        val oldState = pm.getComponentEnabledSetting(oldComponent)

        val targetAlreadyEnabled = targetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (targetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && targetName == ALIAS_DEFAULT)
        val oldAlreadyDisabled = oldState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            (oldState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && oldName == ALIAS_NOTHING)

        if (targetAlreadyEnabled && oldAlreadyDisabled) {
            return
        }

        // Enable target FIRST, then disable old — guarantees at least one launcher entry at all times.
        pm.setComponentEnabledSetting(
            targetComponent,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        pm.setComponentEnabledSetting(
            oldComponent,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }
}
