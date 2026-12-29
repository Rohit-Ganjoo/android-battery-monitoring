package com.local.batterymonitor.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_categories")
data class AppCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val sortOrder: Int
)

@Entity(tableName = "app_category_overrides")
data class AppCategoryOverrideEntity(
    @PrimaryKey val packageName: String,
    val categoryId: String
)

object BuiltInCategories {
    const val PRODUCTIVE = "productive"
    const val SOCIAL_MEDIA = "social_media"
    const val CALLING = "calling"
    const val MESSAGING = "messaging"
    const val ENTERTAINMENT = "entertainment"
    const val GAMES = "games"
    const val BROWSING = "browsing"
    const val FINANCE = "finance"
    const val SHOPPING = "shopping"
    const val CAMERA_PHOTOS = "camera_photos"
    const val TRAVEL_MAPS = "travel_maps"
    const val EDUCATION = "education"
    const val TOOLS = "tools"
    const val OTHER = "other"
    const val UNCATEGORISED = "uncategorised"

    val ALL = listOf(
        AppCategoryEntity(PRODUCTIVE, "Productive", isBuiltIn = true, sortOrder = 0),
        AppCategoryEntity(SOCIAL_MEDIA, "Social Media", isBuiltIn = true, sortOrder = 1),
        AppCategoryEntity(CALLING, "Calling", isBuiltIn = true, sortOrder = 2),
        AppCategoryEntity(MESSAGING, "Messaging", isBuiltIn = true, sortOrder = 3),
        AppCategoryEntity(ENTERTAINMENT, "Entertainment", isBuiltIn = true, sortOrder = 4),
        AppCategoryEntity(GAMES, "Games", isBuiltIn = true, sortOrder = 5),
        AppCategoryEntity(BROWSING, "Browsing", isBuiltIn = true, sortOrder = 6),
        AppCategoryEntity(FINANCE, "Finance and Payments", isBuiltIn = true, sortOrder = 7),
        AppCategoryEntity(SHOPPING, "Shopping", isBuiltIn = true, sortOrder = 8),
        AppCategoryEntity(CAMERA_PHOTOS, "Camera and Photos", isBuiltIn = true, sortOrder = 9),
        AppCategoryEntity(TRAVEL_MAPS, "Travel and Maps", isBuiltIn = true, sortOrder = 10),
        AppCategoryEntity(EDUCATION, "Education", isBuiltIn = true, sortOrder = 11),
        AppCategoryEntity(TOOLS, "Tools", isBuiltIn = true, sortOrder = 12),
        AppCategoryEntity(OTHER, "Other", isBuiltIn = true, sortOrder = 13),
        AppCategoryEntity(UNCATEGORISED, "Uncategorised", isBuiltIn = true, sortOrder = 14)
    )
}
