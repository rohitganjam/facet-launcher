package com.facetlauncher.app.data.model

import androidx.annotation.StringRes
import com.facetlauncher.app.R

/**
 * The groups a fresh install starts with: their default name, icon and the categories smart grouping puts in them. [namesake] is the
 * category the group is already named for, which is therefore not offered as a new group while the group holds it.
 */
enum class StarterGroup(
    @param:StringRes val nameRes: Int,
    val iconKey: String,
    val categories: Set<AppCategory>,
    val namesake: AppCategory? = null,
) {
    SOCIAL(R.string.app_category_social, "people", setOf(AppCategory.SOCIAL, AppCategory.COMMUNICATION), AppCategory.SOCIAL),
    ENTERTAINMENT(
        R.string.app_category_entertainment, "play",
        setOf(AppCategory.GAMES, AppCategory.MEDIA, AppCategory.PHOTOS, AppCategory.NEWS, AppCategory.BOOKS),
    ),
    PRODUCTIVITY(R.string.app_category_productivity, "work", setOf(AppCategory.PRODUCTIVITY, AppCategory.EDUCATION), AppCategory.PRODUCTIVITY),
    FINANCE(R.string.app_category_finance, "payments", setOf(AppCategory.FINANCE), AppCategory.FINANCE),
    UTILITIES(
        R.string.app_category_utilities, "build",
        setOf(AppCategory.TOOLS, AppCategory.MAPS_TRAVEL, AppCategory.HEALTH, AppCategory.SECURITY, AppCategory.CUSTOMIZATION),
        AppCategory.TOOLS,
    ),
    SHOPPING(R.string.app_category_shopping, "cart", setOf(AppCategory.SHOPPING, AppCategory.FOOD), AppCategory.SHOPPING),
    OTHER(R.string.app_category_other, "grid", setOf(AppCategory.OTHER), AppCategory.OTHER),
    ;

    companion object {
        fun fromKey(key: String?): StarterGroup? = entries.firstOrNull { it.name == key }
    }
}
