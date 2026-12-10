package com.facetlauncher.app.domain

import android.content.pm.ApplicationInfo
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppCategoriesTest {

    private fun app(packageName: String, systemCategory: Int = ApplicationInfo.CATEGORY_UNDEFINED, label: String = packageName) =
        AppInfo(packageName = packageName, activityName = ".Main", label = label, icon = null, systemCategory = systemCategory)

    @Test
    fun `a declared category maps to its tab`() {
        assertEquals(AppCategory.ENTERTAINMENT, categoryOf(app("com.example.a", ApplicationInfo.CATEGORY_GAME)))
        assertEquals(AppCategory.ENTERTAINMENT, categoryOf(app("com.example.b", ApplicationInfo.CATEGORY_AUDIO)))
        assertEquals(AppCategory.ENTERTAINMENT, categoryOf(app("com.example.c", ApplicationInfo.CATEGORY_VIDEO)))
        assertEquals(AppCategory.ENTERTAINMENT, categoryOf(app("com.example.d", ApplicationInfo.CATEGORY_IMAGE)))
        assertEquals(AppCategory.SOCIAL, categoryOf(app("com.example.e", ApplicationInfo.CATEGORY_SOCIAL)))
        assertEquals(AppCategory.ENTERTAINMENT, categoryOf(app("com.example.f", ApplicationInfo.CATEGORY_NEWS)))
        assertEquals(AppCategory.UTILITIES, categoryOf(app("com.example.g", ApplicationInfo.CATEGORY_MAPS)))
        assertEquals(AppCategory.PRODUCTIVITY, categoryOf(app("com.example.h", ApplicationInfo.CATEGORY_PRODUCTIVITY)))
    }

    @Test
    fun `an app that declares nothing falls back to its package name`() {
        assertEquals(AppCategory.PRODUCTIVITY, categoryOf(app("com.hdfcbank.mobile")))
        assertEquals(AppCategory.SOCIAL, categoryOf(app("com.whatsapp")))
        assertEquals(AppCategory.SOCIAL, categoryOf(app("com.google.android.dialer")))
        assertEquals(AppCategory.SOCIAL, categoryOf(app("com.google.android.contacts")))
        assertEquals(AppCategory.SOCIAL, categoryOf(app("com.google.android.apps.messaging")))
        assertEquals(AppCategory.SOCIAL, categoryOf(app("com.samsung.android.dialer")))
        assertEquals(AppCategory.UTILITIES, categoryOf(app("com.android.deskclock")))
        assertEquals(AppCategory.PRODUCTIVITY, categoryOf(app("com.google.android.keep")))
        assertEquals(AppCategory.SHOPPING, categoryOf(app("in.amazon.mShop")))
        assertEquals(AppCategory.ENTERTAINMENT, categoryOf(app("com.spotify.music")))
    }

    @Test
    fun `an app with neither a declared category nor a known name is Other`() {
        assertEquals(AppCategory.OTHER, categoryOf(app("com.android.vending")))
        assertEquals(AppCategory.OTHER, categoryOf(app("org.example.zzz")))
    }

    @Test
    fun `a declared category wins over the package name`() {
        // Given a game whose package name looks like a bank
        val game = app("com.example.bankheist", ApplicationInfo.CATEGORY_GAME)

        // Then the declared category is used
        assertEquals(AppCategory.ENTERTAINMENT, categoryOf(game))
    }

    @Test
    fun `the user's choice wins over everything`() {
        // Given a declared news app the user moved to Utilities
        val app = app("com.example.reader", ApplicationInfo.CATEGORY_NEWS)

        // When resolving with their override
        val category = categoryOf(app, overrides = mapOf("com.example.reader" to AppCategory.UTILITIES))

        // Then the override is used
        assertEquals(AppCategory.UTILITIES, category)
    }

    @Test
    fun `an unmapped system category counts as undeclared`() {
        assertNull(categoryFromSystem(ApplicationInfo.CATEGORY_UNDEFINED))
        assertNull(categoryFromSystem(99))
    }

    @Test
    fun `grouping keeps the categories' order and each group's own order`() {
        // Given apps listed alphabetically across three categories
        val apps = listOf(
            app("com.example.alpha", ApplicationInfo.CATEGORY_GAME),
            app("com.example.beta", ApplicationInfo.CATEGORY_SOCIAL),
            app("com.example.gamma", ApplicationInfo.CATEGORY_GAME),
            app("org.example.delta"),
        )

        // When grouped
        val groups = groupByCategory(apps)

        // Then categories follow the enum order and apps keep their order inside each
        assertEquals(listOf(AppCategory.SOCIAL, AppCategory.ENTERTAINMENT, AppCategory.OTHER), groups.keys.toList())
        assertEquals(listOf("com.example.alpha", "com.example.gamma"), groups.getValue(AppCategory.ENTERTAINMENT).map { it.packageName })
    }

    @Test
    fun `a category with no apps gets no entry`() {
        val groups = groupByCategory(listOf(app("org.example.only")))

        assertEquals(listOf(AppCategory.OTHER), groups.keys.toList())
    }

    @Test
    fun `an override moves an app into its new group and can empty the old one`() {
        // Given the only game, moved to Utilities
        val apps = listOf(app("com.example.g", ApplicationInfo.CATEGORY_GAME))

        // When grouped with the override
        val groups = groupByCategory(apps, mapOf("com.example.g" to AppCategory.UTILITIES))

        // Then Entertainment disappears and Utilities holds it
        assertEquals(listOf(AppCategory.UTILITIES), groups.keys.toList())
    }

    @Test
    fun `fromName ignores a name this version does not know`() {
        assertEquals(AppCategory.SOCIAL, AppCategory.fromName("SOCIAL"))
        assertNull(AppCategory.fromName("TELEPORTATION"))
        assertNull(AppCategory.fromName(null))
    }

    @Test
    fun `a name from the eleven category draft reads as the category that replaced it`() {
        assertEquals(AppCategory.ENTERTAINMENT, AppCategory.fromName("GAMES"))
        assertEquals(AppCategory.ENTERTAINMENT, AppCategory.fromName("PHOTOS"))
        assertEquals(AppCategory.PRODUCTIVITY, AppCategory.fromName("FINANCE"))
        assertEquals(AppCategory.UTILITIES, AppCategory.fromName("MAPS_TRAVEL"))
    }

    @Test
    fun `the drawer's tabs are the categories that have apps, in the enum's order`() {
        assertEquals(
            listOf(AppCategory.SOCIAL, AppCategory.ENTERTAINMENT, AppCategory.OTHER),
            categoryTabs(setOf(AppCategory.OTHER, AppCategory.ENTERTAINMENT, AppCategory.SOCIAL)),
        )
        assertEquals(emptyList<AppCategory>(), categoryTabs(emptySet()))
    }
}
