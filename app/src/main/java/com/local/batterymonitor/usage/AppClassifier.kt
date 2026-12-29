package com.local.batterymonitor.usage

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.local.batterymonitor.data.BuiltInCategories

enum class SystemGroup(val id: String, val label: String) {
    LAUNCHER("sys_launcher", "Launcher"),
    SYSTEM_UI("sys_ui", "System UI"),
    PHONE_CALLS("sys_phone", "Phone and calls"),
    KEYBOARD("sys_keyboard", "Keyboard"),
    GOOGLE_SERVICES("sys_google", "Google services"),
    OEM_APPS("sys_oem", "Phone maker apps"),
    SETTINGS("sys_settings", "Settings"),
    OTHER_SYSTEM("sys_other", "Other system")
}

data class ResolvedAppInfo(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val systemGroup: SystemGroup?,
    val autoCategoryId: String,
    val categoryReason: String,
    val icon: Drawable?
)

class AppClassifier(context: Context) {
    private val pm = context.applicationContext.packageManager
    private val cache = mutableMapOf<String, ResolvedAppInfo>()

    fun clearCache() {
        cache.clear()
    }

    fun resolve(packageName: String): ResolvedAppInfo {
        return cache.getOrPut(packageName) {
            val appInfo = try {
                pm.getApplicationInfo(packageName, 0)
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
            val label = if (appInfo != null) {
                pm.getApplicationLabel(appInfo).toString()
            } else {
                packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }
            val isOsSystem = if (appInfo != null) {
                (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            } else {
                false
            }
            val (autoCategory, reason) = classifyOffline(packageName, label, appInfo)

            // User-facing preinstalled apps (Chrome, YouTube, Camera, Gallery, Maps, etc.)
            // are treated as normal apps in their own category rather than buried in System.
            val isUserFacingPreinstalled = packageName in PopularAppsCatalog.USER_FACING_PREINSTALLED ||
                (isOsSystem && hasLaunchIntent(packageName) && autoCategory != BuiltInCategories.UNCATEGORISED && !isCoreSystemPackage(packageName))
            val treatAsSystem = isOsSystem && !isUserFacingPreinstalled
            val sysGroup = if (treatAsSystem) classifySystemGroup(packageName, label) else null

            val icon = try {
                if (appInfo != null) pm.getApplicationIcon(appInfo) else null
            } catch (_: Throwable) {
                null
            }

            ResolvedAppInfo(
                packageName = packageName,
                label = label,
                isSystemApp = treatAsSystem,
                systemGroup = sysGroup,
                autoCategoryId = autoCategory,
                categoryReason = reason,
                icon = icon
            )
        }
    }

    /**
     * 4-tier offline classification order (tier 1 = manual override is checked in repository):
     * 2. Bundled popular global + Indian apps catalog
     * 3. Android ApplicationInfo.category / FLAG_IS_GAME
     * 4. Uncategorised
     */
    private fun classifyOffline(pkg: String, label: String, appInfo: ApplicationInfo?): Pair<String, String> {
        PopularAppsCatalog.lookup(pkg, label)?.let { catId ->
            return catId to "Built-in app list"
        }

        if (appInfo != null) {
            @Suppress("DEPRECATION")
            val isLegacyGame = (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            if (isLegacyGame || appInfo.category == ApplicationInfo.CATEGORY_GAME) {
                return BuiltInCategories.GAMES to "Android game flag"
            }
            val osCat = when (appInfo.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> BuiltInCategories.SOCIAL_MEDIA
                ApplicationInfo.CATEGORY_AUDIO,
                ApplicationInfo.CATEGORY_VIDEO -> BuiltInCategories.ENTERTAINMENT
                ApplicationInfo.CATEGORY_IMAGE -> BuiltInCategories.CAMERA_PHOTOS
                ApplicationInfo.CATEGORY_MAPS -> BuiltInCategories.TRAVEL_MAPS
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> BuiltInCategories.PRODUCTIVE
                ApplicationInfo.CATEGORY_NEWS -> BuiltInCategories.BROWSING
                else -> null
            }
            if (osCat != null) {
                return osCat to "Android app category"
            }
        }

        return BuiltInCategories.UNCATEGORISED to "Not recognised"
    }

    private fun classifySystemGroup(pkg: String, label: String): SystemGroup {
        val p = pkg.lowercase()
        val l = label.lowercase()
        return when {
            p.contains("launcher") || p.contains("home") && (p.contains("sec") || p.contains("pixel") || p.contains("oneui")) ||
                l.contains("one ui home") -> SystemGroup.LAUNCHER

            p == "com.android.systemui" || p.contains("systemui") || p.contains("aodservice") ||
                p.contains("keyguard") -> SystemGroup.SYSTEM_UI

            p.contains("dialer") || p.contains("incallui") || p.contains("telecom") ||
                p.contains("telephony") || p.contains("call") || p.contains("ims") ||
                p.contains("carrier") -> SystemGroup.PHONE_CALLS

            p.contains("honeyboard") || p.contains("inputmethod") || p.contains("keyboard") ||
                p.contains("gboard") || p.contains("swiftkey") -> SystemGroup.KEYBOARD

            p.startsWith("com.google.android.gms") || p.startsWith("com.google.android.gsf") ||
                p == "com.android.vending" || p.startsWith("com.google.android.ext") ||
                p.contains("googlequicksearchbox") || p.contains("play.") -> SystemGroup.GOOGLE_SERVICES

            p == "com.android.settings" || p.contains("settings") || p.contains("bixby") ||
                p.contains("lool") || p.contains("devicecare") -> SystemGroup.SETTINGS

            p.startsWith("com.samsung.") || p.startsWith("com.sec.") || p.startsWith("com.oneplus.") ||
                p.startsWith("com.motorola.") || p.startsWith("com.miui.") || p.startsWith("com.xiaomi.") ||
                p.startsWith("com.oplus.") -> SystemGroup.OEM_APPS

            else -> SystemGroup.OTHER_SYSTEM
        }
    }

    private fun isCoreSystemPackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p == "com.android.systemui" ||
            p == "com.android.settings" ||
            p.contains("launcher") ||
            p.contains("honeyboard") ||
            p.contains("inputmethod") ||
            p.startsWith("com.google.android.gms")
    }

    private fun hasLaunchIntent(packageName: String): Boolean {
        return runCatching { pm.getLaunchIntentForPackage(packageName) != null }.getOrDefault(false)
    }
}
