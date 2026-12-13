package com.facetlauncher.app.ui.drawer

import com.facetlauncher.app.domain.RecentlyChangedAppsUseCase
import com.facetlauncher.app.domain.RecentlyInstalledAppsUseCase
import com.facetlauncher.app.domain.GroupAppsByLetterUseCase
import com.facetlauncher.app.ui.drawer.DrawerListUseCases
import android.app.PendingIntent
import android.content.Intent
import android.os.UserHandle
import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.AppStoreRepository
import com.facetlauncher.app.data.ContactPermissionRepository
import com.facetlauncher.app.data.ContactRepository
import com.facetlauncher.app.data.FolderRepository
import com.facetlauncher.app.data.NotificationActionController
import com.facetlauncher.app.data.NotificationAccessRepository
import com.facetlauncher.app.data.NotificationBadgeRepository
import com.facetlauncher.app.data.NotificationOpener
import com.facetlauncher.app.data.PrivateSpaceRepository
import com.facetlauncher.app.data.PrivateSpaceState
import com.facetlauncher.app.data.SecureFolderRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.SystemSettingsRepository
import com.facetlauncher.app.data.LaunchHistoryRepository
import com.facetlauncher.app.data.model.ContactInfo
import com.facetlauncher.app.data.model.SearchSignals
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppStore
import com.facetlauncher.app.data.model.DrawerSettingChange
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.SearchBarPosition
import com.facetlauncher.app.data.model.NotificationInfo
import com.facetlauncher.app.data.model.SettingsSearchEntry
import com.facetlauncher.app.domain.AppNotificationsState
import com.facetlauncher.app.domain.ObserveAppNotificationsUseCase
import com.facetlauncher.app.domain.RankBySearchRelevanceUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import com.facetlauncher.app.domain.AddToActiveListUseCase
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.domain.QuickPlacementAction
import com.facetlauncher.app.domain.RemoveFromActiveListUseCase
import com.facetlauncher.app.domain.ReorderActiveListUseCase
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.PlacedItem

