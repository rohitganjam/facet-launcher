package com.facetlauncher.app.data.model

import androidx.annotation.StringRes
import com.facetlauncher.app.R

/**
 * The groups the Categories drawer layout sorts apps into. Declaration order is the tabs' default order, with [OTHER] always last.
 * Stored by name (a facet's tab order, an app's category override), so a name is never renamed.
 */
enum class AppCategory(@param:StringRes val displayNameRes: Int) {
    SOCIAL(R.string.app_category_social),
    ENTERTAINMENT(R.string.app_category_entertainment),
    PRODUCTIVITY(R.string.app_category_productivity),
    UTILITIES(R.string.app_category_utilities),
    SHOPPING(R.string.app_category_shopping),
    OTHER(R.string.app_category_other),
    ;

    companion object {
        /** Reads a stored name; null for one this version does not know (a newer build's backup), which callers drop. */
        fun fromName(name: String?): AppCategory? = entries.firstOrNull { it.name == name } ?: LEGACY_NAMES[name]

        /** Names from the eleven-category draft, which never shipped but may sit in a debug build's data or a backup made from one. */
        private val LEGACY_NAMES = mapOf(
            "GAMES" to ENTERTAINMENT, "MEDIA" to ENTERTAINMENT, "PHOTOS" to ENTERTAINMENT, "NEWS" to ENTERTAINMENT,
            "FINANCE" to PRODUCTIVITY, "TOOLS" to UTILITIES, "MAPS_TRAVEL" to UTILITIES,
        )
    }
}
