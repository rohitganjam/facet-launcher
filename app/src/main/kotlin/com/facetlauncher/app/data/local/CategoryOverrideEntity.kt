package com.facetlauncher.app.data.local

import androidx.room.Entity

/** The category the user put one app in, by package name (the same app in another profile shares it). Stored by [com.facetlauncher.app.data.model.AppCategory] name. */
@Entity(tableName = "category_overrides", primaryKeys = ["packageName"])
data class CategoryOverrideEntity(
    val packageName: String,
    val category: String,
)
