package com.facetlauncher.app.domain

import android.content.pm.ApplicationInfo
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppCategoriesTest {

    private fun app(packageName: String, systemCategory: Int = ApplicationInfo.CATEGORY_UNDEFINED) =
        AppInfo(packageName = packageName, activityName = ".Main", label = packageName, icon = null, systemCategory = systemCategory)

    @Test
    fun `a declared category maps to its fine category`() {
        assertEquals(AppCategory.GAMES, categoryOf(app("com.example.a", ApplicationInfo.CATEGORY_GAME)))
        assertEquals(AppCategory.MEDIA, categoryOf(app("com.example.b", ApplicationInfo.CATEGORY_AUDIO)))
        assertEquals(AppCategory.MEDIA, categoryOf(app("com.example.c", ApplicationInfo.CATEGORY_VIDEO)))
        assertEquals(AppCategory.PHOTOS, categoryOf(app("com.example.d", ApplicationInfo.CATEGORY_IMAGE)))
        assertEquals(AppCategory.SOCIAL, categoryOf(app("com.example.e", ApplicationInfo.CATEGORY_SOCIAL)))
        assertEquals(AppCategory.NEWS, categoryOf(app("com.example.f", ApplicationInfo.CATEGORY_NEWS)))
        assertEquals(AppCategory.MAPS_TRAVEL, categoryOf(app("com.example.g", ApplicationInfo.CATEGORY_MAPS)))
        assertEquals(AppCategory.PRODUCTIVITY, categoryOf(app("com.example.h", ApplicationInfo.CATEGORY_PRODUCTIVITY)))
    }

    @Test
    fun `an app that declares nothing falls back to its package name`() {
        assertEquals(AppCategory.FINANCE, categoryOf(app("com.hdfcbank.mobile")))
        assertEquals(AppCategory.COMMUNICATION, categoryOf(app("com.whatsapp")))
        assertEquals(AppCategory.COMMUNICATION, categoryOf(app("com.google.android.dialer")))
        assertEquals(AppCategory.COMMUNICATION, categoryOf(app("com.samsung.android.dialer")))
        assertEquals(AppCategory.TOOLS, categoryOf(app("com.android.deskclock")))
        assertEquals(AppCategory.PRODUCTIVITY, categoryOf(app("com.google.android.keep")))
        assertEquals(AppCategory.SHOPPING, categoryOf(app("in.amazon.mShop")))
        assertEquals(AppCategory.MEDIA, categoryOf(app("com.spotify.music")))
    }

    @Test
    fun `generic words place food travel games reading security and health apps`() {
        assertEquals(AppCategory.FOOD, categoryOf(app("com.example.fooddelivery")))
        assertEquals(AppCategory.MAPS_TRAVEL, categoryOf(app("com.example.trip.planner")))
        assertEquals(AppCategory.GAMES, categoryOf(app("com.example.puzzle.fun")))
        assertEquals(AppCategory.BOOKS, categoryOf(app("com.example.comicreader")))
        assertEquals(AppCategory.SECURITY, categoryOf(app("com.example.vpn")))
        assertEquals(AppCategory.CUSTOMIZATION, categoryOf(app("com.example.launcher")))
        assertEquals(AppCategory.HEALTH, categoryOf(app("com.example.fitness")))
    }

    @Test
    fun `an app with neither a declared category nor a known name is Other`() {
        assertEquals(AppCategory.OTHER, categoryOf(app("com.android.vending")))
        assertEquals(AppCategory.OTHER, categoryOf(app("org.example.zzz")))
    }

    @Test
    fun `smart does not look inside unrelated words`() {
        // "smartwatch" holds "mart", "facebook" holds "book": neither may place the app
        assertEquals(AppCategory.OTHER, categoryOf(app("com.example.smartwatch")))
        assertEquals(AppCategory.SOCIAL, categoryOf(app("com.facebook.katana")))
    }

    @Test
    fun `a declared category wins over the package name`() {
        // Given a game whose package name looks like a bank
        val game = app("com.example.bankheist", ApplicationInfo.CATEGORY_GAME)

        // Then the declared category is used
        assertEquals(AppCategory.GAMES, categoryOf(game))
    }

    @Test
    fun `a declared productivity yields to a clearer package name`() {
        // Android files banks, VPNs and readers under productivity
        assertEquals(AppCategory.FINANCE, categoryOf(app("com.example.bank", ApplicationInfo.CATEGORY_PRODUCTIVITY)))
        assertEquals(AppCategory.SECURITY, categoryOf(app("com.example.vpn", ApplicationInfo.CATEGORY_PRODUCTIVITY)))
        assertEquals(AppCategory.PRODUCTIVITY, categoryOf(app("com.example.zzz", ApplicationInfo.CATEGORY_PRODUCTIVITY)))
    }

    @Test
    fun `a stored category name that this version does not know is dropped`() {
        assertEquals(null, AppCategory.fromName("HOLOGRAMS"))
        assertEquals(AppCategory.GAMES, AppCategory.fromName("GAMES"))
    }
}
