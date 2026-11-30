package com.facetlauncher.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HiddenAppDao {
    @Query("SELECT * FROM hidden_apps")
    fun observeAll(): Flow<List<HiddenAppEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entities: List<HiddenAppEntity>)

    @Query("DELETE FROM hidden_apps WHERE facetId = :facetId AND packageName = :packageName AND userId = :userId")
    suspend fun delete(facetId: Long, packageName: String, userId: Int)

    @Query("DELETE FROM hidden_apps WHERE userId = :userId")
    suspend fun deleteByUserId(userId: Int)
}
