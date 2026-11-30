package com.facetlauncher.app.domain

import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.AppVaultRepository
import com.facetlauncher.app.data.FolderRepository
import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.IconOverrideRepository
import com.facetlauncher.app.data.LaunchHistoryRepository
import javax.inject.Inject
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import com.facetlauncher.app.data.PlacementRepository

/**
 * Permanently deletes an app's Favorites (every facet, plus the launcher-wide default list),
 * Dock entries (the launcher-wide default dock, plus every facet's own), and folder membership
 * (every folder in the library, whether or not it's currently placed anywhere), launch history and custom icon the moment it's
 * genuinely uninstalled — as opposed to
 * [PlacementRepository]/[FolderRepository]'s own runtime filtering, which
 * only hides a missing app from view without touching its stored row, so a later reinstall of the
 * same app would otherwise silently restore its old slot/membership. Runs for as long as it's
 * collected — launched once, for the app's lifetime, from
 * [com.facetlauncher.app.ui.launcher.LauncherViewModel].
 *
 * Also collects [AppRepository.observeProfileRemoved] alongside the per-package stream: a Work
 * Profile being unenrolled tears down every app in it atomically, with no guarantee each one also
 * fires its own per-package uninstall event on the way out — so that case is handled as its own
 * bulk `removeByUserId` sweep rather than relying on individual events for it. Scoped to the
 * *specific* handle that was removed (via `Intent.EXTRA_USER`), not every row sharing its display
 * [com.facetlauncher.app.data.model.AppProfile] category — two distinct profiles (e.g. a real Work
 * Profile and a clone profile) can land on the same category, and a bulk-by-category sweep would
 * wipe the surviving one's still-live rows too.
 */
class CleanUpUninstalledAppsUseCase @Inject constructor(
    private val appRepository: AppRepository,
    private val placementRepository: PlacementRepository,
    private val folderRepository: FolderRepository,
    private val launchHistoryRepository: LaunchHistoryRepository,
    // Defaulted so tests that don't cover custom icons needn't build one; Hilt always supplies it.
    private val iconOverrideRepository: IconOverrideRepository? = null,
    // A vaulted app that is uninstalled stays vaulted, so a reinstall stays hidden; only a removed profile clears its entries.
    private val appVaultRepository: AppVaultRepository? = null,
    // Hidden apps follow the vault: kept on uninstall, cleared with their profile.
    private val hiddenAppRepository: HiddenAppRepository? = null,
) {
    suspend operator fun invoke() = coroutineScope {
        launch {
            appRepository.observeUninstalledPackages().collect { (packageName, userId) ->
                placementRepository.removeByPackage(packageName, userId)
                folderRepository.removeByPackage(packageName, userId)
                launchHistoryRepository.removeByPackage(packageName, userId)
                iconOverrideRepository?.removeByPackage(packageName, userId)
            }
        }
        launch {
            appRepository.observeProfileRemoved().collect { handle ->
                val userId = handle.hashCode()
                placementRepository.removeByUserId(userId)
                folderRepository.removeByUserId(userId)
                launchHistoryRepository.removeByUserId(userId)
                iconOverrideRepository?.removeByUserId(userId)
                appVaultRepository?.removeByUserId(userId)
                hiddenAppRepository?.removeByUserId(userId)
            }
        }
    }
}
