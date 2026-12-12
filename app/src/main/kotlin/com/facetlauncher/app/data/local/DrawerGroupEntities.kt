package com.facetlauncher.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A tab of the Smart groups layout, in [position] order. [starterKey] names the starter group it began as, if any. */
@Entity(tableName = "drawer_groups")
data class DrawerGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val starterKey: String?,
    val iconKey: String,
    val position: Int,
)

/** One category a group is linked to, stored by [com.facetlauncher.app.data.model.AppCategory] name. */
@Entity(
    tableName = "group_categories",
    primaryKeys = ["groupId", "category"],
    foreignKeys = [ForeignKey(entity = DrawerGroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE)],
)
data class GroupCategoryEntity(val groupId: Long, val category: String)

/** The group one app sits in, by package name (the same app in another profile shares it); [source] is a `GroupSource` name. */
@Entity(
    tableName = "app_group_assignments",
    primaryKeys = ["packageName"],
    foreignKeys = [ForeignKey(entity = DrawerGroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["groupId"])],
)
data class AppGroupAssignmentEntity(val packageName: String, val groupId: Long, val source: String)
