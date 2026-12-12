package com.facetlauncher.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DrawerGroupDao {
    @Query("SELECT * FROM drawer_groups ORDER BY position")
    fun observeGroups(): Flow<List<DrawerGroupEntity>>

    @Query("SELECT * FROM group_categories")
    fun observeCategories(): Flow<List<GroupCategoryEntity>>

    @Query("SELECT * FROM app_group_assignments")
    fun observeAssignments(): Flow<List<AppGroupAssignmentEntity>>

    @Query("SELECT * FROM drawer_groups ORDER BY position")
    suspend fun getGroups(): List<DrawerGroupEntity>

    @Query("SELECT * FROM group_categories")
    suspend fun getCategories(): List<GroupCategoryEntity>

    @Query("SELECT * FROM app_group_assignments")
    suspend fun getAssignments(): List<AppGroupAssignmentEntity>

    @Insert
    suspend fun insertGroup(group: DrawerGroupEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(rows: List<GroupCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAssignments(rows: List<AppGroupAssignmentEntity>)

    @Query("UPDATE drawer_groups SET name = :name, iconKey = :iconKey WHERE id = :id")
    suspend fun update(id: Long, name: String, iconKey: String)

    @Query("UPDATE drawer_groups SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM group_categories WHERE groupId = :groupId")
    suspend fun deleteCategories(groupId: Long)

    /** Takes [categories] away from whichever groups hold them. */
    @Query("DELETE FROM group_categories WHERE category IN (:categories)")
    suspend fun unlinkCategories(categories: List<String>)

    @Query("DELETE FROM drawer_groups WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    @Query("DELETE FROM drawer_groups")
    suspend fun deleteAllGroups()

    @Query("DELETE FROM app_group_assignments")
    suspend fun deleteAllAssignments()
}
