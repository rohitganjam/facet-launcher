package com.facetlauncher.app.domain

import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.BackupHiddenApp
import com.facetlauncher.app.data.model.parseVaultKey
import com.facetlauncher.app.data.model.vaultKey
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * A facet's hidden apps in and out of a backup. A user id is not portable, so each is saved by its profile; on restore an
 * entry is dropped unless exactly one profile on this device matches, like an unresolved placement staying unshown.
 */
class HiddenAppsBackupUseCase @Inject constructor(
    private val hiddenAppRepository: HiddenAppRepository,
    private val appRepository: AppRepository,
) {
    suspend fun export(facetId: Long): List<BackupHiddenApp> = hiddenAppRepository.observe(facetId).first()
        .mapNotNull(::parseVaultKey)
        .mapNotNull { (packageName, userId) ->
            val profile = AppProfile.entries.firstOrNull { profile -> appRepository.handlesFor(profile).any { it.hashCode() == userId } }
            profile?.let { BackupHiddenApp(packageName, it.name) }
        }
        .sortedBy { it.packageName }

    suspend fun restore(facetId: Long, entries: List<BackupHiddenApp>) {
        val keys = entries.mapNotNull { entry ->
            val profile = AppProfile.entries.firstOrNull { it.name == entry.profile } ?: return@mapNotNull null
            appRepository.handlesFor(profile).singleOrNull()?.let { vaultKey(entry.packageName, it.hashCode()) }
        }
        if (keys.isNotEmpty()) hiddenAppRepository.hide(facetId, keys)
    }
}
