package com.facetlauncher.app.data.model

/** Who put an app in its group: the user, or smart grouping (which Populate may move without asking). */
enum class GroupSource { USER, SMART }

/**
 * A tab of the Smart groups layout. [name] is blank for a starter group the user has not renamed, which shows [starter]'s own
 * (translated) name. [categories] are what smart grouping puts here; a group with none is custom.
 */
data class DrawerGroup(
    val id: Long,
    val name: String,
    val starter: StarterGroup?,
    val iconKey: String,
    val categories: Set<AppCategory>,
) {
    val isSmart: Boolean get() = categories.isNotEmpty()
}
