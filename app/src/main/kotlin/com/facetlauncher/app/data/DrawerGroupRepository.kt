package com.facetlauncher.app.data

import androidx.room.withTransaction
import com.facetlauncher.app.data.local.AppGroupAssignmentEntity
import com.facetlauncher.app.data.local.DrawerGroupEntity
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.local.GroupCategoryEntity
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.GroupSource
import com.facetlauncher.app.data.model.StarterGroup
import com.facetlauncher.app.domain.GroupAssignment
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The most groups there can be, so the drawer's tab pill still fits. */
const val MAX_DRAWER_GROUPS = 8

/** The longest a group's name can be. */
const val MAX_GROUP_NAME_LENGTH = 20

/**
 * The drawer's groups and where each app sits. An app's choice is kept for an uninstalled app, so a reinstall lands where it
 * was; a row that names a category this version does not know is ignored, not deleted.
 */
@Singleton
open class DrawerGroupRepository @Inject constructor(private val database: FacetDatabase) {
    private val dao = database.drawerGroupDao()

    open val groups: Flow<List<DrawerGroup>> =
        combine(dao.observeGroups(), dao.observeCategories()) { groups, categories -> groups.toModels(categories) }.distinctUntilChanged()

    open val assignments: Flow<Map<String, GroupAssignment>> =
        dao.observeAssignments().map { rows -> rows.toAssignments() }.distinctUntilChanged()

    open suspend fun getGroups(): List<DrawerGroup> = database.withTransaction { dao.getGroups().toModels(dao.getCategories()) }

    open suspend fun getAssignments(): Map<String, GroupAssignment> = dao.getAssignments().toAssignments()

    /** Makes the six starter groups when there are none, so there is always at least one group. */
    open suspend fun ensureSeeded() = database.withTransaction {
        if (dao.getGroups().isEmpty()) insertStarters()
    }

    /**
     * Adds a group at the end, or returns null when there are already [MAX_DRAWER_GROUPS]. [categories] move to it from any group
     * that had them.
     */
    open suspend fun addGroup(name: String, iconKey: String, categories: Set<AppCategory>): Long? = database.withTransaction {
        val existing = dao.getGroups()
        if (existing.size >= MAX_DRAWER_GROUPS) return@withTransaction null
        val id = dao.insertGroup(DrawerGroupEntity(name = name.trim().take(MAX_GROUP_NAME_LENGTH), starterKey = null, iconKey = iconKey, position = existing.size))
        dao.unlinkCategories(categories.map { it.name })
        dao.insertCategories(categories.map { GroupCategoryEntity(id, it.name) })
        id
    }

    /** Renames and re-icons a group; a blank name on a starter group shows its default name again. */
    open suspend fun update(id: Long, name: String, iconKey: String) = dao.update(id, name.trim().take(MAX_GROUP_NAME_LENGTH), iconKey)

    open suspend fun setCategories(id: Long, categories: Set<AppCategory>) = database.withTransaction {
        dao.deleteCategories(id)
        dao.insertCategories(categories.map { GroupCategoryEntity(id, it.name) })
    }

    /** Puts the groups in the order of [ids]; a group not named keeps its place after them. */
    open suspend fun reorder(ids: List<Long>) = database.withTransaction {
        val rest = dao.getGroups().map { it.id }.filter { it !in ids }
        (ids + rest).forEachIndexed { position, id -> dao.setPosition(id, position) }
    }

    /** Reorders the groups in [ids] among the places they hold; a group not named (one with no apps, off the bar) stays where it is. */
    open suspend fun reorderShown(ids: List<Long>) = database.withTransaction {
        val all = dao.getGroups().map { it.id }
        val next = ids.filter { it in all }.iterator()
        all.map { if (it in ids) next.next() else it }.forEachIndexed { position, id -> dao.setPosition(id, position) }
    }

    /** Deletes a group, which sends its apps to the fallback group; the last group is kept. Returns whether it was deleted. */
    open suspend fun delete(id: Long): Boolean = database.withTransaction {
        val groups = dao.getGroups()
        if (groups.size <= 1 || groups.none { it.id == id }) return@withTransaction false
        dao.deleteGroup(id)
        dao.getGroups().forEachIndexed { position, group -> dao.setPosition(group.id, position) }
        true
    }

    open suspend fun assign(packageName: String, groupId: Long, source: GroupSource = GroupSource.USER) =
        assignAll(mapOf(packageName to groupId), source)

    open suspend fun assignAll(groupByPackage: Map<String, Long>, source: GroupSource) {
        if (groupByPackage.isEmpty()) return
        dao.upsertAssignments(groupByPackage.map { (pkg, group) -> AppGroupAssignmentEntity(pkg, group, source.name) })
    }

    /** Replaces everything, as a backup restore does; falls back to the starter groups when [groups] is empty. */
    open suspend fun replaceAll(groups: List<DrawerGroup>, assignments: Map<String, GroupAssignment>) = database.withTransaction {
        dao.deleteAllAssignments()
        dao.deleteAllGroups()
        val idMap = mutableMapOf<Long, Long>()
        groups.take(MAX_DRAWER_GROUPS).forEachIndexed { position, group ->
            val id = dao.insertGroup(DrawerGroupEntity(name = group.name, starterKey = group.starter?.name, iconKey = group.iconKey, position = position))
            dao.insertCategories(group.categories.map { GroupCategoryEntity(id, it.name) })
            idMap[group.id] = id
        }
        if (idMap.isEmpty()) insertStarters()
        dao.upsertAssignments(assignments.mapNotNull { (pkg, a) -> idMap[a.groupId]?.let { AppGroupAssignmentEntity(pkg, it, a.source.name) } })
    }

    private suspend fun insertStarters() {
        StarterGroup.entries.forEachIndexed { position, starter ->
            val id = dao.insertGroup(DrawerGroupEntity(name = "", starterKey = starter.name, iconKey = starter.iconKey, position = position))
            dao.insertCategories(starter.categories.map { GroupCategoryEntity(id, it.name) })
        }
    }

    private fun List<DrawerGroupEntity>.toModels(categories: List<GroupCategoryEntity>): List<DrawerGroup> {
        val byGroup = categories.groupBy { it.groupId }
        return map { row ->
            DrawerGroup(
                id = row.id,
                name = row.name,
                starter = StarterGroup.fromKey(row.starterKey),
                iconKey = row.iconKey,
                categories = byGroup[row.id].orEmpty().mapNotNullTo(mutableSetOf()) { AppCategory.fromName(it.category) },
            )
        }
    }

    private fun List<AppGroupAssignmentEntity>.toAssignments(): Map<String, GroupAssignment> =
        associate { it.packageName to GroupAssignment(it.groupId, GroupSource.entries.firstOrNull { s -> s.name == it.source } ?: GroupSource.USER) }
}
