package com.facetlauncher.app.ui.home

import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.ListContentMode
import com.facetlauncher.app.domain.GridCell
import com.facetlauncher.app.domain.SavedGridCells
import com.facetlauncher.app.domain.minSizeDp
import com.facetlauncher.app.domain.defaultSizeDp
import com.facetlauncher.app.data.nativeItem
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.data.widgetItem
import com.facetlauncher.app.data.clockItem
import com.facetlauncher.app.data.clockItemWith
import com.facetlauncher.app.data.model.ClockWidgetConfig
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.model.AppListGridColumns
import com.facetlauncher.app.data.model.AppListGridDisplayMode
import com.facetlauncher.app.data.model.AppListLayout
import com.facetlauncher.app.data.model.AppListShrinkToFit
import com.facetlauncher.app.data.model.AppListVerticalAlignment
import com.facetlauncher.app.data.model.AppRowPosition
import com.facetlauncher.app.data.model.ClockAlignment
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.FacetNotifications
import com.facetlauncher.app.data.model.NotificationBadgeStyle
import com.facetlauncher.app.data.model.LandscapeOverrides
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.MediaPlayerState
import com.facetlauncher.app.domain.resolveFacetStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScreenStateBuilderTest {

    private val settings = LauncherSettings(
        activeFacetId = 1L,
        clockAlignment = ClockAlignment.RIGHT,
        clockZoneHeightDp = 300f,
        appRowPosition = AppRowPosition.CENTER,
        appListVerticalAlignment = AppListVerticalAlignment.TOP,
        showMediaSkipButtons = false,
        landscape = LandscapeOverrides(appRowPosition = AppRowPosition.RIGHT),
    )

    private val content = HomeScreenContent(listItems = emptyList(), dockItems = emptyList(), calendarEvents = emptyList())

    private fun build(facet: Facet?, landscape: Boolean, widgetSizing: HomeWidgetSizing = HomeWidgetSizing()) =
        resolveFacetStyle(facet, settings).toHomeScreenState(landscape, settings, content, widgetSizing)

    @Test
    fun `the state has the same placement as Home resolves for each orientation and kind of facet`() {
        // Given facets that inherit, override the clock, and have never dragged the divider
        val facets = listOf(
            null,
            Facet(id = 1L, name = "Inherits", position = 0),
            Facet(id = 1L, name = "Overrides", position = 0, clockPlacementOwn = true, clockAlignment = ClockAlignment.LEFT, clockZoneHeightDp = 120f),
            Facet(id = 1L, name = "Never dragged", position = 0, clockPlacementOwn = true, clockZoneHeightDp = null),
            Facet(id = 1L, name = "Own landscape", position = 0, landscapeAppRowPosition = AppRowPosition.LEFT),
        )

        for (facet in facets) {
            val home = HomeUiState(settings = settings, facets = listOfNotNull(facet))
            for (mode in HomeLayoutMode.entries) {
                // When the shared builder makes the state for that orientation
                val state = build(facet, landscape = mode == HomeLayoutMode.LANDSCAPE)

                // Then the clock and list are where the live Home puts them
                assertEquals(home.clockPlacement(mode), state.clock.placement)
                assertEquals(home.listAlignment(mode), state.list.alignment)
            }
        }
    }

    @Test
    fun `saved grid cells reach Home only for a Favorites list`() {
        // Given saved cells and a facet in Favorites mode, and one showing Recents
        val cells = SavedGridCells(portrait = mapOf("a" to GridCell(1, 2)))
        val withCells = content.copy(listCells = cells)
        val favorites = Facet(id = 1L, name = "Favorites", position = 0, listContentMode = ListContentMode.FAVORITES)
        val recents = Facet(id = 1L, name = "Recents", position = 0, listContentMode = ListContentMode.RECENTS)

        // Then Favorites keeps them, and Recents has none (it has no order of its own to move)
        assertEquals(cells, resolveFacetStyle(favorites, settings).toHomeScreenState(false, settings, withCells).list.gridCells)
        assertEquals(SavedGridCells(), resolveFacetStyle(recents, settings).toHomeScreenState(false, settings, withCells).list.gridCells)
    }

    @Test
    fun `shrink list to fit reaches the list only when it is on`() {
        // Given a facet that shrinks its list and one that doesn't
        val shrinks = Facet(id = 1L, name = "Shrinks", position = 0, appListShrinkToFit = AppListShrinkToFit.ON)
        val scrolls = Facet(id = 1L, name = "Scrolls", position = 0, appListShrinkToFit = AppListShrinkToFit.OFF)

        // Then only the first asks Home to compact
        assertTrue(build(shrinks, landscape = false).list.shrinkToFit)
        assertFalse(build(scrolls, landscape = false).list.shrinkToFit)
        assertFalse(build(null, landscape = false).list.shrinkToFit)
    }

    @Test
    fun `folder sheets follow Home's layout, a grid with Home's columns and display only when Home is a grid`() {
        // Given a facet with a five-column grid showing icons and text, and one with a list
        val grid = Facet(
            id = 1L, name = "Grid", position = 0, appListLayout = AppListLayout.GRID,
            appListGridColumns = AppListGridColumns.FIVE, appListGridDisplayMode = AppListGridDisplayMode.ICONS_AND_TEXT,
        )
        val list = Facet(id = 1L, name = "List", position = 0, appListLayout = AppListLayout.SINGLE_COLUMN)

        // When Home's state is built for each
        val gridLook = build(grid, landscape = false).list.look
        val listLook = build(list, landscape = false).list.look

        // Then the grid's folders open as that grid, and the list's as a list
        assertEquals(DrawerPresentation.GRID, gridLook.drawerPresentation)
        assertEquals(5, gridLook.folderGridColumns)
        assertEquals(AppListGridDisplayMode.ICONS_AND_TEXT, gridLook.folderGridDisplayMode)
        assertEquals(DrawerPresentation.LIST, listLook.drawerPresentation)
    }

    @Test
    fun `the clock look and list look come from the resolved style`() {
        val facet = Facet(id = 1L, name = "Own", position = 0, clockStack = listOf(clockItemWith(ClockWidgetConfig(use24HourTime = true))), dockDisplayMode = com.facetlauncher.app.data.model.DockDisplayMode.TEXT)

        val state = build(facet, landscape = false)
        val home = HomeUiState(settings = settings, facets = listOf(facet))

        assertEquals(home.effectiveUse24HourTime, state.clock.use24HourTime)
        assertEquals(home.clockTemplateId, state.clock.templateId)
        assertEquals(home.activeDockDisplayMode, state.dock.displayMode)
        assertEquals(home.activeAppListLayout, state.list.layout)
        assertEquals(home.activeAppRowPresentation, state.list.rowPresentation)
    }

    @Test
    fun `a facet with a hosted widget gets its saved size, then the provider default`() {
        val saved = Facet(id = 1L, name = "A", position = 0, clockStack = listOf(widgetItem(41, id = 1L, widthDp = 160, heightDp = 90)))
        val unsized = Facet(id = 1L, name = "B", position = 0, clockStack = listOf(widgetItem(42, id = 2L)))
        val sizing = HomeWidgetSizing(defaultSizeDp = { 250 to 110 }, resizeFloorDp = { 60 to 60 })

        val savedWidget = build(saved, landscape = false, widgetSizing = sizing).widget
        val unsizedWidget = build(unsized, landscape = false, widgetSizing = sizing).widget

        assertEquals(HomeClockWidgetState(1L, 41, 160.dp, 90.dp, 60.dp, 60.dp), savedWidget)
        assertEquals(HomeClockWidgetState(2L, 42, 250.dp, 110.dp, 60.dp, 60.dp), unsizedWidget)
    }

    @Test
    fun `an orphaned widget is flagged and keeps a placeholder size when it was never resized`() {
        // Given a widget whose provider is gone, one with a saved size and one without
        val sized = Facet(id = 1L, name = "A", position = 0, clockStack = listOf(widgetItem(41, id = 1L, widthDp = 160, heightDp = 90)))
        val unsized = Facet(id = 1L, name = "B", position = 0, clockStack = listOf(widgetItem(42, id = 2L)))
        val sizing = HomeWidgetSizing(isOrphaned = { true })

        // When Home's state is built
        val sizedWidget = build(sized, landscape = false, widgetSizing = sizing).widget
        val unsizedWidget = build(unsized, landscape = false, widgetSizing = sizing).widget

        // Then both are orphaned, the saved size is kept and the other gets a placeholder size
        assertEquals(true, sizedWidget?.isOrphaned)
        assertEquals(160.dp, sizedWidget?.widthDp)
        assertEquals(true, unsizedWidget?.isOrphaned)
        assertNotNull(unsizedWidget?.widthDp)
    }

    @Test
    fun `a widget size in landscape is its own where saved, else the portrait one`() {
        val facet = Facet(
            id = 1L, name = "A", position = 0,
            clockStack = listOf(widgetItem(41, widthDp = 160, heightDp = 90, landscapeWidthDp = 400, landscapeHeightDp = 300)),
        )

        assertEquals(160.dp, build(facet, landscape = false).widget?.widthDp)
        assertEquals(400.dp, build(facet, landscape = true).widget?.widthDp)
    }

    @Test
    fun `a widget page shows its own alignment and the clock page the facet's`() {
        // Given a facet whose clock page is left-aligned and whose widget page is centred in portrait and right in landscape
        val widget = widgetItem(41, id = 11L, position = 1).copy(alignment = ClockAlignment.CENTER, landscapeAlignment = ClockAlignment.RIGHT)
        val facet = Facet(id = 1L, name = "A", position = 0, clockPlacementOwn = true, clockAlignment = ClockAlignment.LEFT, clockStack = listOf(clockItem(id = 10L, position = 0), widget))
        val style = resolveFacetStyle(facet, settings)

        // When building each page, in each orientation
        fun alignmentOf(pageId: Long, landscape: Boolean) =
            style.toHomeScreenState(landscape, settings, content, live = HomeLiveState(visibleClockItemId = pageId)).clock.placement.alignment

        // Then the clock page uses the facet's, and the widget page its own
        assertEquals(ClockAlignment.LEFT, alignmentOf(10L, landscape = false))
        assertEquals(ClockAlignment.CENTER, alignmentOf(11L, landscape = false))
        assertEquals(ClockAlignment.RIGHT, alignmentOf(11L, landscape = true))
    }

    @Test
    fun `the clock page shows its saved box width for each orientation and a widget page has none`() {
        // Given a clock page with a box in both orientations, then a widget page
        val clock = clockItem(id = 10L, position = 0).copy(widthDp = 200, heightDp = 80, landscapeWidthDp = 320, landscapeHeightDp = 130)
        val facet = Facet(id = 1L, name = "A", position = 0, clockStack = listOf(clock, widgetItem(41, id = 11L, position = 1)))
        val style = resolveFacetStyle(facet, settings)

        // When building each page, in each orientation
        fun boxOf(pageId: Long, landscape: Boolean) =
            style.toHomeScreenState(landscape, settings, content, live = HomeLiveState(visibleClockItemId = pageId)).clock.boxWidthDp

        // Then the clock page carries its width and the widget page none (it sizes itself)
        assertEquals(200, boxOf(10L, landscape = false))
        assertEquals(320, boxOf(10L, landscape = true))
        assertNull(boxOf(11L, landscape = false))
    }

    @Test
    fun `a clock page that was never resized has no box`() {
        val facet = Facet(id = 1L, name = "A", position = 0, clockStack = listOf(clockItem(position = 0)))

        assertNull(build(facet, landscape = false).clock.boxWidthDp)
    }

    @Test
    fun `a widget page with no alignment of its own uses the facet's`() {
        val facet = Facet(id = 1L, name = "A", position = 0, clockPlacementOwn = true, clockAlignment = ClockAlignment.CENTER, clockStack = listOf(widgetItem(41, id = 11L)))

        val state = resolveFacetStyle(facet, settings).toHomeScreenState(false, settings, content)

        assertEquals(ClockAlignment.CENTER, state.clock.placement.alignment)
    }

    @Test
    fun `a stack whose first page is the clock builds the native clock`() {
        val facet = Facet(id = 1L, name = "A", position = 0, clockStack = listOf(clockItem(position = 0), widgetItem(41, position = 1)))

        assertNull(build(facet, landscape = false).widget)
    }

    @Test
    fun `the visible page decides whether the clock or a widget is built`() {
        // Given a clock page followed by a widget page
        val facet = Facet(id = 1L, name = "A", position = 0, clockStack = listOf(clockItem(id = 10L, position = 0), widgetItem(41, id = 11L, position = 1)))
        val style = resolveFacetStyle(facet, settings)

        // When building with each page visible
        val onClock = style.toHomeScreenState(false, settings, content, live = HomeLiveState(visibleClockItemId = 10L))
        val onWidget = style.toHomeScreenState(false, settings, content, live = HomeLiveState(visibleClockItemId = 11L))

        // Then the clock page has no widget and the widget page has its own, and both know the stack
        assertNull(onClock.widget)
        assertEquals(41, onWidget.widget?.appWidgetId)
        assertEquals(10L, onClock.clockStack.visibleItemId)
        assertEquals(11L, onWidget.clockStack.visibleItemId)
        assertEquals(0, onClock.clockStack.pageIndex)
        assertEquals(1, onWidget.clockStack.pageIndex)
        assertEquals(2, onWidget.clockStack.pageCount)
    }

    @Test
    fun `the pages beside the visible one are built for the swipe`() {
        // Given a clock, a widget with its own alignment, and a second widget
        val facet = Facet(
            id = 1L, name = "A", position = 0,
            clockStack = listOf(
                clockItem(id = 10L, position = 0),
                widgetItem(41, id = 11L, position = 1, widthDp = 200, heightDp = 100).copy(alignment = ClockAlignment.RIGHT),
                widgetItem(42, id = 12L, position = 2),
            ),
        )
        val style = resolveFacetStyle(facet, settings)

        // When the middle page is visible
        val stack = style.toHomeScreenState(false, settings, content, live = HomeLiveState(visibleClockItemId = 11L)).clockStack

        // Then the clock is before it and the other widget after, each with its own widget state
        assertEquals(10L, stack.previous?.itemId)
        assertNull(stack.previous?.widget)
        assertEquals(12L, stack.next?.itemId)
        assertEquals(42, stack.next?.widget?.appWidgetId)

        // And at the ends there is nothing beyond
        val first = style.toHomeScreenState(false, settings, content, live = HomeLiveState(visibleClockItemId = 10L)).clockStack
        assertNull(first.previous)
        assertEquals(11L, first.next?.itemId)
        assertEquals(ClockAlignment.RIGHT, first.next?.alignment)
    }

    @Test
    fun `a page that is no longer in the stack falls back to the first`() {
        val facet = Facet(id = 1L, name = "A", position = 0, clockStack = listOf(clockItem(id = 10L, position = 0), widgetItem(41, id = 11L, position = 1)))

        val state = resolveFacetStyle(facet, settings).toHomeScreenState(false, settings, content, live = HomeLiveState(visibleClockItemId = 99L))

        assertEquals(0, state.clockStack.pageIndex)
        assertNull(state.widget)
    }

    @Test
    fun `without pro the state has only the first clock page`() {
        // Given a clock and a widget, with the widget page remembered as visible
        val facet = Facet(id = 1L, name = "A", position = 0, clockStack = listOf(clockItem(id = 10L, position = 0), widgetItem(41, id = 11L, position = 1)))
        val style = resolveFacetStyle(facet, settings)

        // When building for a user without Pro
        val state = style.toHomeScreenState(false, settings, content, live = HomeLiveState(visibleClockItemId = 11L, isPro = false))

        // Then there is one page, the clock, and no widget
        assertEquals(listOf(1, 0, true), state.clockStack.let { listOf(it.pageCount, it.pageIndex, it.hasClock) })
        assertNull(state.clockStack.next)
        assertNull(state.widget)
    }

    @Test
    fun `an empty stack builds a blank clock area`() {
        val facet = Facet(id = 1L, name = "A", position = 0, clockStack = emptyList())

        val state = build(facet, landscape = false)

        assertEquals(true, state.clockStack.isBlank)
        assertNull(state.widget)
    }

    @Test
    fun `a facet without a hosted widget builds the native clock`() {
        assertNull(build(Facet(id = 1L, name = "A", position = 0), landscape = false).widget)
    }

    @Test
    fun `the live-only parts default to a quiet Home`() {
        val state = build(null, landscape = false)

        assertEquals(HomeMenuMode.NONE, state.clock.adjustMode)
        assertNull(state.clock.placementFacetId)
        assertNull(state.media.player)
        assertEquals(false, state.media.showSkipButtons)
    }

    @Test
    fun `a media player in the content reaches the state of a facet that shows it, and no other`() {
        val player = MediaPlayerState("pkg", "Song", "Artist", null, false, 0L, 1000L, 0L, 1f, true, true)
        fun state(show: Boolean) = Facet(id = 1L, name = "A", position = 0, notifications = FacetNotifications(showMediaPlayer = show)).let {
            resolveFacetStyle(it, settings).toHomeScreenState(false, settings, content.copy(mediaPlayer = player))
        }

        assertEquals(player, state(show = true).media.player)
        assertNull(state(show = false).media.player)
        // A Now playing widget doesn't depend on the media row's switch
        assertEquals(player, state(show = false).nativeWidgets.media.player)
        // nor on any other of the row's settings
        assertEquals(state(show = true).nativeWidgets.media, state(show = false).nativeWidgets.media)
    }

    @Test
    fun `badges follow the facet's own switch and style`() {
        val counts = content.copy(badgeCounts = mapOf("pkg" to 3))
        fun look(notifications: FacetNotifications) = Facet(id = 1L, name = "A", position = 0, notifications = notifications).let {
            resolveFacetStyle(it, settings).toHomeScreenState(false, settings, counts).list.look
        }

        assertEquals(mapOf("pkg" to 3), look(FacetNotifications(badgeStyle = NotificationBadgeStyle.COUNT)).badgeCounts)
        assertEquals(NotificationBadgeStyle.COUNT, look(FacetNotifications(badgeStyle = NotificationBadgeStyle.COUNT)).badgeStyle)
        assertTrue(look(FacetNotifications(badgesEnabled = false)).badgeCounts.isEmpty())
    }

    @Test
    fun `each page is sized by its own widget, not the visible one`() {
        // Given a clock and two widgets whose providers declare different sizes, with the clock visible
        val facet = Facet(
            id = 1L, name = "A", position = 0,
            clockStack = listOf(clockItem(id = 10L, position = 0), widgetItem(41, id = 11L, position = 1), widgetItem(42, id = 12L, position = 2)),
        )
        val sizing = HomeWidgetSizing(
            defaultSizeDp = { mapOf(41 to (250 to 110), 42 to (300 to 200))[it] },
            resizeFloorDp = { 60 to 60 },
            isOrphaned = { it == 42 },
        )

        // When Home's state is built around the middle page
        val stack = resolveFacetStyle(facet, settings)
            .toHomeScreenState(false, settings, content, widgetSizing = sizing, live = HomeLiveState(visibleClockItemId = 11L))
            .clockStack

        // Then the widget after it has its own size and orphan flag, ready before it slides in
        assertEquals(300.dp, stack.next?.widget?.widthDp)
        assertEquals(200.dp, stack.next?.widget?.heightDp)
        assertEquals(true, stack.next?.widget?.isOrphaned)
    }

    @Test
    fun `a native widget page gets its saved size, else its default, with the floor of its smallest layout`() {
        // Given one resized agenda page and one weather page that never was
        val saved = Facet(id = 1L, name = "A", position = 0, clockStack = listOf(nativeItem(NativeWidgetType.AGENDA, id = 7L, widthDp = 300, heightDp = 200)))
        val unsized = Facet(id = 1L, name = "B", position = 0, clockStack = listOf(nativeItem(NativeWidgetType.WEATHER, id = 8L)))

        // When Home's state is built
        val savedWidget = build(saved, landscape = false).widget
        val unsizedWidget = build(unsized, landscape = false).widget

        // Then the saved size wins, the unsized takes the type's default, and both carry the type, a negative id and the type's floor
        assertEquals(NativeWidgetType.AGENDA, savedWidget?.nativeType)
        assertEquals(300.dp, savedWidget?.widthDp)
        assertEquals(NativeWidgetType.WEATHER.defaultSizeDp().first.dp, unsizedWidget?.widthDp)
        assertEquals(NativeWidgetType.WEATHER.minSizeDp().first.dp, unsizedWidget?.minWidthDp)
        assertEquals(true, (savedWidget?.appWidgetId ?: 0) < 0)
        assertEquals(false, savedWidget?.isOrphaned)
    }

    @Test
    fun `a native widget page keeps its own alignment like a hosted one`() {
        val page = nativeItem(NativeWidgetType.NOW_PLAYING, id = 9L).copy(alignment = ClockAlignment.CENTER)
        val facet = Facet(id = 1L, name = "A", position = 0, clockPlacementOwn = true, clockAlignment = ClockAlignment.LEFT, clockStack = listOf(page))

        assertEquals(ClockAlignment.CENTER, build(facet, landscape = false).clock.placement.alignment)
    }

    @Test
    fun `the widgets Facet draws itself read the forecast with its units and Home's calendar and media`() {
        // Given content with a forecast
        val withWeather = content.copy(weather = previewWeather())

        // When Home's state is built
        val state = resolveFacetStyle(null, settings).toHomeScreenState(false, settings, withWeather)

        // Then the native widgets hold the full forecast, the same calendar Home holds, and the track without the media row's settings
        assertEquals(withWeather.weather, state.nativeWidgets.weather.weather)
        assertEquals(state.calendar, state.nativeWidgets.calendar)
        assertEquals(HomeMediaState(player = withWeather.mediaPlayer), state.nativeWidgets.media)
    }

    @Test
    fun `a running weather refresh reaches the widgets Facet draws itself`() {
        // Given content with no forecast yet and a refresh running, then the same with none running
        val refreshing = content.copy(weatherRefreshing = true)

        // When Home's state is built
        val running = resolveFacetStyle(null, settings).toHomeScreenState(false, settings, refreshing)
        val idle = resolveFacetStyle(null, settings).toHomeScreenState(false, settings, content)

        // Then the widgets' weather says it is refreshing only while it is
        assertEquals(true, running.nativeWidgets.weather.isRefreshing)
        assertEquals(false, idle.nativeWidgets.weather.isRefreshing)
    }

    @Test
    fun `parts a facet hides are left out of Home, and shown ones are not`() {
        // Given content in every part
        val item = PlacedItem.FolderItem(Folder(1L, "Games", emptyList()))
        val full = content.copy(listItems = listOf(item), dockItems = listOf(item))
        val shown = Facet(id = 1L, name = "Shown", position = 0)
        val hidden = shown.copy(showWidgetStack = false, showAppList = false, showDock = false)
        fun state(facet: Facet) = resolveFacetStyle(facet, settings).toHomeScreenState(false, settings, full)

        // Then a hidden facet draws none of them and keeps the rest of the facet as it was
        assertEquals(0, state(hidden).list.items.size)
        assertEquals(0, state(hidden).dock.items.size)
        assertTrue(state(hidden).clockStack.isBlank)
        assertEquals(1, state(shown).list.items.size)
        assertEquals(1, state(shown).dock.items.size)
        assertFalse(state(shown).clockStack.isBlank)
    }

    @Test
    fun `the widgets' time format follows the facet's clock and changes with it`() {
        // Given a facet whose clock is set to 24-hour time, and one left at 12-hour
        val on = Facet(id = 1L, name = "24", position = 0, clockStack = listOf(clockItemWith(ClockWidgetConfig(use24HourTime = true))))
        val off = on.copy(name = "12", clockStack = listOf(clockItemWith(ClockWidgetConfig(use24HourTime = false))))

        // When Home's state is built for each in turn, as a facet switch or a settings change does
        val states = listOf(on, off, on).map { build(it, landscape = false) }

        // Then the Agenda and Weather widgets are told the same as the clock every time
        assertEquals(listOf(true, false, true), states.map { it.nativeWidgets.calendar.use24HourTime })
        assertEquals(listOf(true, false, true), states.map { it.nativeWidgets.weather.use24HourTime })
    }
}
