package com.facetlauncher.app.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppSortOption
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.SortDirection
import com.facetlauncher.app.domain.GetInstalledAppsUseCase
import com.facetlauncher.app.domain.SortAppsForPickerUseCase
import com.facetlauncher.app.domain.fallbackGroup
import com.facetlauncher.app.domain.groupOf
import com.facetlauncher.app.domain.matchesSearch
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GroupAppPickerUiState(
    val group: DrawerGroup? = null,
    val query: String = "",
    /** The apps in the group when the screen opened, which stay put for the visit whatever gets toggled. */
    val selectedResults: ImmutableList<AppInfo> = persistentListOf(),
    val otherResults: ImmutableList<AppInfo> = persistentListOf(),
    val groupAppComponents: ImmutableSet<String> = persistentSetOf(),
    /** The fallback group is where an app goes when it leaves another group, so apps cannot be taken out of it. */
    val canRemove: Boolean = true,
    val sortOption: AppSortOption = AppSortOption.ALPHABETICAL,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
)

/** The apps picker of one drawer group. Adding an app moves it here as the user's own choice; removing sends it to the fallback group. */
@HiltViewModel
class GroupAppPickerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getInstalledApps: GetInstalledAppsUseCase,
    private val groupRepository: DrawerGroupRepository,
    private val sortAppsForPicker: SortAppsForPickerUseCase,
) : ViewModel() {

    private val groupId: Long = checkNotNull(savedStateHandle["groupId"])
    private val query = MutableStateFlow("")
    private val installedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    private val sortOption = MutableStateFlow(AppSortOption.ALPHABETICAL)
    private val sortDirection = MutableStateFlow(SortDirection.ASCENDING)

    /** The group's members at first sight, so the list does not reshuffle under the finger. */
    private val loadOrder = MutableStateFlow<Set<String>?>(null)

    val uiState: StateFlow<GroupAppPickerUiState> = combine(
        combine(query, installedApps, sortOption, sortDirection) { q, apps, option, direction -> PickerInputs(q, apps, option, direction) },
        groupRepository.groups,
        groupRepository.assignments,
        loadOrder,
    ) { inputs, groups, assignments, frozen ->
        val group = groups.find { it.id == groupId }
        val live = inputs.apps.filter { groupOf(it.packageName, groups, assignments)?.id == groupId }.map { it.listKey }.toSet()
        if (frozen == null && inputs.apps.isNotEmpty()) loadOrder.value = live
        val members = frozen ?: live
        val (selected, other) = inputs.apps.filter { matchesSearch(it.label, inputs.query) }.partition { it.listKey in members }
        GroupAppPickerUiState(
            group = group,
            query = inputs.query,
            selectedResults = selected.sortedBy { it.label.lowercase() }.toImmutableList(),
            otherResults = sortAppsForPicker(other, inputs.sortOption, inputs.sortDirection).toImmutableList(),
            groupAppComponents = live.toImmutableSet(),
            canRemove = fallbackGroup(groups)?.id != groupId,
            sortOption = inputs.sortOption,
            sortDirection = inputs.sortDirection,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupAppPickerUiState())

    init {
        viewModelScope.launch { installedApps.value = getInstalledApps() }
    }

    fun onQueryChange(newQuery: String) {
        query.value = newQuery
    }

    fun onSortOptionChange(option: AppSortOption) {
        sortOption.value = option
    }

    fun onSortDirectionToggle() {
        sortDirection.value = if (sortDirection.value == SortDirection.ASCENDING) SortDirection.DESCENDING else SortDirection.ASCENDING
    }

    fun toggleApp(app: AppInfo) {
        val inGroup = app.listKey in uiState.value.groupAppComponents
        viewModelScope.launch {
            if (!inGroup) {
                groupRepository.assign(app.packageName, groupId)
            } else {
                val fallback = fallbackGroup(groupRepository.getGroups())
                if (fallback != null && fallback.id != groupId) groupRepository.assign(app.packageName, fallback.id)
            }
        }
    }

    private data class PickerInputs(val query: String, val apps: List<AppInfo>, val sortOption: AppSortOption, val sortDirection: SortDirection)
}
