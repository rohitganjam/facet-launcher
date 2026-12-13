package com.facetlauncher.app.ui.drawer

import kotlinx.coroutines.flow.asStateFlow
import com.facetlauncher.app.domain.HiddenAdd
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.AppStoreRepository
import com.facetlauncher.app.data.ContactPermissionRepository
import com.facetlauncher.app.data.ContactRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.model.activeNotifications
import com.facetlauncher.app.data.model.withNotifications
import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.FolderRepository
import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.model.NO_ACTIVE_FACET_ID
import com.facetlauncher.app.data.model.mergeReorder
import com.facetlauncher.app.data.model.vaultKey
import kotlinx.coroutines.flow.first
import com.facetlauncher.app.data.LaunchHistoryRepository
import com.facetlauncher.app.data.SecureFolderRepository
import com.facetlauncher.app.data.NotificationActionController
import com.facetlauncher.app.data.NotificationAccessRepository
import com.facetlauncher.app.data.NotificationBadgeRepository
import com.facetlauncher.app.data.NotificationOpener
import com.facetlauncher.app.data.PrivateSpaceRepository
import com.facetlauncher.app.data.PrivateSpaceState
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.SystemSettingsRepository
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.apply
import com.facetlauncher.app.data.model.DrawerSettingChange
import com.facetlauncher.app.domain.GroupAssignment
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppStore
import com.facetlauncher.app.data.model.ContactConnection
import com.facetlauncher.app.data.model.ContactInfo
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.NotificationInfo
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.SearchSignals
import com.facetlauncher.app.data.model.SettingsSearchEntry
import com.facetlauncher.app.domain.AppNotificationsState
import com.facetlauncher.app.domain.AddToActiveListUseCase
import com.facetlauncher.app.domain.ObserveAppNotificationsUseCase
import com.facetlauncher.app.domain.RemoveFromActiveListUseCase
import com.facetlauncher.app.domain.GridCell
import com.facetlauncher.app.domain.ReorderActiveListUseCase
import com.facetlauncher.app.domain.QuickPlacementAction
import com.facetlauncher.app.domain.RankBySearchRelevanceUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** F6's per-query contact matches, capped at 5 (see README `1j`/the approved search-results spec). */
private const val MAX_CONTACT_RESULTS = 5

/** Substring matches asked of the Contacts Provider before ranking, so the best match isn't cut by its alphabetical limit. */
private const val CONTACT_CANDIDATES = 50

/** Per-query system Settings matches, capped the same as [MAX_CONTACT_RESULTS] — same "small, scannable section" rationale. */
private const val MAX_SETTINGS_RESULTS = 5

