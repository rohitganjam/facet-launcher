package com.facetlauncher.app.domain

import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.GroupSource
import javax.inject.Inject

/** Runs smart grouping once, for one group or for all of them. */
class PopulateGroupsUseCase @Inject constructor(private val groups: DrawerGroupRepository) {
    /** What populating [groupId] (or every smart group when null) would move, so the caller can warn before it does. */
    suspend fun preview(apps: List<AppInfo>, groupId: Long? = null): PopulatePlan {
        val all = groups.getGroups()
        val targets = all.filter { it.isSmart && (groupId == null || it.id == groupId) }
        return planPopulate(targets, apps, groups.getAssignments(), all)
    }

    /** Moves the apps [preview] lists; the user's own placements in them are replaced. */
    suspend fun populate(apps: List<AppInfo>, groupId: Long? = null) {
        groups.assignAll(preview(apps, groupId).moves, GroupSource.SMART)
    }
}
