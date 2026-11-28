package com.facetlauncher.app.data.local

import com.facetlauncher.app.data.model.AppListColumnAlignment
import com.facetlauncher.app.data.model.AppListLayout
import com.facetlauncher.app.data.model.AppListVerticalAlignment
import com.facetlauncher.app.data.model.AppRowPosition
import com.facetlauncher.app.data.model.ClockAlignment
import com.facetlauncher.app.data.model.ClockTemplateId
import com.facetlauncher.app.data.model.DockDisplayMode
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.ListContentMode
import org.junit.Assert.assertEquals
import org.junit.Test

class FacetMappingTest {

    private fun fieldNames(type: Class<*>): Set<String> =
        type.declaredFields.filterNot { it.isSynthetic || java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet()

    @Test
    fun `every FacetEntity column has a Facet field`() {
        // Given the entity's columns and the model's fields
        // (the five hosted-widget columns are retired: that data lives in clock_stack_items, loaded as Facet.clockStack)
        val retiredWidgetColumns = setOf(
            "clockWidgetAppWidgetId", "clockWidgetWidthDp", "clockWidgetHeightDp",
            "landscapeClockWidgetWidthDp", "landscapeClockWidgetHeightDp",
        )
        // (the six notification columns are one group on Facet, round-tripped below)
        val notificationColumns = setOf(
            "notificationBadgesEnabled", "notificationBadgeStyle", "showNotificationsInAppMenu",
            "showMediaPlayer", "showMediaSkipButtons", "mediaPlayerGlass",
        )
        val entityColumns = fieldNames(FacetEntity::class.java) - "selectedCalendarIdsCsv" - retiredWidgetColumns - notificationColumns
        val facetFields = fieldNames(Facet::class.java) - "selectedCalendarIds" - "clockStack" - "notifications"

        // Then they match, so a column added to the entity can't be silently dropped by the mapper
        assertEquals(entityColumns, facetFields)
    }

    @Test
    fun `a facet with every group set round-trips through the entity unchanged`() {
        // Given a facet with non-default values across the clock placement, landscape, apps and dock groups
        val facet = Facet(
            id = 7,
            name = "Work",
            position = 2,
            clockPlacementOwn = true,
            clockAlignment = ClockAlignment.RIGHT,
            clockZoneHeightDp = 210f,
            landscapeClockAlignment = ClockAlignment.CENTER,
            landscapeClockZoneHeightDp = 300f,
            appRowPosition = AppRowPosition.CENTER,
            landscapeAppRowPosition = AppRowPosition.RIGHT,
            landscapeAppListVerticalAlignment = AppListVerticalAlignment.TOP,
            landscapeAppListColumnAlignment = AppListColumnAlignment.MIRRORED,
            listContentMode = ListContentMode.MOST_USED,
            appsToShowCount = 5,
            appListLayout = AppListLayout.GRID,
            dockDisplayMode = DockDisplayMode.TEXT,
            notifications = com.facetlauncher.app.data.model.FacetNotifications(
                badgesEnabled = false,
                badgeStyle = com.facetlauncher.app.data.model.NotificationBadgeStyle.COUNT,
                showInAppMenu = false,
                showMediaPlayer = true,
                showMediaSkipButtons = false,
                mediaPlayerGlass = com.facetlauncher.app.data.model.GlassStyle.FROST,
            ),
        )

        // When mapped to the Room row and back
        // (the stack lives in its own table, so it is passed back in as FacetRepository does)
        val result = facet.toEntity().toFacet(facet.clockStack)

        // Then nothing is lost
        assertEquals(facet, result)
    }
}
