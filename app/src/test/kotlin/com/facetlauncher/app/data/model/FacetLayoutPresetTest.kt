package com.facetlauncher.app.data.model

import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Test

class FacetLayoutPresetTest {

    private val newFacet = Facet(id = 3, name = "Work", position = 1)
    private val launcher = FacetNotifications(showInAppMenu = false, showMediaSkipButtons = false)

    private fun FacetLayoutPreset.arranged(facet: Facet) = applyTo(facet, launcher)

    @Test
    fun `Classic is what a new facet already looks like`() {
        assertEquals(newFacet, FacetLayoutPreset.CLASSIC.arranged(newFacet).copy(notifications = null))
    }

    @Test
    fun `switching back to Classic brings everything back`() {
        FacetLayoutPreset.entries.forEach { preset ->
            assertEquals(newFacet, FacetLayoutPreset.CLASSIC.arranged(preset.arranged(newFacet)).copy(notifications = null))
        }
    }

    @Test
    fun `Focus hides the dock, Glance also the apps, Blank slate everything`() {
        fun shown(preset: FacetLayoutPreset) = preset.arranged(newFacet).let { Triple(it.showWidgetStack, it.showAppList, it.showDock) }

        assertEquals(Triple(true, true, true), shown(FacetLayoutPreset.CLASSIC))
        assertEquals(Triple(true, true, false), shown(FacetLayoutPreset.FOCUS))
        assertEquals(Triple(true, false, false), shown(FacetLayoutPreset.GLANCE))
        assertEquals(Triple(false, false, false), shown(FacetLayoutPreset.BLANK))
    }

    @Test
    fun `no layout changes what the facet holds`() {
        val widget = ClockStackItem(id = 2, facetId = 3, position = 1, kind = ClockStackItemKind.WIDGET, appWidgetId = 9)
        val facet = newFacet.copy(listContentMode = ListContentMode.RECENTS, clockStack = listOf(nativeClockPage(3, 1), widget))

        FacetLayoutPreset.entries.forEach { preset ->
            val arranged = preset.arranged(facet)
            assertEquals(facet.clockStack, arranged.clockStack)
            assertEquals(ListContentMode.RECENTS, arranged.listContentMode)
        }
    }

    @Test
    fun `a facet reads as the layout it is arranged as, and none once changed by hand`() {
        FacetLayoutPreset.entries.forEach { assertEquals(it, FacetLayoutPreset.of(it.arranged(newFacet))) }
        assertNull(FacetLayoutPreset.of(newFacet.copy(appRowPosition = AppRowPosition.RIGHT)))
    }

    @Test
    fun `Centered centers the clock as the facet's own placement and the app names`() {
        val centered = FacetLayoutPreset.CENTERED.arranged(newFacet)

        assertEquals(true, centered.clockPlacementOwn)
        assertEquals(ClockAlignment.CENTER, centered.clockAlignment)
        assertEquals(AppRowPosition.CENTER, centered.appRowPosition)
    }

    @Test
    fun `Grid shows apps as a labelled grid`() {
        val grid = FacetLayoutPreset.GRID.arranged(newFacet)

        assertEquals(AppListLayout.GRID, grid.appListLayout)
        assertEquals(AppListGridDisplayMode.ICONS_AND_TEXT, grid.appListGridDisplayMode)
    }

    @Test
    fun `each layout sets badges and the player and leaves the other notification settings alone`() {
        fun set(preset: FacetLayoutPreset) = preset.arranged(newFacet).notifications!!
        fun summary(preset: FacetLayoutPreset) = set(preset).let { Triple(it.badgesEnabled, it.badgeStyle, it.showMediaPlayer) }

        assertEquals(Triple(true, NotificationBadgeStyle.DOT, true), summary(FacetLayoutPreset.CLASSIC))
        assertEquals(Triple(false, NotificationBadgeStyle.DOT, false), summary(FacetLayoutPreset.FOCUS))
        assertEquals(Triple(true, NotificationBadgeStyle.DOT, true), summary(FacetLayoutPreset.CENTERED))
        assertEquals(Triple(true, NotificationBadgeStyle.COUNT, true), summary(FacetLayoutPreset.GRID))
        assertEquals(Triple(false, NotificationBadgeStyle.DOT, true), summary(FacetLayoutPreset.GLANCE))
        assertEquals(Triple(false, NotificationBadgeStyle.DOT, false), summary(FacetLayoutPreset.BLANK))
        FacetLayoutPreset.entries.forEach {
            assertEquals(false, set(it).showInAppMenu)
            assertEquals(false, set(it).showMediaSkipButtons)
        }
    }

    @Test
    fun `changing notification settings by hand keeps the layout name`() {
        val grid = FacetLayoutPreset.GRID.arranged(newFacet)

        assertEquals(FacetLayoutPreset.GRID, FacetLayoutPreset.of(grid.copy(notifications = FacetNotifications(badgesEnabled = false))))
    }
}
