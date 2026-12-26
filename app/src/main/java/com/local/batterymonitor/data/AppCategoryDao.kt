package com.local.batterymonitor.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AppCategoryDao {
    @Query("SELECT * FROM app_categories ORDER BY sortOrder ASC, name ASC")
    fun observeCategories(): Flow<List<AppCategoryEntity>>

    @Query("SELECT * FROM app_categories ORDER BY sortOrder ASC, name ASC")
    suspend fun getCategories(): List<AppCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: AppCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(categories: List<AppCategoryEntity>)

    @Query("UPDATE app_categories SET name = :newName WHERE id = :id AND isBuiltIn = 0")
    suspend fun renameCategory(id: String, newName: String)

    @Query("DELETE FROM app_categories WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomCategory(id: String)

    @Query("SELECT * FROM app_category_overrides")
    fun observeOverrides(): Flow<List<AppCategoryOverrideEntity>>

    @Query("SELECT * FROM app_category_overrides")
    suspend fun getOverrides(): List<AppCategoryOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setOverride(override: AppCategoryOverrideEntity)

    @Query("UPDATE app_category_overrides SET categoryId = :targetCategoryId WHERE categoryId = :deletedCategoryId")
    suspend fun reassignCategory(deletedCategoryId: String, targetCategoryId: String = BuiltInCategories.OTHER)
}
