package com.facetlauncher.app.ui.hidden

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppSortOption
import com.facetlauncher.app.data.model.NO_ACTIVE_FACET_ID
import com.facetlauncher.app.data.model.SortDirection
import com.facetlauncher.app.data.model.vaultKey
import com.facetlauncher.app.domain.GetInstalledAppsUseCase
import com.facetlauncher.app.domain.SortAppsForPickerUseCase
import com.facetlauncher.app.domain.UnhideAppUseCase
import com.facetlauncher.app.domain.matchesSearch
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class HiddenAppsUiState(
    val isLoading: Boolean = true,
    val facetName: String = "",
    /** The facet's hidden apps that are installed, alphabetically. */
    val apps: ImmutableList<AppInfo> = persistentListOf(),
    /** The Add apps picker is open. */
    val picking: Boolean = false,
    val query: String = "",
    val pickerHidden: ImmutableList<AppInfo> = persistentListOf(),
    val pickerOthers: ImmutableList<AppInfo> = persistentListOf(),
    val pickerSelected: ImmutableSet<String> = persistentSetOf(),
    val sortOption: AppSortOption = AppSortOption.ALPHABETICAL,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
)

private data class PickerControls(
    val picking: Boolean = false,
    val query: String = "",
    val sortOption: AppSortOption = AppSortOption.ALPHABETICAL,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
)

/** One facet's hidden apps: the `facetId` argument's, or without one (the drawer's menu) the active facet's. */
@HiltViewModel
class HiddenAppsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    facetRepository: FacetRepository,
    settingsRepository: SettingsRepository,
    private val hiddenAppRepository: HiddenAppRepository,
    getInstalledApps: GetInstalledAppsUseCase,
    private val sortAppsForPicker: SortAppsForPickerUseCase,
    private val appRepository: AppRepository,
    private val unhideApp: UnhideAppUseCase,
) : ViewModel() {

    private val facetId = savedStateHandle.get<Long>("facetId")?.let { flowOf(it) }
        ?: settingsRepository.settings.map { it.activeFacetId }.distinctUntilChanged()

    private val controls = MutableStateFlow(PickerControls())

    private var shownFacetId = NO_ACTIVE_FACET_ID

    @OptIn(ExperimentalCoroutinesApi::class)
    private val facetAndHidden = facetId.flatMapLatest { id -> hiddenAppRepository.observe(id).map { id to it } }

    val uiState: StateFlow<HiddenAppsUiState> = combine(
        facetAndHidden,
        facetRepository.observeFacets(),
        getInstalledApps.observe(),
        controls,
    ) { (id, hiddenKeys), facets, installed, picker ->
        shownFacetId = id
        val (hidden, others) = installed.partition { it.vaultKey in hiddenKeys }
        val matching = { apps: List<AppInfo> -> apps.filter { matchesSearch(it.label, picker.query) } }
        HiddenAppsUiState(
            isLoading = false,
            facetName = facets.firstOrNull { it.id == id }?.name.orEmpty(),
            apps = hidden.toImmutableList(),
            picking = picker.picking,
            query = picker.query,
            pickerHidden = matching(hidden).toImmutableList(),
            pickerOthers = if (picker.picking) sortAppsForPicker(matching(others), picker.sortOption, picker.sortDirection).toImmutableList() else persistentListOf(),
            pickerSelected = hidden.map { it.listKey }.toImmutableSet(),
            sortOption = picker.sortOption,
            sortDirection = picker.sortDirection,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HiddenAppsUiState())

    fun onAddApps() = controls.update { it.copy(picking = true, query = "") }

    fun onDonePicking() = controls.update { it.copy(picking = false, query = "") }

    /** Back inside the screen: closes the picker. False when there is nothing left to close. */
    fun onBack(): Boolean {
        if (!controls.value.picking) return false
        onDonePicking()
        return true
    }

    fun onQueryChange(query: String) = controls.update { it.copy(query = query) }

    fun onSortOptionChange(option: AppSortOption) = controls.update { it.copy(sortOption = option) }

    fun onSortDirectionToggle() = controls.update {
        it.copy(sortDirection = if (it.sortDirection == SortDirection.ASCENDING) SortDirection.DESCENDING else SortDirection.ASCENDING)
    }

    fun onToggle(app: AppInfo) {
        if (app.listKey in uiState.value.pickerSelected) unhide(app) else hide(app)
    }

    fun unhide(app: AppInfo) {
        val id = shownFacetId
        viewModelScope.launch { unhideApp(id, app.vaultKey) }
    }

    private fun hide(app: AppInfo) {
        val id = shownFacetId
        if (id != NO_ACTIVE_FACET_ID) viewModelScope.launch { hiddenAppRepository.hide(id, listOf(app.vaultKey)) }
    }

    fun onAppInfo(app: AppInfo) = appRepository.openAppDetails(app)
}
