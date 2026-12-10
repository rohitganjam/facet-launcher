package com.facetlauncher.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryOverrideDao {
    @Query("SELECT * FROM category_overrides")
    fun observeAll(): Flow<List<CategoryOverrideEntity>>

    @Query("SELECT * FROM category_overrides")
    suspend fun getAll(): List<CategoryOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CategoryOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CategoryOverrideEntity>)

    @Query("DELETE FROM category_overrides WHERE packageName = :packageName")
    suspend fun delete(packageName: String)

    @Query("DELETE FROM category_overrides")
    suspend fun deleteAll()
}
