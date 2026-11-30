package com.facetlauncher.app.data

import com.facetlauncher.app.data.local.HiddenAppDao
import com.facetlauncher.app.data.local.HiddenAppEntity
import com.facetlauncher.app.data.model.parseVaultKey
import com.facetlauncher.app.data.model.vaultKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Which apps each facet hides, as `vaultKey`s (a package in one profile). Not a vault: no PIN, nothing is removed, and an
 * uninstalled app stays hidden so a reinstall does too. A deleted facet takes its rows with it.
 */
@Singleton
open class HiddenAppRepository @Inject constructor(private val dao: HiddenAppDao) {

    /** Every facet's hidden keys, by facet id; a facet hiding nothing is absent. */
    open fun observeAll(): Flow<Map<Long, Set<String>>> = dao.observeAll().map { rows ->
        rows.groupBy { it.facetId }.mapValues { (_, hidden) -> hidden.mapTo(HashSet()) { vaultKey(it.packageName, it.userId) } }
    }.distinctUntilChanged()

    open fun observe(facetId: Long): Flow<Set<String>> = observeAll().map { it[facetId].orEmpty() }.distinctUntilChanged()

    open suspend fun hide(facetId: Long, keys: Collection<String>) {
        dao.insert(keys.mapNotNull(::parseVaultKey).map { (packageName, userId) -> HiddenAppEntity(facetId, packageName, userId) })
    }

    open suspend fun unhide(facetId: Long, key: String) {
        val (packageName, userId) = parseVaultKey(key) ?: return
        dao.delete(facetId, packageName, userId)
    }

    /** A whole profile was removed: its apps can never come back. */
    suspend fun removeByUserId(userId: Int) = dao.deleteByUserId(userId)
}
