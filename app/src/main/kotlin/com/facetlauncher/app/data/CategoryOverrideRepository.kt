package com.facetlauncher.app.data

import com.facetlauncher.app.data.local.CategoryOverrideDao
import com.facetlauncher.app.data.local.CategoryOverrideEntity
import com.facetlauncher.app.data.model.AppCategory
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The categories the user chose for single apps, by package name. They are kept for an uninstalled app, so a reinstall
 * lands where it was; a row naming a category this version does not know is ignored, not deleted.
 */
@Singleton
open class CategoryOverrideRepository @Inject constructor(private val dao: CategoryOverrideDao) {

    open val overrides: Flow<Map<String, AppCategory>> = dao.observeAll().map { rows -> rows.toOverrides() }.distinctUntilChanged()

    open suspend fun getAll(): Map<String, AppCategory> = dao.getAll().toOverrides()

    open suspend fun set(packageName: String, category: AppCategory) = dao.upsert(CategoryOverrideEntity(packageName, category.name))

    /** Puts [packageName] back to the category it would get without a choice. */
    open suspend fun clear(packageName: String) = dao.delete(packageName)

    /** Replaces every choice, as a backup restore does. */
    suspend fun replaceAll(overrides: Map<String, AppCategory>) {
        dao.deleteAll()
        dao.upsertAll(overrides.map { (packageName, category) -> CategoryOverrideEntity(packageName, category.name) })
    }

    private fun List<CategoryOverrideEntity>.toOverrides(): Map<String, AppCategory> =
        mapNotNull { row -> AppCategory.fromName(row.category)?.let { row.packageName to it } }.toMap()
}
