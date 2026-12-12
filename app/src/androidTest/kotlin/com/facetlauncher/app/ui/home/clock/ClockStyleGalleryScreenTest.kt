package com.facetlauncher.app.ui.home.clock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import org.junit.Assert.assertNotEquals
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.domain.effectiveClockConfig
import com.facetlauncher.app.domain.UpdateClockConfigUseCase
import com.facetlauncher.app.data.model.ClockWidgetConfig
import com.facetlauncher.app.data.ClockStackRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.model.ClockTemplateId
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ClockStyleGalleryScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setContent(
        onBack: () -> Unit = {},
        initialTemplate: ClockTemplateId? = null,
        initialGlass: GlassStyle? = null,
    ): Pair<SettingsRepository, FacetRepository> {
        lateinit var settingsRepository: SettingsRepository
        lateinit var facetRepository: FacetRepository
        composeRule.setContent {
            val context = LocalContext.current
            val viewModel = remember {
                val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
                facetRepository = FacetRepository(database.facetDao(), database.clockStackItemDao())
                settingsRepository = SettingsRepository(
                    PreferenceDataStoreFactory.create(
                        produceFile = { File(context.cacheDir, "clock-style-gallery-test-${System.nanoTime()}.preferences_pb") },
                    ),
                )
                runBlocking { facetRepository.addFacet() } // seeds id 1L with its clock page
                val updateClockConfig = UpdateClockConfigUseCase(settingsRepository, facetRepository, ClockStackRepository(database, database.clockStackItemDao()))
                initialTemplate?.let { template -> runBlocking { updateClockConfig(1L) { it.copy(templateId = template) } } }
                initialGlass?.let { glass -> runBlocking { updateClockConfig(1L) { it.copy(glass = glass) } } }
                ClockStyleGalleryViewModel(SavedStateHandle(mapOf("facetId" to 1L)), settingsRepository, facetRepository, updateClockConfig)
            }
            FacetLauncherTheme {
                Box(modifier = Modifier.fillMaxSize().background(Backdrop)) {
                    ClockStyleGalleryRoute(onBack = onBack, viewModel = viewModel)
                }
            }
        }
        composeRule.waitForIdle()
        return settingsRepository to facetRepository
    }

    @Test
    fun templateCardsShowWhatIsBehindTheScreenWhileTheGapBesideThemStaysFilled() {
        // Given the gallery over a backdrop standing in for the wallpaper
        setContent()
        val card = composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.entries.first().name}").getUnclippedBoundsInRoot()
        val density = composeRule.density.density

        // When the screen is drawn
        val pixels = composeRule.onRoot().captureToImage().toPixelMap()
        val y = ((card.top + 10.dp).value * density).toInt()

        // Then the backdrop shows inside the card, below its border, and not in the side margin left of it
        assertEquals(Backdrop, pixels[((card.left + card.width / 2).value * density).toInt(), y])
        assertNotEquals(Backdrop, pixels[((card.left - 12.dp).value * density).toInt(), y])
    }

    @Test
    fun templatePreviewsSitOnTheClocksBackgroundPanelWhenItIsOn() {
        // Given a clock with a background
        setContent(initialGlass = GlassStyle.SOLID_DARK)

        // Then every card draws the panel, inset in the card by the card's own padding
        composeRule.onAllNodesWithTag("clock_glass_panel", useUnmergedTree = true).assertCountEquals(ClockTemplateId.entries.size)
        val first = ClockTemplateId.entries.first().name
        val card = composeRule.onNodeWithTag("clock_template_card_$first").getUnclippedBoundsInRoot()
        val panel = composeRule.onNode(
            hasTestTag("clock_glass_panel") and hasAnyAncestor(hasTestTag("clock_template_card_$first")),
            useUnmergedTree = true,
        ).getUnclippedBoundsInRoot()
        assertEquals(16f, (panel.left - card.left).value, 1f)
        assertTrue("panel $panel inside card $card", panel.right <= card.right && panel.bottom <= card.bottom)

        // And it is painted over the wallpaper, in the padding around the clock
        val density = composeRule.density.density
        val pixels = composeRule.onRoot().captureToImage().toPixelMap()
        assertNotEquals(Backdrop, pixels[((panel.left + 6.dp).value * density).toInt(), ((panel.top + 12.dp).value * density).toInt()])
    }

    @Test
    fun templatePreviewsHaveNoPanelWhileTheClockBackgroundIsOff() {
        // Given the default clock, with no background
        setContent()

        // Then no card draws a panel
        composeRule.onAllNodesWithTag("clock_glass_panel", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun aCardWithABackgroundPanelStillSelectsItsTemplate() {
        // Given a clock with a background
        val (settingsRepository, facetRepository) = setContent(initialGlass = GlassStyle.FROST)
        val card = composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.VERTICAL_STACK_BOLD_HOUR.name}")

        // When tapping in the middle of a card, where the panel is
        card.performScrollTo()
        card.performClick()

        // Then that template is stored
        composeRule.waitUntil(timeoutMillis = 3_000) {
            clockOf(settingsRepository, facetRepository).templateId == ClockTemplateId.VERTICAL_STACK_BOLD_HOUR
        }
    }

    /** The clock's settings in force for the one facet. */
    private fun clockOf(settingsRepository: SettingsRepository, facetRepository: FacetRepository): ClockWidgetConfig = runBlocking {
        effectiveClockConfig(facetRepository.observeFacets().first().single(), settingsRepository.settings.first())
    }

    @Test
    fun clockAccessoriesAreNoLongerAGalleryRowBecauseTheyLiveInTheClockSheet() {
        // Given the gallery
        setContent()

        // Then there is no Clock accessories row on it
        composeRule.onAllNodesWithTag("clock_accessories_row").assertCountEquals(0)
    }

    @Test
    fun headerStaysVisibleAfterScrollingThePageAndTheTemplateRow() {
        // Given the gallery, scrolled all the way down the page and along to the last template card
        setContent()
        composeRule.onNodeWithTag("clock_style_gallery_list").performScrollToNode(hasTestTag("reset_clock_position_row"))
        composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.entries.last().name}").performScrollTo()

        // Then the pinned header (title + back button) is still on screen, not scrolled away
        composeRule.onNodeWithText("Clock Style").assertIsDisplayed()
        composeRule.onNodeWithTag("back_button").assertIsDisplayed()
    }

    @Test
    fun templatesSitAtTheTopOfThePageInARowNoCardWiderThanThreeQuartersOfTheScreen() {
        // Given the gallery
        setContent()
        val screenWidth = composeRule.onRoot().getUnclippedBoundsInRoot().width

        // Then the template row comes before the clock controls, and every card it holds fits within 60% of the screen
        val rowBottom = composeRule.onNodeWithTag("clock_template_row").getUnclippedBoundsInRoot().bottom
        val controlsTop = composeRule.onNodeWithTag("clock_glass_row").getUnclippedBoundsInRoot().top
        assertTrue("templates above the controls: $rowBottom vs $controlsTop", rowBottom <= controlsTop)
        ClockTemplateId.entries.forEach { id ->
            composeRule.onNodeWithTag("clock_template_card_${id.name}").performScrollTo()
            val width = composeRule.onNodeWithTag("clock_template_card_${id.name}").getUnclippedBoundsInRoot().width
            assertTrue("${id.name} is ${width} wide on a $screenWidth screen", width <= screenWidth * 0.6f + 1.dp)
        }
    }

    @Test
    fun openingTheGalleryScrollsTheTemplateRowToTheAppliedStyleAndCentresIt() {
        // Given a clock whose applied style is a card in the middle of the row, well off screen to the right
        val applied = ClockTemplateId.entries[ClockTemplateId.entries.size / 2]
        setContent(initialTemplate = applied)
        composeRule.waitForIdle()

        // Then that card is on screen without any scrolling, and sits near the middle
        val card = composeRule.onNodeWithTag("clock_template_card_${applied.name}")
        card.assertIsDisplayed()
        val screenWidth = composeRule.onRoot().getUnclippedBoundsInRoot().width
        val bounds = card.getUnclippedBoundsInRoot()
        val centre = (bounds.left + bounds.right) / 2
        assertTrue("card centre $centre on a $screenWidth screen", kotlin.math.abs((centre - screenWidth / 2).value) < screenWidth.value * 0.2f)
    }

    @Test
    fun theFirstStyleIsNotScrolledAwayFromWhenItIsApplied() {
        // Given the default style, the first card
        setContent()

        // Then the row starts at its beginning and that card is on screen
        composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.entries.first().name}").assertIsDisplayed()
    }

    @Test
    fun everyTemplateCardIsTheSameSize() {
        // Given the gallery
        setContent()

        // Then the cards, whose previews differ in size, all measure the same
        val sizes = ClockTemplateId.entries.map { id ->
            composeRule.onNodeWithTag("clock_template_card_${id.name}").performScrollTo()
            composeRule.onNodeWithTag("clock_template_card_${id.name}").getUnclippedBoundsInRoot().let { it.width to it.height }
        }
        assertTrue("card sizes: $sizes", sizes.all { kotlin.math.abs((it.first - sizes.first().first).value) < 1f && kotlin.math.abs((it.second - sizes.first().second).value) < 1f })
    }

    @Test
    fun tappingATemplateCardPersistsItAsTheChosenTemplate() {
        // Given the gallery, Light stack applied by default — scrolled into view since the sections
        // above it can push the template list lower than the initially-composed viewport on some screen sizes.
        val (settingsRepository, facetRepository) = setContent()
        composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.LIGHT_STACK.name}").performScrollTo()
        composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.LIGHT_STACK.name}").assertExists()

        // When tapping a different template's card
        composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.VERTICAL_STACK_BOLD_HOUR.name}").performScrollTo()
        composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.VERTICAL_STACK_BOLD_HOUR.name}").performClick()

        // Then it's stored on the clock as the new choice
        composeRule.waitUntil(timeoutMillis = 3_000) {
            clockOf(settingsRepository, facetRepository).templateId == ClockTemplateId.VERTICAL_STACK_BOLD_HOUR
        }
    }

    @Test
    fun accentColorRowIsAlwaysVisibleRegardlessOfTheSelectedTemplate() {
        // Given the gallery, Light stack applied by default — no accent element in its own design,
        // but the row still shows (rather than requiring a scroll-down-and-back-up to a
        // template that has one before it's reachable at all — see chat history)
        val (settingsRepository, facetRepository) = setContent()
        composeRule.onNodeWithTag("clock_style_gallery_list")
            .performScrollToNode(hasTestTag("clock_accent_color_row"))
        composeRule.onNodeWithTag("clock_accent_color_row").assertExists()

        // When switching to Accent Field, which does have one
        composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.ACCENT_FIELD.name}").performScrollTo()
        composeRule.onNodeWithTag("clock_template_card_${ClockTemplateId.ACCENT_FIELD.name}").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            clockOf(settingsRepository, facetRepository).templateId == ClockTemplateId.ACCENT_FIELD
        }

        // Then the Accent color row is still there, unchanged
        composeRule.onNodeWithTag("clock_style_gallery_list")
            .performScrollToNode(hasTestTag("clock_accent_color_row"))
        composeRule.onNodeWithTag("clock_accent_color_row").assertExists()
    }

    @Test
    fun toggling24HourTimePersistsAndDisablesTheMeridiemToggle() {
        // Given the gallery, 24-hour time off by default
        val (settingsRepository, facetRepository) = setContent()
        composeRule.onNodeWithTag("clock_use_24_hour_time_toggle").assertIsOff()
        composeRule.onNodeWithTag("clock_show_meridiem_toggle").assertIsOff()

        // When turning 24-hour time on
        composeRule.onNodeWithTag("clock_use_24_hour_time_toggle").performClick()

        // Then it persists, and the meridiem toggle becomes disabled (24-hour time has no AM/PM)
        composeRule.waitUntil(timeoutMillis = 3_000) {
            clockOf(settingsRepository, facetRepository).use24HourTime
        }
        composeRule.onNodeWithTag("clock_show_meridiem_toggle").assertIsNotEnabled()
    }

    @Test
    fun togglingShowMeridiemPersists() {
        // Given the gallery, meridiem off by default
        val (settingsRepository, facetRepository) = setContent()

        // When scrolling to it and turning it on
        composeRule.onNodeWithTag("clock_style_gallery_list").performScrollToNode(hasTestTag("clock_show_meridiem_toggle"))
        composeRule.onNodeWithTag("clock_show_meridiem_toggle").performClick()

        // Then it persists
        composeRule.waitUntil(timeoutMillis = 3_000) {
            clockOf(settingsRepository, facetRepository).showMeridiem
        }
        composeRule.onNodeWithTag("clock_show_meridiem_toggle").assertIsOn()
    }

    // calendarPreviewMovesLiveWhenClockAlignmentChanges moved to AppearanceSettingsScreenTest —
    // the calendar preview itself lives there now (see chat history).

    @Test
    fun theGalleryHasNoAlignmentRow() {
        // Given the gallery
        setContent()

        // Then clock alignment is not set here: it is the facet's own and set from Home
        composeRule.onNodeWithTag("clock_alignment_row").assertDoesNotExist()
    }

    @Test
    fun theGalleryHasNoInheritOverrideSwitch() {
        // Given the gallery, which edits the clock's own settings
        setContent()
        composeRule.onNodeWithTag("clock_style_gallery_list").performScrollToNode(hasTestTag("clock_date_style_row"))

        // Then there is no switch to inherit the launcher's style, and the controls are live
        composeRule.onNodeWithTag("clock_style_override_row").assertDoesNotExist()
        composeRule.onNodeWithTag("clock_style_inherit_row").assertDoesNotExist()
        composeRule.onNodeWithTag("clock_date_style_row").assertIsEnabled()
    }

    @Test
    fun resetClockPositionGivesAFacetsOwnPlacementBackToTheLauncherFallback() {
        // Given a facet that owns a dragged placement (it does not need to override the clock style)
        val (_, facetRepository) = setContent()
        runBlocking {
            val id = facetRepository.observeFacets().first().single().id
            facetRepository.setClockPlacement(id, com.facetlauncher.app.data.model.ClockAlignment.RIGHT, 180f, com.facetlauncher.app.data.model.LandscapeOverrides())
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runBlocking { facetRepository.observeFacets().first().single().clockPlacementOwn }
        }

        // When "Reset clock position" is tapped
        composeRule.onNodeWithTag("clock_style_gallery_list")
            .performScrollToNode(hasTestTag("reset_clock_position_row"))
        composeRule.onNodeWithTag("reset_clock_position_row").performClick()
        composeRule.waitForIdle()

        // Then the facet stops owning its placement and its own values are cleared
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runBlocking { !facetRepository.observeFacets().first().single().clockPlacementOwn }
        }
        val facet = runBlocking { facetRepository.observeFacets().first().single() }
        assertEquals(com.facetlauncher.app.data.model.ClockAlignment.LEFT, facet.clockAlignment)
        assertEquals(null, facet.clockZoneHeightDp)
    }

    private companion object {
        val Backdrop = Color(0xFFFF00FF)
    }
}
