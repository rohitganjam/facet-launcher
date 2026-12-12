package com.facetlauncher.app.data.model

/**
 * What an app is, as far as the launcher can tell: the finer categories smart grouping works with. A group is linked to some of
 * them (see [StarterGroup]). Stored by name, so a name is never renamed.
 */
enum class AppCategory {
    SOCIAL,
    COMMUNICATION,
    GAMES,
    MEDIA,
    PHOTOS,
    NEWS,
    BOOKS,
    PRODUCTIVITY,
    EDUCATION,
    FINANCE,
    SHOPPING,
    FOOD,
    MAPS_TRAVEL,
    TOOLS,
    HEALTH,
    SECURITY,
    CUSTOMIZATION,
    OTHER,
    ;

    /** The icon a smart group made from this category starts with. */
    val defaultIconKey: String
        get() = when (this) {
            SOCIAL -> "people"
            COMMUNICATION -> "chat"
            BOOKS -> "bookmark"
            EDUCATION -> "school"
            FOOD -> "bag"
            SECURITY -> "lock"
            CUSTOMIZATION -> "home"
            GAMES -> "gamepad"
            MEDIA -> "music"
            PHOTOS -> "star"
            NEWS -> "notes"
            PRODUCTIVITY -> "work"
            FINANCE -> "payments"
            SHOPPING -> "cart"
            MAPS_TRAVEL -> "flight"
            TOOLS -> "build"
            HEALTH -> "heart"
            OTHER -> "grid"
        }

    /** Where an app of this category goes when no group takes the category itself, nearest first. The fallback group comes after. */
    val fallbacks: List<AppCategory>
        get() = when (this) {
            COMMUNICATION, NEWS, BOOKS, FINANCE, SECURITY -> listOf(PRODUCTIVITY)
            PHOTOS, PRODUCTIVITY -> listOf(TOOLS)
            EDUCATION -> listOf(MEDIA)
            else -> emptyList()
        }

    companion object {
        /** Reads a stored name; null for one this version does not know (a newer build's backup), which callers drop. */
        fun fromName(name: String?): AppCategory? = entries.firstOrNull { it.name == name }
    }
}
