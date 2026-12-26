package com.local.batterymonitor.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.local.batterymonitor.ui.theme.AppThemeId

/**
 * Safely switches between launcher activity-alias icons for ALL 5 themes:
 * - Always enables the target alias FIRST before disabling the others so exactly one is active.
 * - Uses DONT_KILL_APP.
 * - Skips any package manager write when the desired alias is already the sole active alias.
 */
object AppIconManager {
    private const val ALIAS_DEFAULT = "com.local.batterymonitor.MainActivityDefault"
    private const val ALIAS_AMOLED = "com.local.batterymonitor.MainActivityAmoled"
    private const val ALIAS_NOTHING = "com.local.batterymonitor.MainActivityNothing"
    private const val ALIAS_MATERIAL = "com.local.batterymonitor.MainActivityMaterialYou"
    private const val ALIAS_LIGHT = "com.local.batterymonitor.MainActivityLight"

    private val ALL_ALIASES = listOf(
        ALIAS_DEFAULT,
        ALIAS_AMOLED,
        ALIAS_NOTHING,
        ALIAS_MATERIAL,
        ALIAS_LIGHT
    )

    fun syncLauncherIcon(
        context: Context,
        matchIconToTheme: Boolean,
        selectedTheme: AppThemeId
    ) {
        val targetName = if (!matchIconToTheme) {
            ALIAS_DEFAULT
        } else {
            when (selectedTheme) {
                AppThemeId.ONE_UI -> ALIAS_DEFAULT
                AppThemeId.AMOLED_BLACK -> ALIAS_AMOLED
                AppThemeId.NOTHING -> ALIAS_NOTHING
                AppThemeId.MATERIAL_YOU -> ALIAS_MATERIAL
                AppThemeId.LIGHT -> ALIAS_LIGHT
            }
        }

        val pm = context.applicationContext.packageManager
        val pkg = context.packageName

        fun isEffectivelyEnabled(aliasName: String): Boolean {
            val state = pm.getComponentEnabledSetting(ComponentName(pkg, aliasName))
            return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && aliasName == ALIAS_DEFAULT)
        }

        val alreadyExactMatch = ALL_ALIASES.all { alias ->
            if (alias == targetName) isEffectivelyEnabled(alias) else !isEffectivelyEnabled(alias)
        }
        if (alreadyExactMatch) return

        // Enable target FIRST so there is always at least one valid launcher icon.
        pm.setComponentEnabledSetting(
            ComponentName(pkg, targetName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        // Disable all other aliases.
        for (alias in ALL_ALIASES) {
            if (alias != targetName && isEffectivelyEnabled(alias)) {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, alias),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
