package com.local.batterymonitor.usage

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.local.batterymonitor.data.BuiltInCategories

data class ResolvedAppInfo(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val autoCategoryId: String,
    val icon: Drawable?
)

class AppClassifier(context: Context) {
    private val pm = context.applicationContext.packageManager
    private val cache = mutableMapOf<String, ResolvedAppInfo>()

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
            val isSystem = if (appInfo != null) {
                (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            } else {
                false
            }
            val icon = try {
                if (appInfo != null) pm.getApplicationIcon(appInfo) else null
            } catch (_: Throwable) {
                null
            }
            val autoCategory = guessCategory(packageName, label, appInfo)
            ResolvedAppInfo(
                packageName = packageName,
                label = label,
                isSystemApp = isSystem,
                autoCategoryId = autoCategory,
                icon = icon
            )
        }
    }

    private fun guessCategory(pkg: String, label: String, appInfo: ApplicationInfo?): String {
        val p = pkg.lowercase()
        val l = label.lowercase()

        // Explicit package heuristics first (higher precision than OS bucket)
        when {
            p.contains("dialer") || p.contains("incallui") || p.contains("telecom") ||
                p.contains("phone") && !p.contains("headphones") ||
                p.contains("zoom") || p.contains("teams") || p.contains("meet") || p.contains("skype") ->
                return BuiltInCategories.CALLING

            p.contains("whatsapp") || p.contains("telegram") || p.contains("signal") ||
                p.contains("messaging") || p.contains("mms") || p.contains("messenger") ||
                p.contains("discord") || p.contains("viber") || p.contains("slack") ->
                return BuiltInCategories.MESSAGING

            p.contains("instagram") || p.contains("facebook") || p.contains("twitter") ||
                p.contains("reddit") || p.contains("snapchat") || p.contains("tiktok") ||
                p.contains("musically") || p.contains("linkedin") || p.contains("pinterest") ||
                p.contains("threads") || p.contains("barcelona") ->
                return BuiltInCategories.SOCIAL_MEDIA

            p.contains("chrome") || p.contains("sbrowser") || p.contains("firefox") ||
                p.contains("opera") || p.contains("brave") || p.contains("edge") ||
                p.contains("duckduckgo") || p.contains("browser") || l.contains("browser") ->
                return BuiltInCategories.BROWSING

            p.contains("youtube") || p.contains("netflix") || p.contains("primevideo") ||
                p.contains("hotstar") || p.contains("spotify") || p.contains("twitch") ||
                p.contains("disney") || p.contains("vlc") || p.contains("plex") ||
                p.contains("music") || p.contains("podcast") ||
                p.contains("camera") || p.contains("gallery") || p.contains("photos") ||
                p.contains("photoretouching") ->
                return BuiltInCategories.ENTERTAINMENT

            p.contains("docs") || p.contains("sheets") || p.contains("slides") ||
                p.contains("office") || p.contains("notion") || p.contains("notes") ||
                p.contains("calendar") || p.contains("gmail") || p.contains("outlook") ||
                p.contains("keep") || p.contains("drive") || p.contains("todo") ||
                p.contains("tasks") || p.contains("pdf") || p.contains("acrobat") ||
                p.contains("batterymonitor") || p.contains("paisa") || p.contains("spay") ||
                p.contains("wallet") || p.contains("gpay") || p.contains("paytm") ||
                p.contains("phonepe") || p.contains("shealth") || p.contains("health") ||
                p.contains("fitness") || p.contains("file.explorer") || p.contains("files") ||
                p.contains("myfiles") || p.contains("apps.adm") || p.contains("findmy") ||
                p.contains("maps") || p.contains("calculator") || p.contains("clock") ||
                p.contains("weather") || p.contains("contacts") ->
                return BuiltInCategories.PRODUCTIVE
        }

        // Fall back to Android's ApplicationInfo.category
        return when (appInfo?.category) {
            ApplicationInfo.CATEGORY_GAME -> BuiltInCategories.GAMES
            ApplicationInfo.CATEGORY_SOCIAL -> BuiltInCategories.SOCIAL_MEDIA
            ApplicationInfo.CATEGORY_AUDIO,
            ApplicationInfo.CATEGORY_VIDEO,
            ApplicationInfo.CATEGORY_IMAGE -> BuiltInCategories.ENTERTAINMENT
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> BuiltInCategories.PRODUCTIVE
            else -> BuiltInCategories.OTHER
        }
    }
}
