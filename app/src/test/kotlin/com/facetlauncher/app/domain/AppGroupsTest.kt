package com.facetlauncher.app.domain

import android.content.pm.ApplicationInfo
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.GroupSource
import com.facetlauncher.app.data.model.StarterGroup
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppGroupsTest {

    private fun app(packageName: String, systemCategory: Int = ApplicationInfo.CATEGORY_UNDEFINED) =
        AppInfo(packageName = packageName, activityName = ".Main", label = packageName, icon = null, systemCategory = systemCategory)

    private val starters = StarterGroup.entries.mapIndexed { i, s -> DrawerGroup(i + 1L, "", s, s.iconKey, s.categories) }
    private fun id(starter: StarterGroup) = starters.first { it.starter == starter }.id

    @Test
    fun `an app with no choice sits in the fallback group`() {
        assertEquals(id(StarterGroup.OTHER), groupOf("com.example.a", starters, emptyMap())?.id)
    }

    @Test
    fun `the fallback is the last group when Other is gone`() {
        val without = starters.filter { it.starter != StarterGroup.OTHER }
        assertEquals(without.last().id, fallbackGroup(without)?.id)
    }

    @Test
    fun `a choice in a deleted group falls back`() {
        val assignments = mapOf("com.example.a" to GroupAssignment(99L, GroupSource.USER))
        assertEquals(id(StarterGroup.OTHER), groupOf("com.example.a", starters, assignments)?.id)
    }

    @Test
    fun `new apps are placed in their smart group, else the fallback`() {
        val apps = listOf(app("com.whatsapp"), app("com.example.bank"), app("org.example.zzz"))

        val placed = placeNewApps(apps, starters, emptyMap())

        assertEquals(id(StarterGroup.SOCIAL), placed["com.whatsapp"])
        assertEquals(id(StarterGroup.FINANCE), placed["com.example.bank"])
        assertEquals(id(StarterGroup.OTHER), placed["org.example.zzz"])
    }

    @Test
    fun `an app that already has a choice is not placed again`() {
        val assignments = mapOf("com.whatsapp" to GroupAssignment(id(StarterGroup.SHOPPING), GroupSource.USER))

        assertEquals(emptyMap<String, Long>(), placeNewApps(listOf(app("com.whatsapp")), starters, assignments))
    }

    @Test
    fun `tabs list only groups that have apps in the groups own order`() {
        val apps = listOf(app("com.whatsapp"), app("org.example.zzz"))

        val tabs = groupTabs(apps, starters, mapOf("com.whatsapp" to GroupAssignment(id(StarterGroup.SOCIAL), GroupSource.SMART)))

        assertEquals(listOf(id(StarterGroup.SOCIAL), id(StarterGroup.OTHER)), tabs.map { it.id })
    }

    @Test
    fun `populate moves matching apps and counts the ones the user placed`() {
        // Given a bank the user put in Social and one smart grouping put in Other
        val apps = listOf(app("com.example.bank"), app("com.hdfc.bank"))
        val assignments = mapOf(
            "com.example.bank" to GroupAssignment(id(StarterGroup.SOCIAL), GroupSource.USER),
            "com.hdfc.bank" to GroupAssignment(id(StarterGroup.OTHER), GroupSource.SMART),
        )

        // When Finance is populated
        val plan = planPopulate(starters.filter { it.starter == StarterGroup.FINANCE }, apps, assignments, starters)

        // Then both move and one of them was the user's own choice
        assertEquals(setOf("com.example.bank", "com.hdfc.bank"), plan.moves.keys)
        assertEquals(1, plan.userPlacedMoves)
    }

    @Test
    fun `populate leaves apps already in the group and apps no group covers`() {
        val apps = listOf(app("com.example.bank"), app("org.example.zzz"))
        val assignments = mapOf("com.example.bank" to GroupAssignment(id(StarterGroup.FINANCE), GroupSource.USER))

        val plan = planPopulate(starters, apps, assignments, starters)

        assertEquals(emptyMap<String, Long>(), plan.moves)
    }

    @Test
    fun `a custom group is never a populate target`() {
        val custom = DrawerGroup(50L, "Kids", null, "heart", emptySet())

        assertEquals(false, custom.isSmart)
        assertEquals(null, smartGroupFor(AppCategory.GAMES, listOf(custom)))
    }

    @Test
    fun `the Other group is a smart group for apps nothing else claims`() {
        // Given a bank filed by the user in Utilities and an app of unknown kind in Social
        val other = starters.first { it.starter == StarterGroup.OTHER }
        val assignments = mapOf(
            "org.example.zzz" to GroupAssignment(id(StarterGroup.SOCIAL), GroupSource.USER),
            "com.example.bank" to GroupAssignment(id(StarterGroup.UTILITIES), GroupSource.USER),
        )

        // When regrouping Other
        val plan = planPopulate(listOf(other), listOf(app("org.example.zzz"), app("com.example.bank")), assignments, starters)

        // Then it is smart, and only the app of unknown kind moves into it
        assertEquals(true, other.isSmart)
        assertEquals(mapOf("org.example.zzz" to other.id), plan.moves)
        assertEquals(1, plan.userPlacedMoves)
    }

    @Test
    fun `a split off category moves to its own group and returns to its starter when that group goes`() {
        // Given a group made for Media, which takes the category from Entertainment
        val without = starters.map { if (it.starter == StarterGroup.ENTERTAINMENT) it.copy(categories = it.categories - AppCategory.MEDIA) else it }
        val media = DrawerGroup(50L, "Media", null, "music", setOf(AppCategory.MEDIA))

        // Then media apps belong there, and without it they are back in Entertainment rather than Other
        assertEquals(50L, smartGroupFor(AppCategory.MEDIA, without + media)?.id)
        assertEquals(id(StarterGroup.ENTERTAINMENT), smartGroupFor(AppCategory.MEDIA, without)?.id)
    }

    @Test
    fun `a category follows its fallbacks when its own group and starter are gone`() {
        val noFinance = starters.filterNot { it.starter == StarterGroup.FINANCE }
        val noEntertainment = starters.filterNot { it.starter == StarterGroup.ENTERTAINMENT }

        assertEquals(id(StarterGroup.PRODUCTIVITY), smartGroupFor(AppCategory.FINANCE, noFinance)?.id)
        assertEquals(id(StarterGroup.UTILITIES), smartGroupFor(AppCategory.PHOTOS, noEntertainment)?.id)
        assertEquals(null, smartGroupFor(AppCategory.GAMES, noEntertainment))
    }

    @Test
    fun `a starter stored before a category existed still takes it`() {
        val old = starters.map { it.copy(categories = it.categories - AppCategory.FOOD) }

        assertEquals(id(StarterGroup.SHOPPING), smartGroupFor(AppCategory.FOOD, old)?.id)
    }
}
