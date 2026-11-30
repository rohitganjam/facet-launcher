package com.facetlauncher.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey

/** A package (in one profile) that one facet hides from its drawer and Home; the app's placements are left as they are. */
@Entity(
    tableName = "hidden_apps",
    primaryKeys = ["facetId", "packageName", "userId"],
    foreignKeys = [ForeignKey(entity = FacetEntity::class, parentColumns = ["id"], childColumns = ["facetId"], onDelete = ForeignKey.CASCADE)],
)
data class HiddenAppEntity(
    val facetId: Long,
    val packageName: String,
    val userId: Int,
)
