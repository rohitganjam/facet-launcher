package com.facetlauncher.app.domain

import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.GroupSource
import javax.inject.Inject

/** Deletes a drawer group after placing its apps, so none is left to fall back by accident. */
class DeleteGroupUseCase @Inject constructor(private val groups: DrawerGroupRepository) {
    /**
     * Deletes [groupId]. Its apps go to [destination] as the user's own choice, or, when that is null, each to the smart group
     * for its category, else the fallback group. Returns false (and changes nothing) for the last group.
     */
    suspend operator fun invoke(groupId: Long, apps: List<AppInfo>, destination: Long? = null): Boolean {
        val all = groups.getGroups()
        if (all.size <= 1 || all.none { it.id == groupId }) return false
        val remaining = all.filter { it.id != groupId }
        val assignments = groups.getAssignments()
        val members = apps.distinctBy { it.packageName }.filter { groupOf(it.packageName, all, assignments)?.id == groupId }
        val target = remaining.firstOrNull { it.id == destination }
        if (target != null) {
            groups.assignAll(members.associate { it.packageName to target.id }, GroupSource.USER)
        } else {
            val fallback = fallbackGroup(remaining)
            groups.assignAll(members.associate { app -> app.packageName to (smartGroupFor(categoryOf(app), remaining) ?: fallback)!!.id }, GroupSource.SMART)
        }
        return groups.delete(groupId)
    }
}
