package com.facetlauncher.app.domain

import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.GroupSource
import com.facetlauncher.app.data.model.StarterGroup

/** One app's stored group and who put it there. */
data class GroupAssignment(val groupId: Long, val source: GroupSource)

/** Where an app with no stored choice sits, and where a deleted group's apps go: the group that began as Other, else the last one. */
fun fallbackGroup(groups: List<DrawerGroup>): DrawerGroup? = groups.firstOrNull { it.starter == StarterGroup.OTHER } ?: groups.lastOrNull()

/**
 * The group [category] belongs in: the one linked to it, else the starter group it began in, else the same two questions for each of
 * its [AppCategory.fallbacks]. Null when none of those exists.
 */
fun smartGroupFor(category: AppCategory, groups: List<DrawerGroup>): DrawerGroup? =
    (listOf(category) + category.fallbacks).firstNotNullOfOrNull { wanted ->
        groups.firstOrNull { wanted in it.categories } ?: groups.firstOrNull { it.starter?.categories?.contains(wanted) == true }
    }

/** The group [packageName] sits in: its stored one while that group exists, else the fallback. */
fun groupOf(packageName: String, groups: List<DrawerGroup>, assignments: Map<String, GroupAssignment>): DrawerGroup? {
    val stored = assignments[packageName]?.groupId
    return groups.firstOrNull { it.id == stored } ?: fallbackGroup(groups)
}

/** The drawer's tabs: the groups that have apps, in the groups' own order. */
fun groupTabs(apps: List<AppInfo>, groups: List<DrawerGroup>, assignments: Map<String, GroupAssignment>): List<DrawerGroup> {
    val used = apps.mapNotNullTo(mutableSetOf()) { groupOf(it.packageName, groups, assignments)?.id }
    return groups.filter { it.id in used }
}

/** The group each app in [apps] sits in, by package name. */
fun groupIdsByPackage(apps: List<AppInfo>, groups: List<DrawerGroup>, assignments: Map<String, GroupAssignment>): Map<String, Long> =
    apps.mapNotNull { app -> groupOf(app.packageName, groups, assignments)?.let { app.packageName to it.id } }.toMap()

/**
 * The stored choice an app with none gets as it is first seen: the smart group for its category, else the fallback. Apps that
 * already have a choice (even in a group since deleted) are left alone.
 */
fun placeNewApps(apps: List<AppInfo>, groups: List<DrawerGroup>, assignments: Map<String, GroupAssignment>): Map<String, Long> {
    val fallback = fallbackGroup(groups) ?: return emptyMap()
    return apps.filter { it.packageName !in assignments }
        .associate { app -> app.packageName to (smartGroupFor(categoryOf(app), groups) ?: fallback).id }
}

/** What running smart grouping would do: the apps it moves with their new group, and how many of those the user had placed. */
data class PopulatePlan(val moves: Map<String, Long>, val userPlacedMoves: Int)

/**
 * Moves every app whose category belongs to one of [targets] into that group. An app already there stays, and an app that belongs
 * in a group outside [targets] is untouched. [userPlacedMoves] counts the moves that undo a choice the user made.
 */
fun planPopulate(targets: List<DrawerGroup>, apps: List<AppInfo>, assignments: Map<String, GroupAssignment>, groups: List<DrawerGroup>): PopulatePlan {
    val moves = apps.distinctBy { it.packageName }.mapNotNull { app ->
        val target = smartGroupFor(categoryOf(app), groups)?.takeIf { it in targets }
        val current = groupOf(app.packageName, groups, assignments)?.id
        if (target != null && target.id != current) app.packageName to target.id else null
    }.toMap()
    return PopulatePlan(moves, moves.keys.count { assignments[it]?.source == GroupSource.USER })
}