/** Read-only settings needed to render the Drawer (icon visibility, opacity, left-edge rail toggle), plus F6's contacts search. */
// It also fronts every long-press action on Home and the Drawer, one thin function each.
@Suppress("TooManyFunctions")
@HiltViewModel
class DrawerViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val settingsRepository: SettingsRepository,
    private val contactPermissionRepository: ContactPermissionRepository,
    private val contactRepository: ContactRepository,
    private val systemSettingsRepository: SystemSettingsRepository,
    private val appStoreRepository: AppStoreRepository,
    private val notificationBadgeRepository: NotificationBadgeRepository,
    private val notificationAccessRepository: NotificationAccessRepository,
    private val rankBySearchRelevance: RankBySearchRelevanceUseCase,
    private val addToActiveList: AddToActiveListUseCase,
    private val removeFromActiveList: RemoveFromActiveListUseCase,
    private val reorderActiveList: ReorderActiveListUseCase,
    private val folderRepository: FolderRepository,
    private val secureFolderRepository: SecureFolderRepository,
    private val privateSpaceRepository: PrivateSpaceRepository,
    private val notificationActionController: NotificationActionController,
    private val notificationOpener: NotificationOpener,
    private val observeAppNotificationsUseCase: ObserveAppNotificationsUseCase,
    private val launchHistoryRepository: LaunchHistoryRepository,
    val listUseCases: DrawerListUseCases,
    facetRepository: FacetRepository,
    // Defaulted so tests that don't cover hidden apps needn't build one; Hilt always supplies it.
    private val hiddenAppRepository: HiddenAppRepository? = null,
    private val drawerGroupRepository: DrawerGroupRepository? = null,
) : ViewModel() {

    /** The drawer's groups, in tab order, for the Smart groups layout. */
    val groups: StateFlow<List<DrawerGroup>> = (drawerGroupRepository?.groups ?: flowOf(emptyList()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The group each app was placed in, by package name. */
    val groupAssignments: StateFlow<Map<String, GroupAssignment>> = (drawerGroupRepository?.assignments ?: flowOf(emptyMap()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The long-press menu's Category row: [app] moves to the group [groupId], in every facet. */
    fun setAppGroup(app: AppInfo, groupId: Long) {
        viewModelScope.launch { drawerGroupRepository?.assign(app.packageName, groupId) }
    }

    /** Saves a change made on the drawer's ⋮ sheet. */
    fun changeSetting(change: DrawerSettingChange) {
        viewModelScope.launch { settingsRepository.apply(change) }
    }

    /** Saves the order the Smart groups bar was dragged into. */
    fun reorderGroups(shownIds: List<Long>) {
        viewModelScope.launch { drawerGroupRepository?.reorderShown(shownIds) }
    }

    /** What the active facet hides; the drawer, its search and Home's folders leave these out. */
    val hiddenKeys: StateFlow<Set<String>> = combine(settingsRepository.settings, hiddenAppRepository?.observeAll() ?: flowOf(emptyMap())) { settings, byFacet ->
        byFacet[settings.activeFacetId].orEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** The active facet's name, for the long-press menu's "Hide in …". */
    val activeFacetName: StateFlow<String?> = combine(settingsRepository.settings, facetRepository.observeFacets()) { settings, facets ->
        facets.firstOrNull { it.id == settings.activeFacetId }?.name
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The long-press menu's "Hide": [app] leaves the active facet's drawer and Home, keeping its placements. */
    fun hideApp(app: AppInfo) {
        viewModelScope.launch {
            val facetId = settingsRepository.settings.first().activeFacetId
            if (facetId != NO_ACTIVE_FACET_ID) hiddenAppRepository?.hide(facetId, listOf(app.vaultKey))
        }
    }

    /** The launcher's settings, with the notification values the active facet has in force. */
    private val effectiveSettings = combine(settingsRepository.settings, facetRepository.observeFacets()) { settings, facets ->
        settings.withNotifications(activeNotifications(facets, settings))
    }

    val settings: StateFlow<LauncherSettings> = effectiveSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LauncherSettings())

    /**
     * `null` when Secure Folder isn't installed/available — gates the overflow menu's "Open
     * Secure Folder" row entirely. A one-shot check (not a `Flow`): whether Secure Folder is
     * installed essentially never changes mid-session, unlike Work Profile state.
     */
    val secureFolderIntent = secureFolderRepository.launchIntent()

    /**
     * Gates the overflow menu's "Private Space" row (shown for [PrivateSpaceState.Locked] and
     * [PrivateSpaceState.Unlocked], hidden for [PrivateSpaceState.NotConfigured]) and its
     * behavior. A live `StateFlow`, unlike [secureFolderIntent]'s one-shot `val` — lock state can
     * change mid-session, unlike whether Secure Folder is installed.
     */
    val privateSpaceState: StateFlow<PrivateSpaceState> = privateSpaceRepository.observePrivateSpaceState()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrivateSpaceState.NotConfigured)

    /** Called when the overflow menu's "Private Space" row is tapped while [privateSpaceState] is [PrivateSpaceState.Locked]. */
    fun requestUnlockPrivateSpace() {
        privateSpaceRepository.requestUnlock()
    }

    /** F13 — empty unless the active facet has badges on and access is granted. */
    val badgeCounts: StateFlow<ImmutableMap<String, Int>> = combine(
        effectiveSettings,
        notificationBadgeRepository.badgeCounts,
    ) { settings, counts ->
        if (settings.notificationDotsEnabled && notificationAccessRepository.isGranted()) counts.toImmutableMap() else persistentMapOf()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), persistentMapOf())

    private val searchQuery = MutableStateFlow("")

    /** Called alongside the Drawer's own (locally-owned) query state — see `HomeDrawerRoute.kt`. */
    fun onQueryChange(query: String) {
        searchQuery.value = query
    }

    /** What drawer search has learned from use: picks per query and launch counts, for ranking app results. */
    val searchSignals: StateFlow<SearchSignals> = launchHistoryRepository.observeSearchSignals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchSignals.EMPTY)

    /** [app] was opened from the search results for [query]; enough picks for one query move the app to the top for it. */
    fun onSearchPick(app: AppInfo, query: String) {
        viewModelScope.launch { launchHistoryRepository.recordSearchPick(rankBySearchRelevance.normalize(query), app) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val contactResults: StateFlow<ImmutableList<ContactInfo>> = combine(searchQuery, settingsRepository.settings) { query, settings ->
        query to settings.searchContactsEnabled
    }.flatMapLatest { (query, enabled) ->
        if (!enabled || !contactPermissionRepository.isGranted() || query.isBlank()) {
            flowOf(emptyList())
        } else {
            flow {
                // The Provider only does substring LIKE, alphabetically: take plenty, then rank with the shared model.
                val matches = contactRepository.searchContacts(query.trim(), CONTACT_CANDIDATES)
                emit(rankBySearchRelevance(matches, query) { it.displayName }.take(MAX_CONTACT_RESULTS))
            }
        }
    }.map { it.toImmutableList() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), persistentListOf())

    /** Search's system Settings section — no permission gating (unlike [contactResults]), just the "Search settings" toggle and a real query. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val settingsResults: StateFlow<ImmutableList<SettingsSearchEntry>> = combine(searchQuery, settingsRepository.settings) { query, settings ->
        query to settings.searchSettingsEnabled
    }.flatMapLatest { (query, enabled) ->
        if (!enabled || query.isBlank()) {
            flowOf(emptyList())
        } else {
            flow {
                // A keyword alias counts too ("internet" finds Wi-Fi).
                val entries = systemSettingsRepository.availableEntries()
                emit(rankBySearchRelevance.rank(entries, query, keys = { listOf(it.label) + it.keywords }).take(MAX_SETTINGS_RESULTS))
            }
        }
    }.map { it.toImmutableList() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), persistentListOf())

    /** The store the no-results screen offers, looked up again each time a search starts so a store installed or disabled meanwhile is picked up. */
    val appStore: StateFlow<AppStore?> = searchQuery.map { it.isNotBlank() }.distinctUntilChanged().filter { it }
        .map { appStoreRepository.availableStore() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun appStoreSearchIntent(store: AppStore, query: String): Intent = appStoreRepository.searchIntent(store, query)

    private val contactsPermissionPromptDismissed = MutableStateFlow(false)

    /**
     * True while the drawer search wants to show contacts (the setting is on, and there's a real
     * query) but `READ_CONTACTS` isn't actually granted — most commonly because it was revoked via
     * system Settings after being granted once (the in-app toggle itself already reverts to off on
     * an initial denial, so this specifically covers that external-revocation case). Stays false
     * once the user taps the prompt's own button, regardless of whether they actually complete the
     * grant afterward — same dismiss-on-click contract as Home's usage-access prompt (see chat history).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val showContactsPermissionPrompt: StateFlow<Boolean> = combine(
        searchQuery,
        settingsRepository.settings,
        contactsPermissionPromptDismissed,
    ) { query, settings, dismissed ->
        query.isNotBlank() && settings.searchContactsEnabled && !dismissed && !contactPermissionRepository.isGranted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Called the moment the contacts-permission prompt's own button is tapped. */
    fun dismissContactsPermissionPrompt() {
        contactsPermissionPromptDismissed.value = true
    }

    private val contactsSettingPromptDismissed = MutableStateFlow(false)

    /**
     * True while the drawer search has a real query and `READ_CONTACTS` is already granted, but
     * the "Search contacts" setting itself is off — most commonly because it was granted from
     * Settings → Permissions (which only requests the OS permission, see `PermissionsScreen`'s own
     * `PermissionKind.CONTACTS` branch) without also flipping the App Drawer's own toggle. The
     * mirror image of [showContactsPermissionPrompt]: that one needs the setting on and the
     * permission missing, this one needs the permission granted and the setting off — the two can
     * never both be true. Same dismiss-on-click contract as [showContactsPermissionPrompt].
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val showContactsSettingPrompt: StateFlow<Boolean> = combine(
        searchQuery,
        settingsRepository.settings,
        contactsSettingPromptDismissed,
    ) { query, settings, dismissed ->
        query.isNotBlank() && !settings.searchContactsEnabled && !dismissed && contactPermissionRepository.isGranted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * Called the moment the contacts-setting prompt's own button is tapped — turns the setting on
     * directly rather than sending the user anywhere, since the OS permission is already granted
     * and there's nothing left to ask for.
     */
    fun enableContactSearch() {
        contactsSettingPromptDismissed.value = true
        viewModelScope.launch { settingsRepository.setSearchContactsEnabled(true) }
    }

    /** The notifications zone of an app's long-press menu, live for as long as the menu is open. */
    fun observeAppNotifications(app: AppInfo): Flow<AppNotificationsState> = observeAppNotificationsUseCase(app.packageName, app.userHandle)

    /** Dismisses these notifications by key. False when the listener isn't connected, so nothing was dismissed. */
    fun dismissNotifications(keys: List<String>): Boolean = notificationActionController.dismiss(keys)

    /** Opens the notification's own screen, then clears it if its app asked for that on open. A persistent notification is never cleared. */
    fun openNotification(notification: NotificationInfo) {
        if (notificationOpener.open(notification.contentIntent) && notification.autoCancel && notification.isClearable) {
            notificationActionController.dismiss(listOf(notification.key))
        }
    }

    /** F12's long-press "App info" row — see [AppRepository.openAppDetails]. */
    fun openAppInfo(app: AppInfo) = appRepository.openAppDetails(app)

    fun onFavoritesAction(app: AppInfo, action: QuickPlacementAction) = applyPlacement(PlacementList.FAVORITES, PlacedItem.SingleApp(app), action)

    fun onDockAction(app: AppInfo, action: QuickPlacementAction) = applyPlacement(PlacementList.DOCK, PlacedItem.SingleApp(app), action)

    fun onFolderFavoritesAction(folder: Folder, action: QuickPlacementAction) = applyPlacement(PlacementList.FAVORITES, PlacedItem.FolderItem(folder), action)

    fun onFolderDockAction(folder: Folder, action: QuickPlacementAction) = applyPlacement(PlacementList.DOCK, PlacedItem.FolderItem(folder), action)

    private val _hiddenAdd = MutableStateFlow<HiddenAdd?>(null)

    /** Set while an add to a part Home does not show waits for an answer. */
    val hiddenAdd: StateFlow<HiddenAdd?> = _hiddenAdd.asStateFlow()

    /** Adds the waiting item, putting its part back on Home first when [show]. */
    fun confirmHiddenAdd(show: Boolean) {
        val pending = _hiddenAdd.value ?: return
        _hiddenAdd.value = null
        viewModelScope.launch {
            addToActiveList(pending.list, pending.item)
            if (show) addToActiveList.show(pending.list)
        }
    }

    fun cancelHiddenAdd() {
        _hiddenAdd.value = null
    }

    private fun applyPlacement(list: PlacementList, item: PlacedItem, action: QuickPlacementAction) {
        viewModelScope.launch {
            when (action) {
                is QuickPlacementAction.Add -> {
                    val hidden = addToActiveList.hiddenContent(list)
                    if (hidden == null) addToActiveList(list, item) else _hiddenAdd.value = HiddenAdd(list, item, hidden)
                }
                is QuickPlacementAction.Remove -> removeFromActiveList(list, item)
                is QuickPlacementAction.Full -> Unit
            }
        }
    }

    /**
     * The full folder library — backs F-Folders' "Add to folder" page in
     * [com.facetlauncher.app.ui.components.AppContextMenu]. A folder is global, so this is the
     * one list every long-press context (Drawer, Search) offers to, regardless of where (if
     * anywhere) each folder is currently placed.
     */
    val folders: StateFlow<ImmutableList<Folder>> = folderRepository.observeFolders()
        .map { it.toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), persistentListOf())

    /** Creates a brand-new folder and adds [app] as its first member. Membership only — placing the folder onto a Dock/Favorites list is a separate, explicit action (the picker). */
    fun createFolder(app: AppInfo, name: String) {
        viewModelScope.launch {
            val folderId = folderRepository.createFolder(name)
            folderRepository.addAppToFolder(folderId, app)
        }
    }

    fun addToFolder(app: AppInfo, folderId: Long) {
        viewModelScope.launch { folderRepository.addAppToFolder(folderId, app) }
    }

    fun removeFromFolder(folderId: Long, app: AppInfo) {
        viewModelScope.launch { folderRepository.removeAppFromFolder(folderId, app) }
    }

    /** A drag-to-reorder on Home's apps list or Dock: saves the active facet's list in the new order. */
    fun onReorderList(list: PlacementList, orderedItems: List<PlacedItem>) {
        viewModelScope.launch { reorderActiveList(list, orderedItems) }
    }

    /** A drag on Home's grid: saves where each Favorite now sits. */
    fun onMoveGridItems(landscape: Boolean, cells: Map<String, GridCell>) {
        viewModelScope.launch { reorderActiveList.saveGridCells(landscape, cells) }
    }

    /** A drag-to-reorder inside an open folder. */
    fun onReorderFolderApps(folderId: Long, orderedApps: List<AppInfo>) {
        viewModelScope.launch {
            // [orderedApps] lacks the folder's hidden apps, which keep their slots.
            val hidden = hiddenKeys.value
            val full = if (hidden.isEmpty()) null else folderRepository.observeFolders().first().firstOrNull { it.id == folderId }?.apps
            folderRepository.reorderFolderApps(folderId, if (full == null) orderedApps else mergeReorder(full, orderedApps) { it.vaultKey in hidden })
        }
    }

    fun renameFolder(folderId: Long, name: String) {
        viewModelScope.launch { folderRepository.renameFolder(folderId, name) }
    }

    /** Phase 9's connections sheet — fetched fresh per contact, only when their sheet actually opens (fetched on open like the app menu's notifications). */
    suspend fun getConnections(contact: ContactInfo): List<ContactConnection> = contactRepository.getConnections(contact.id)

    private val usageRefresh = MutableStateFlow(0)

    /** For what nothing reports, like Android's usage statistics: called when the launcher comes to the front. */
    fun refreshUsageSuggestions() {
        usageRefresh.value++
    }

    /** The search sheet's usage sections, kept ready before search is opened, however it is opened. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val usageSuggestions: StateFlow<UsageSuggestions> = combine(
        launchHistoryRepository.observeLaunches(),
        hiddenKeys,
        appRepository.observeInstalledApps(),
        usageRefresh,
    ) { _, hidden, _, _ -> hidden }.mapLatest { hidden ->
        UsageSuggestions(
            frequent = launchHistoryRepository.getMostUsedApps(USAGE_SUGGESTIONS_LIMIT, hidden),
            lastUsed = launchHistoryRepository.getRecentApps(USAGE_SUGGESTIONS_LIMIT, hidden),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UsageSuggestions())
}

/** Enough for a few rows of any grid density; the sheet trims to its own column count. */
private const val USAGE_SUGGESTIONS_LIMIT = 12
