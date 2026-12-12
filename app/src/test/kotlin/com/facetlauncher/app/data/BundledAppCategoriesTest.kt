package com.facetlauncher.app.data

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.domain.categoryOf
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BundledAppCategoriesTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun app(packageName: String, system: Int = ApplicationInfo.CATEGORY_UNDEFINED, bundled: AppCategory? = null) =
        AppInfo(packageName, ".Main", packageName, null, systemCategory = system, bundledCategory = bundled)

    @Test
    fun `every line of the shipped list names a known category and a package once`() {
        // Given the shipped asset
        val lines = context.assets.open("app_categories.tsv").bufferedReader().readLines().filterNot { it.startsWith("#") }

        // Then every line parses and no package repeats
        assertEquals(lines.size, parseBundledCategories(lines.asSequence()).size)
    }

    @Test
    fun `the shipped list knows apps that declare nothing`() {
        val bundled = loadBundledCategories(context)

        assertEquals(AppCategory.FOOD, bundled["in.swiggy.android"])
        assertEquals(AppCategory.BOOKS, bundled["com.amazon.kindle"])
        assertEquals(AppCategory.PRODUCTIVITY, bundled["us.zoom.videomeetings"])
        assertEquals(AppCategory.MAPS_TRAVEL, bundled["com.zoomcar"])
    }

    @Test
    fun `a declared category beats the list, which beats productivity and the name`() {
        assertEquals(AppCategory.SOCIAL, categoryOf(app("x.y", ApplicationInfo.CATEGORY_SOCIAL, AppCategory.FOOD)))
        assertEquals(AppCategory.FINANCE, categoryOf(app("x.y", ApplicationInfo.CATEGORY_PRODUCTIVITY, AppCategory.FINANCE)))
        assertEquals(AppCategory.FOOD, categoryOf(app("com.example.shop", bundled = AppCategory.FOOD)))
    }

    @Test
    fun `the name rules cover browsers readers and food`() {
        assertEquals(AppCategory.COMMUNICATION, categoryOf(app("com.brave.browser")))
        assertEquals(AppCategory.COMMUNICATION, categoryOf(app("com.android.chrome")))
        assertEquals(AppCategory.BOOKS, categoryOf(app("com.amazon.kindle")))
        assertEquals(AppCategory.FOOD, categoryOf(app("com.easydiner")))
        assertEquals(AppCategory.SHOPPING, categoryOf(app("com.milkbasket.app")))
        assertEquals(AppCategory.GAMES, categoryOf(app("com.example.basketball")))
    }
}
