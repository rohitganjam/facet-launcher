package com.facetlauncher.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.MAX_DRAWER_GROUPS
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.domain.DeleteGroupUseCase
import com.facetlauncher.app.domain.GetInstalledAppsUseCase
import com.facetlauncher.app.domain.PopulateGroupsUseCase
import com.facetlauncher.app.domain.categoryOf
import com.facetlauncher.app.domain.fallbackGroup
import com.facetlauncher.app.domain.groupOf
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GroupRow(val group: DrawerGroup, val appCount: Int)

/** A smart category found on the phone that no group is linked to yet. */
data class CategorySuggestion(val category: AppCategory, val appCount: Int)

/** What Populate is about to do, shown in its warning before anything moves. [groupId] is null for Populate all. */
data class PopulateRequest(val groupId: Long?, val moveCount: Int, val userPlacedCount: Int)

data class EditGroupsUiState(
    val rows: ImmutableList<GroupRow> = persistentListOf(),
    val suggestions: ImmutableList<CategorySuggestion> = persistentListOf(),
    /** The group that takes the apps of a deleted group; its name is shown in the delete warning. */
    val fallback: DrawerGroup? = null,
    val pendingPopulate: PopulateRequest? = null,
) {
    val canAdd: Boolean get() = rows.size < MAX_DRAWER_GROUPS
}

/** The Edit groups screen: add, rename, re-icon, reorder and delete the drawer's groups, and run smart grouping once. */
@HiltViewModel
class EditGroupsViewModel @Inject constructor(
    private val groups: DrawerGroupRepository,
    getInstalledApps: GetInstalledAppsUseCase,
    private val populateGroups: PopulateGroupsUseCase,
    private val deleteGroup: DeleteGroupUseCase,
) : ViewModel() {

    private val apps: StateFlow<List<AppInfo>> =
        getInstalledApps.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val pendingPopulate = MutableStateFlow<PopulateRequest?>(null)

    val uiState: StateFlow<EditGroupsUiState> = combine(groups.groups, groups.assignments, apps, pendingPopulate) { groups, assignments, apps, pending ->
        val distinct = apps.distinctBy { it.packageName }
        val countByGroup = distinct.groupingBy { groupOf(it.packageName, groups, assignments)?.id }.eachCount()
        val countByCategory = distinct.groupingBy { categoryOf(it) }.eachCount()
        EditGroupsUiState(
            rows = groups.map { GroupRow(it, countByGroup[it.id] ?: 0) }.toImmutableList(),
            suggestions = countByCategory
                .filter { (category, _) -> category != AppCategory.OTHER && !hasOwnGroup(category, groups) }
                .map { (category, count) -> CategorySuggestion(category, count) }
                .sortedByDescending { it.appCount }
                .toImmutableList(),
            fallback = fallbackGroup(groups),
            pendingPopulate = pending,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditGroupsUiState())

    init {
        viewModelScope.launch { groups.ensureSeeded() }
    }

    /** Whether a group already stands for [category]: one holding only it, or the starter named for it. */
    private fun hasOwnGroup(category: AppCategory, groups: List<DrawerGroup>) = groups.any {
        it.categories == setOf(category) || (it.starter?.namesake == category && category in it.categories)
    }

    /** Adds a smart group for [category], named [name], and reports its id so the screen can open it. */
    fun addSmartGroup(category: AppCategory, name: String, onAdded: (Long) -> Unit) {
        viewModelScope.launch { groups.addGroup(name, category.defaultIconKey, setOf(category))?.let(onAdded) }
    }

    fun addCustomGroup(name: String, iconKey: String, onAdded: (Long) -> Unit) {
        viewModelScope.launch { groups.addGroup(name, iconKey, emptySet())?.let(onAdded) }
    }

    fun update(id: Long, name: String, iconKey: String) {
        viewModelScope.launch { groups.update(id, name, iconKey) }
    }

    /** Deletes a group; its apps go to [destination], or each to its own smart group (else the fallback) when null. */
    fun delete(id: Long, destination: Long? = null) {
        viewModelScope.launch { deleteGroup(id, apps.value, destination) }
    }

    fun reorder(ids: List<Long>) {
        viewModelScope.launch { groups.reorder(ids) }
    }

    /** Works out what Populate would move and raises the warning; nothing moves until [confirmPopulate]. */
    fun requestPopulate(groupId: Long?) {
        viewModelScope.launch {
            val plan = populateGroups.preview(apps.value, groupId)
            pendingPopulate.value = PopulateRequest(groupId, plan.moves.size, plan.userPlacedMoves)
        }
    }

    fun confirmPopulate() {
        val request = pendingPopulate.value ?: return
        pendingPopulate.value = null
        viewModelScope.launch { populateGroups.populate(apps.value, request.groupId) }
    }

    fun dismissPopulate() {
        pendingPopulate.value = null
    }
}