/**
 * Covers [DrawerViewModel.showContactsPermissionPrompt] and [DrawerViewModel.settingsResults]'s own
 * enabled/query gating. [DrawerViewModel.contactResults] and the other fetch-on-open methods are
 * exercised indirectly through this ViewModel elsewhere/on-device.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DrawerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun drawerViewModel(
        searchContactsEnabled: Boolean = false,
        contactsPermissionGranted: Boolean = false,
        searchSettingsEnabled: Boolean = false,
        systemSettingsRepository: SystemSettingsRepository = mock(SystemSettingsRepository::class.java),
        appStoreRepository: AppStoreRepository = mock(AppStoreRepository::class.java),
        // Exposed so a test can hand in its own mock and verify a write against it afterward
        // (see `enableContactSearch turns the search-contacts setting on`).
        settingsRepository: SettingsRepository = mock(SettingsRepository::class.java).also {
            `when`(it.settings).thenReturn(
                flowOf(LauncherSettings(searchContactsEnabled = searchContactsEnabled, searchSettingsEnabled = searchSettingsEnabled)),
            )
        },
        secureFolderIntent: Intent? = null,
        privateSpaceState: PrivateSpaceState = PrivateSpaceState.NotConfigured,
        notificationActionController: NotificationActionController = NotificationActionController(),
        notificationOpener: NotificationOpener = mock(NotificationOpener::class.java),
        observeAppNotifications: ObserveAppNotificationsUseCase = mock(ObserveAppNotificationsUseCase::class.java),
        launchHistoryRepository: LaunchHistoryRepository = mock(LaunchHistoryRepository::class.java).also {
            `when`(it.observeSearchSignals()).thenReturn(flowOf(SearchSignals.EMPTY))
        },
        contactRepository: ContactRepository = mock(ContactRepository::class.java),
        addToActiveList: AddToActiveListUseCase = mock(AddToActiveListUseCase::class.java),
        removeFromActiveList: RemoveFromActiveListUseCase = mock(RemoveFromActiveListUseCase::class.java),
        reorderActiveList: ReorderActiveListUseCase = mock(ReorderActiveListUseCase::class.java),
        launches: Flow<Unit> = flowOf(Unit),
        mostUsed: List<AppInfo> = emptyList(),
    ): DrawerViewModel {
        `when`(launchHistoryRepository.observeLaunches()).thenReturn(launches)
        runBlocking {
            `when`(launchHistoryRepository.getMostUsedApps(12)).thenReturn(mostUsed)
            `when`(launchHistoryRepository.getRecentApps(12)).thenReturn(emptyList())
        }
        val appRepository = mock(AppRepository::class.java)
        `when`(appRepository.observeInstalledApps()).thenReturn(flowOf(emptyList()))

        val contactPermissionRepository = mock(ContactPermissionRepository::class.java)
        `when`(contactPermissionRepository.isGranted()).thenReturn(contactsPermissionGranted)

        val notificationBadgeRepository = mock(NotificationBadgeRepository::class.java)
        `when`(notificationBadgeRepository.badgeCounts).thenReturn(MutableStateFlow(emptyMap()))

        val folderRepository = mock(FolderRepository::class.java)
        `when`(folderRepository.observeFolders()).thenReturn(flowOf(emptyList()))

        val secureFolderRepository = mock(SecureFolderRepository::class.java)
        `when`(secureFolderRepository.launchIntent()).thenReturn(secureFolderIntent)

        val privateSpaceRepository = mock(PrivateSpaceRepository::class.java)
        `when`(privateSpaceRepository.observePrivateSpaceState()).thenReturn(flowOf(privateSpaceState))

        return DrawerViewModel(
            appRepository = appRepository,
            settingsRepository = settingsRepository,
            contactPermissionRepository = contactPermissionRepository,
            contactRepository = contactRepository,
            systemSettingsRepository = systemSettingsRepository,
            appStoreRepository = appStoreRepository,
            notificationBadgeRepository = notificationBadgeRepository,
            notificationAccessRepository = mock(NotificationAccessRepository::class.java),
            rankBySearchRelevance = RankBySearchRelevanceUseCase(),
            addToActiveList = addToActiveList,
            removeFromActiveList = removeFromActiveList,
            reorderActiveList = reorderActiveList,
            folderRepository = folderRepository,
            secureFolderRepository = secureFolderRepository,
            privateSpaceRepository = privateSpaceRepository,
            notificationActionController = notificationActionController,
            notificationOpener = notificationOpener,
            observeAppNotificationsUseCase = observeAppNotifications,
            launchHistoryRepository = launchHistoryRepository,
            listUseCases = DrawerListUseCases(RankBySearchRelevanceUseCase(), GroupAppsByLetterUseCase(), RecentlyInstalledAppsUseCase(), RecentlyChangedAppsUseCase()),
            facetRepository = mock(com.facetlauncher.app.data.FacetRepository::class.java).also { `when`(it.observeFacets()).thenReturn(flowOf(emptyList())) },
        )
    }

    private val chatApp = AppInfo(packageName = "com.example.chat", activityName = ".Main", label = "Chat", icon = null, userHandle = mock(UserHandle::class.java))
    private val message = NotificationInfo(packageName = "com.example.chat", silent = false, key = "k1", title = "Priya", text = "Hi", contentIntent = mock(PendingIntent::class.java))

    @Test
    fun `usage suggestions are ready without anything asking for them`() = runTest {
        // Given an app opened from Facet
        val launchHistory = mock(LaunchHistoryRepository::class.java)
        `when`(launchHistory.observeSearchSignals()).thenReturn(flowOf(SearchSignals.EMPTY))

        // When the drawer's view model is made, as it is with Home
        val viewModel = drawerViewModel(launchHistoryRepository = launchHistory, mostUsed = listOf(chatApp))
        testDispatcher.scheduler.advanceUntilIdle()

        // Then they are there before search is ever opened
        assertEquals(UsageSuggestions(frequent = listOf(chatApp), lastUsed = emptyList()), viewModel.usageSuggestions.value)
    }

    @Test
    fun `usage suggestions are read again after a launch and on return to the launcher`() = runTest {
        // Given suggestions already read once
        val launchHistory = mock(LaunchHistoryRepository::class.java)
        `when`(launchHistory.observeSearchSignals()).thenReturn(flowOf(SearchSignals.EMPTY))
        val launches = MutableStateFlow(0)
        val viewModel = drawerViewModel(launchHistoryRepository = launchHistory, launches = launches.map { })
        testDispatcher.scheduler.advanceUntilIdle()

        // When a launch is recorded, then when the launcher comes to the front
        `when`(launchHistory.getRecentApps(12)).thenReturn(listOf(chatApp))
        launches.value = 1
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(chatApp), viewModel.usageSuggestions.value.lastUsed)

        `when`(launchHistory.getMostUsedApps(12)).thenReturn(listOf(chatApp))
        viewModel.refreshUsageSuggestions()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then each change is picked up
        assertEquals(listOf(chatApp), viewModel.usageSuggestions.value.frequent)
    }

    @Test
    fun `a search pick is recorded under the normalized query`() = runTest {
        // Given the drawer
        val launchHistory = mock(LaunchHistoryRepository::class.java)
        `when`(launchHistory.observeSearchSignals()).thenReturn(flowOf(SearchSignals.EMPTY))
        val viewModel = drawerViewModel(launchHistoryRepository = launchHistory)

        // When an app is opened from the results for a query with stray case and spaces
        viewModel.onSearchPick(chatApp, " Chat ")
        testDispatcher.scheduler.advanceUntilIdle()

        // Then the pick is stored under the query as search compares it
        verify(launchHistory).recordSearchPick("chat", chatApp)
    }

    @Test
    fun `contact results rank a name starting with the query first even past the provider's alphabetical order`() = runTest {
        // Given more substring matches than are shown, the best one last alphabetically
        val contacts = listOf("Allison", "Bryson", "Carson", "Dawson", "Emerson", "Sonia").mapIndexed { i, name ->
            ContactInfo(id = "$i", displayName = name, phoneNumber = "")
        }
        val contactRepository = mock(ContactRepository::class.java)
        `when`(contactRepository.searchContacts("son", 50)).thenReturn(contacts)
        val viewModel = drawerViewModel(searchContactsEnabled = true, contactsPermissionGranted = true, contactRepository = contactRepository)
        backgroundScope.launch { viewModel.contactResults.collect {} }

        // When searching
        viewModel.onQueryChange("son")
        testDispatcher.scheduler.advanceUntilIdle()

        // Then Sonia leads and the list still holds five
        assertEquals("Sonia", viewModel.contactResults.value.first().displayName)
        assertEquals(5, viewModel.contactResults.value.size)
    }

    @Test
    fun `observeAppNotifications asks the use case for this app's package and profile`() = runTest {
        // Given a use case that reports one notification for the app
        val useCase = mock(ObserveAppNotificationsUseCase::class.java)
        `when`(useCase(chatApp.packageName, chatApp.userHandle)).thenReturn(flowOf(AppNotificationsState(listOf(message))))
        val viewModel = drawerViewModel(observeAppNotifications = useCase)

        // When observing the app's notifications
        val state = viewModel.observeAppNotifications(chatApp).first()

        // Then the use case's state comes through
        assertEquals(AppNotificationsState(listOf(message)), state)
    }

    @Test
    fun `dismissNotifications reports whether the listener took the request`() {
        // Given a listener that is connected
        val controller = NotificationActionController()
        val dismissed = mutableListOf<List<String>>()
        controller.attach { dismissed += it }
        val viewModel = drawerViewModel(notificationActionController = controller)

        // When dismissing, then the keys reach it and success is reported
        assertEquals(true, viewModel.dismissNotifications(listOf("k1", "k2")))
        assertEquals(listOf(listOf("k1", "k2")), dismissed)

        // And with the listener gone, nothing is dismissed and failure is reported
        controller.detach()
        assertEquals(false, viewModel.dismissNotifications(listOf("k1")))
    }

    @Test
    fun `openNotification sends the intent and clears a notification that asked to auto-cancel`() {
        // Given an auto-cancel notification, a listener that is connected, and an intent that sends
        val opener = mock(NotificationOpener::class.java)
        `when`(opener.open(message.contentIntent)).thenReturn(true)
        val controller = NotificationActionController()
        val dismissed = mutableListOf<List<String>>()
        controller.attach { dismissed += it }
        val viewModel = drawerViewModel(notificationOpener = opener, notificationActionController = controller)

        // When opening it
        viewModel.openNotification(message.copy(autoCancel = true))

        // Then it is cleared, as the notification shade would
        assertEquals(listOf(listOf("k1")), dismissed)
    }

    @Test
    fun `openNotification leaves a notification that did not ask to auto-cancel`() {
        // Given a notification that stays after being opened
        val opener = mock(NotificationOpener::class.java)
        `when`(opener.open(message.contentIntent)).thenReturn(true)
        val controller = NotificationActionController()
        val dismissed = mutableListOf<List<String>>()
        controller.attach { dismissed += it }
        val viewModel = drawerViewModel(notificationOpener = opener, notificationActionController = controller)

        // When opening it, then nothing is dismissed
        viewModel.openNotification(message.copy(autoCancel = false))
        assertEquals(emptyList<List<String>>(), dismissed)
    }

    @Test
    fun `openNotification does not clear a notification whose intent could not be sent`() {
        // Given an intent that fails to send, as when the app has since cancelled it
        val opener = mock(NotificationOpener::class.java)
        `when`(opener.open(message.contentIntent)).thenReturn(false)
        val controller = NotificationActionController()
        val dismissed = mutableListOf<List<String>>()
        controller.attach { dismissed += it }
        val viewModel = drawerViewModel(notificationOpener = opener, notificationActionController = controller)

        // When opening an auto-cancel notification, then it is left alone
        viewModel.openNotification(message.copy(autoCancel = true))
        assertEquals(emptyList<List<String>>(), dismissed)
    }

    @Test
    fun `openNotification never clears a persistent notification even if it asked to auto-cancel`() {
        // Given an intent that sends, and a notification that is both auto-cancel and persistent
        val opener = mock(NotificationOpener::class.java)
        `when`(opener.open(message.contentIntent)).thenReturn(true)
        val controller = NotificationActionController()
        val dismissed = mutableListOf<List<String>>()
        controller.attach { dismissed += it }
        val viewModel = drawerViewModel(notificationOpener = opener, notificationActionController = controller)

        // When opening it, then it is opened but left in place, since the listener can't dismiss it
        viewModel.openNotification(message.copy(autoCancel = true, isClearable = false))
        assertEquals(emptyList<List<String>>(), dismissed)
    }

    @Test
    fun `contacts permission prompt is hidden with a blank query even when access isn't granted`() = runTest {
        // Given the setting is on but access isn't granted
        val viewModel = drawerViewModel(searchContactsEnabled = true, contactsPermissionGranted = false)
        backgroundScope.launch { viewModel.showContactsPermissionPrompt.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        // Then the prompt stays hidden while there's no real search query yet
        assertEquals(false, viewModel.showContactsPermissionPrompt.value)
    }

    @Test
    fun `contacts permission prompt is hidden once a query is typed if the setting is off`() = runTest {
        val viewModel = drawerViewModel(searchContactsEnabled = false, contactsPermissionGranted = false)
        backgroundScope.launch { viewModel.showContactsPermissionPrompt.collect {} }

        viewModel.onQueryChange("Ann")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, viewModel.showContactsPermissionPrompt.value)
    }

    @Test
    fun `contacts permission prompt is hidden once a query is typed if access is already granted`() = runTest {
        val viewModel = drawerViewModel(searchContactsEnabled = true, contactsPermissionGranted = true)
        backgroundScope.launch { viewModel.showContactsPermissionPrompt.collect {} }

        viewModel.onQueryChange("Ann")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, viewModel.showContactsPermissionPrompt.value)
    }

    @Test
    fun `contacts permission prompt shows once a query is typed while enabled and ungranted`() = runTest {
        val viewModel = drawerViewModel(searchContactsEnabled = true, contactsPermissionGranted = false)
        backgroundScope.launch { viewModel.showContactsPermissionPrompt.collect {} }

        viewModel.onQueryChange("Ann")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(true, viewModel.showContactsPermissionPrompt.value)
    }

    @Test
    fun `contacts permission prompt stays hidden once dismissed even though access still isn't granted`() = runTest {
        val viewModel = drawerViewModel(searchContactsEnabled = true, contactsPermissionGranted = false)
        backgroundScope.launch { viewModel.showContactsPermissionPrompt.collect {} }
        viewModel.onQueryChange("Ann")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(true, viewModel.showContactsPermissionPrompt.value)

        // When the user taps the prompt's own button
        viewModel.dismissContactsPermissionPrompt()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then it stays hidden regardless of whether the permission actually ends up granted
        assertEquals(false, viewModel.showContactsPermissionPrompt.value)
    }

    @Test
    fun `contacts setting prompt is hidden with a blank query even when access is granted and the setting is off`() = runTest {
        val viewModel = drawerViewModel(searchContactsEnabled = false, contactsPermissionGranted = true)
        backgroundScope.launch { viewModel.showContactsSettingPrompt.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, viewModel.showContactsSettingPrompt.value)
    }

    @Test
    fun `contacts setting prompt is hidden once a query is typed if the setting is already on`() = runTest {
        val viewModel = drawerViewModel(searchContactsEnabled = true, contactsPermissionGranted = true)
        backgroundScope.launch { viewModel.showContactsSettingPrompt.collect {} }

        viewModel.onQueryChange("Ann")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, viewModel.showContactsSettingPrompt.value)
    }

    @Test
    fun `contacts setting prompt is hidden once a query is typed if access isn't granted either`() = runTest {
        val viewModel = drawerViewModel(searchContactsEnabled = false, contactsPermissionGranted = false)
        backgroundScope.launch { viewModel.showContactsSettingPrompt.collect {} }

        viewModel.onQueryChange("Ann")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, viewModel.showContactsSettingPrompt.value)
    }

    @Test
    fun `contacts setting prompt shows once a query is typed while access is granted and the setting is off`() = runTest {
        val viewModel = drawerViewModel(searchContactsEnabled = false, contactsPermissionGranted = true)
        backgroundScope.launch { viewModel.showContactsSettingPrompt.collect {} }

        viewModel.onQueryChange("Ann")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(true, viewModel.showContactsSettingPrompt.value)
    }

    @Test
    fun `contacts setting prompt stays hidden once enableContactSearch is called`() = runTest {
        val viewModel = drawerViewModel(searchContactsEnabled = false, contactsPermissionGranted = true)
        backgroundScope.launch { viewModel.showContactsSettingPrompt.collect {} }
        viewModel.onQueryChange("Ann")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(true, viewModel.showContactsSettingPrompt.value)

        // When the user taps the prompt's own button
        viewModel.enableContactSearch()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then it stays hidden immediately, not just once the setting write is reflected back
        assertEquals(false, viewModel.showContactsSettingPrompt.value)
    }

    @Test
    fun `changeSetting saves a change made on the drawer's sheet`() = runTest {
        val settingsRepository = mock(SettingsRepository::class.java)
        `when`(settingsRepository.settings).thenReturn(flowOf(LauncherSettings()))
        val viewModel = drawerViewModel(settingsRepository = settingsRepository)

        viewModel.changeSetting(DrawerSettingChange.SearchPosition(SearchBarPosition.FLOATING))
        testDispatcher.scheduler.advanceUntilIdle()

        verify(settingsRepository).setSearchBarPosition(SearchBarPosition.FLOATING)
    }

    @Test
    fun `enableContactSearch turns the search-contacts setting on`() = runTest {
        val settingsRepository = mock(SettingsRepository::class.java)
        `when`(settingsRepository.settings).thenReturn(flowOf(LauncherSettings(searchContactsEnabled = false)))
        val viewModel = drawerViewModel(contactsPermissionGranted = true, settingsRepository = settingsRepository)

        viewModel.enableContactSearch()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(settingsRepository).setSearchContactsEnabled(true)
    }

    @Test
    fun `settings results stay empty with a blank query even when the setting is on`() = runTest {
        val viewModel = drawerViewModel(searchSettingsEnabled = true)
        backgroundScope.launch { viewModel.settingsResults.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(emptyList<Any>(), viewModel.settingsResults.value)
    }

    @Test
    fun `settings results stay empty once a query is typed if the setting is off`() = runTest {
        val systemSettingsRepository = mock(SystemSettingsRepository::class.java)
        `when`(systemSettingsRepository.availableEntries()).thenReturn(listOf(SettingsSearchEntry(id = "wifi", label = "Wi-Fi", action = "android.settings.WIFI_SETTINGS")))
        val viewModel = drawerViewModel(searchSettingsEnabled = false, systemSettingsRepository = systemSettingsRepository)
        backgroundScope.launch { viewModel.settingsResults.collect {} }

        viewModel.onQueryChange("wifi")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(emptyList<Any>(), viewModel.settingsResults.value)
    }

    @Test
    fun `settings results surface matches once a query is typed while enabled`() = runTest {
        val entry = SettingsSearchEntry(id = "wifi", label = "Wi-Fi", action = "android.settings.WIFI_SETTINGS")
        val sound = SettingsSearchEntry(id = "sound", label = "Sound", action = "android.settings.SOUND_SETTINGS")
        val systemSettingsRepository = mock(SystemSettingsRepository::class.java)
        `when`(systemSettingsRepository.availableEntries()).thenReturn(listOf(entry, sound))
        val viewModel = drawerViewModel(searchSettingsEnabled = true, systemSettingsRepository = systemSettingsRepository)
        backgroundScope.launch { viewModel.settingsResults.collect {} }

        viewModel.onQueryChange("wifi")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(entry), viewModel.settingsResults.value)
    }

    @Test
    fun `settings results match a keyword alias that is not in the label`() = runTest {
        // Given Wi-Fi, found by "internet"
        val entry = SettingsSearchEntry(id = "wifi", label = "Wi-Fi", action = "android.settings.WIFI_SETTINGS", keywords = listOf("wifi", "internet"))
        val systemSettingsRepository = mock(SystemSettingsRepository::class.java)
        `when`(systemSettingsRepository.availableEntries()).thenReturn(listOf(entry))
        val viewModel = drawerViewModel(searchSettingsEnabled = true, systemSettingsRepository = systemSettingsRepository)
        backgroundScope.launch { viewModel.settingsResults.collect {} }

        // When searching for the alias
        viewModel.onQueryChange("internet")
        testDispatcher.scheduler.advanceUntilIdle()

        // Then the entry is found
        assertEquals(listOf(entry), viewModel.settingsResults.value)
    }

    @Test
    fun `no store is looked up before anything is typed`() = runTest {
        // Given a drawer with an empty query
        val appStoreRepository = mock(AppStoreRepository::class.java)
        val viewModel = drawerViewModel(appStoreRepository = appStoreRepository)
        backgroundScope.launch { viewModel.appStore.collect {} }

        // When nothing is typed
        testDispatcher.scheduler.advanceUntilIdle()

        // Then there is no store and no lookup
        assertEquals(null, viewModel.appStore.value)
        verify(appStoreRepository, never()).availableStore()
    }

    @Test
    fun `the store is looked up once per search not once per keystroke`() = runTest {
        // Given a device with the Play Store
        val appStoreRepository = mock(AppStoreRepository::class.java)
        `when`(appStoreRepository.availableStore()).thenReturn(AppStore.PLAY_STORE)
        val viewModel = drawerViewModel(appStoreRepository = appStoreRepository)
        backgroundScope.launch { viewModel.appStore.collect {} }

        // When typing a query letter by letter
        listOf("d", "du", "duo").forEach { viewModel.onQueryChange(it); testDispatcher.scheduler.advanceUntilIdle() }

        // Then the store is known after a single lookup
        assertEquals(AppStore.PLAY_STORE, viewModel.appStore.value)
        verify(appStoreRepository, times(1)).availableStore()
    }

    @Test
    fun `a new search looks the store up again`() = runTest {
        // Given a search that found the Play Store, after which it was disabled
        val appStoreRepository = mock(AppStoreRepository::class.java)
        `when`(appStoreRepository.availableStore()).thenReturn(AppStore.PLAY_STORE, AppStore.WEB)
        val viewModel = drawerViewModel(appStoreRepository = appStoreRepository)
        backgroundScope.launch { viewModel.appStore.collect {} }
        viewModel.onQueryChange("duo")
        testDispatcher.scheduler.advanceUntilIdle()

        // When the query is cleared and a new search starts
        viewModel.onQueryChange("")
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onQueryChange("maps")
        testDispatcher.scheduler.advanceUntilIdle()

        // Then the store is looked up again
        assertEquals(AppStore.WEB, viewModel.appStore.value)
        verify(appStoreRepository, times(2)).availableStore()
    }

    @Test
    fun `secure folder intent is null when Secure Folder isn't installed`() {
        val viewModel = drawerViewModel(secureFolderIntent = null)

        assertEquals(null, viewModel.secureFolderIntent)
    }

    @Test
    fun `secure folder intent surfaces the repository's launch intent when installed`() {
        val intent = mock(Intent::class.java)
        val viewModel = drawerViewModel(secureFolderIntent = intent)

        assertEquals(intent, viewModel.secureFolderIntent)
    }

    @Test
    fun `private space state defaults to NotConfigured before the repository's flow emits`() = runTest {
        val viewModel = drawerViewModel()

        assertEquals(PrivateSpaceState.NotConfigured, viewModel.privateSpaceState.value)
    }

    @Test
    fun `private space state surfaces the repository's own state once collected`() = runTest {
        val viewModel = drawerViewModel(privateSpaceState = PrivateSpaceState.Locked)
        backgroundScope.launch { viewModel.privateSpaceState.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(PrivateSpaceState.Locked, viewModel.privateSpaceState.value)
    }

    @Test
    fun `the four long-press add actions go to the matching list through AddToActiveListUseCase`() = runTest {
        // Given a drawer with a mocked add use case, an app and a folder
        val addToActiveList = mock(AddToActiveListUseCase::class.java)
        val viewModel = drawerViewModel(addToActiveList = addToActiveList)
        val folder = Folder(id = 3L, name = "Games", apps = emptyList())

        // When the four Add actions fire
        viewModel.onFavoritesAction(chatApp, QuickPlacementAction.Add(null))
        viewModel.onDockAction(chatApp, QuickPlacementAction.Add(null))
        viewModel.onFolderFavoritesAction(folder, QuickPlacementAction.Add(null))
        viewModel.onFolderDockAction(folder, QuickPlacementAction.Add(null))
        testDispatcher.scheduler.advanceUntilIdle()

        // Then each reaches the use case with its own list and item
        verify(addToActiveList).invoke(PlacementList.FAVORITES, PlacedItem.SingleApp(chatApp))
        verify(addToActiveList).invoke(PlacementList.DOCK, PlacedItem.SingleApp(chatApp))
        verify(addToActiveList).invoke(PlacementList.FAVORITES, PlacedItem.FolderItem(folder))
        verify(addToActiveList).invoke(PlacementList.DOCK, PlacedItem.FolderItem(folder))
    }

    @Test
    fun `a Home drag reorder reaches ReorderActiveListUseCase with its list and order`() = runTest {
        // Given a drawer with a mocked reorder use case, an app and a folder
        val reorderActiveList = mock(ReorderActiveListUseCase::class.java)
        val viewModel = drawerViewModel(reorderActiveList = reorderActiveList)
        val ordered = listOf(PlacedItem.FolderItem(Folder(id = 3L, name = "Games", apps = emptyList())), PlacedItem.SingleApp(chatApp))

        // When the Dock and the Favorites list are reordered
        viewModel.onReorderList(PlacementList.DOCK, ordered)
        viewModel.onReorderList(PlacementList.FAVORITES, ordered.reversed())
        testDispatcher.scheduler.advanceUntilIdle()

        // Then each reaches the use case with its own list and order
        verify(reorderActiveList).invoke(PlacementList.DOCK, ordered)
        verify(reorderActiveList).invoke(PlacementList.FAVORITES, ordered.reversed())
    }

    @Test
    fun `the four long-press remove actions go to the matching list through RemoveFromActiveListUseCase`() = runTest {
        // Given a drawer with a mocked remove use case, an app and a folder
        val removeFromActiveList = mock(RemoveFromActiveListUseCase::class.java)
        val viewModel = drawerViewModel(removeFromActiveList = removeFromActiveList)
        val folder = Folder(id = 3L, name = "Games", apps = emptyList())

        // When the four Remove actions fire
        viewModel.onFavoritesAction(chatApp, QuickPlacementAction.Remove(null))
        viewModel.onDockAction(chatApp, QuickPlacementAction.Remove(null))
        viewModel.onFolderFavoritesAction(folder, QuickPlacementAction.Remove(null))
        viewModel.onFolderDockAction(folder, QuickPlacementAction.Remove(null))
        testDispatcher.scheduler.advanceUntilIdle()

        // Then each reaches the use case with its own list and item
        verify(removeFromActiveList).invoke(PlacementList.FAVORITES, PlacedItem.SingleApp(chatApp))
        verify(removeFromActiveList).invoke(PlacementList.DOCK, PlacedItem.SingleApp(chatApp))
        verify(removeFromActiveList).invoke(PlacementList.FAVORITES, PlacedItem.FolderItem(folder))
        verify(removeFromActiveList).invoke(PlacementList.DOCK, PlacedItem.FolderItem(folder))
    }
}
