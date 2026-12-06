package com.facetlauncher.app.ui.settings

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.facetlauncher.app.data.model.OtherScreenPrompt
import com.facetlauncher.app.data.model.OtherScreenPromptKind
import com.facetlauncher.app.data.model.ScreenSize
import com.facetlauncher.app.data.model.UnsplashCredit
import kotlinx.collections.immutable.persistentListOf
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class WallpaperScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class Calls {
        var setSystem = 0
        var accepted = 0
        var chose = 0
        var screenshot = 0
        var takeScreenshot = 0
        var declined = 0
        var removed = 0
        var cancelled = 0
        var cancelledPreview = 0
        var positioned = 0
        var confirmedRect: RectF? = null
        var confirmedLock: Boolean? = null
    }

    /** The screen is a list; what is below the first rows needs scrolling to before it can be touched. */
    private fun scrollTo(tag: String) = composeRule.onNodeWithTag("wallpaper_screen").performScrollToNode(androidx.compose.ui.test.hasTestTag(tag))

    private fun bitmap(width: Int, height: Int) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    private fun setContent(state: WallpaperUiState, calls: Calls, onWindow: (IntSize) -> Unit = {}) {
        composeRule.setContent {
            onWindow(LocalWindowInfo.current.containerSize)
            FacetLauncherTheme {
                WallpaperContent(
                    uiState = state,
                    onBack = {},
                    onChooseWallpaper = { calls.chose++ },
                    onSetSystemWallpaper = { calls.setSystem++ },
                    onUseScreenshot = { calls.screenshot++ },
                    onTakeScreenshot = { calls.takeScreenshot++ },
                    onAcceptOffer = { calls.accepted++ },
                    onDeclineOffer = { calls.declined++ },
                    onRemoveCopy = { calls.removed++ },
                    onCancelFit = { calls.cancelled++ },
                    onCancelPreview = { calls.cancelledPreview++ },
                    onStartPositioning = { calls.positioned++ },
                    onConfirmFit = { rect, lock ->
                        calls.confirmedRect = rect
                        calls.confirmedLock = lock
                    },
                )
            }
        }
    }

    @Test
    fun `an unsplash wallpaper is credited under the preview and another wallpaper is not`() {
        // Given a wallpaper made from an Unsplash photo
        val credit = UnsplashCredit("Alex Doe", "https://unsplash.com/@alex", "photo-1", "https://unsplash.com/photos/p1")
        setContent(WallpaperUiState(copy = bitmap(100, 200), wallpaperCredit = credit), Calls())

        // Then the credit is shown with the photographer and Unsplash
        composeRule.onNodeWithTag("wallpaper_credit").assertTextContains("Photo by Alex Doe on Unsplash")
    }

    @Test
    fun `with no unsplash wallpaper there is no credit under the preview`() {
        // Given a wallpaper that is not from Unsplash
        setContent(WallpaperUiState(copy = bitmap(100, 200)), Calls())

        // Then no credit is shown
        composeRule.onAllNodesWithTag("wallpaper_credit").assertCountEquals(0)
    }

    @Test
    fun `with no copy the status says tint and both choices work`() {
        // Given no glass copy
        val calls = Calls()
        setContent(WallpaperUiState(), calls)

        // Then the status says panels use a plain tint
        composeRule.onNodeWithTag("wallpaper_status").assertTextContains("plain tint", substring = true)

        // When each choice is tapped
        composeRule.onNodeWithTag("wallpaper_choose_image_row").performClick()
        composeRule.onNodeWithTag("wallpaper_system_row").performClick()

        // Then each reports once
        assertEquals(1, calls.chose)
        assertEquals(1, calls.setSystem)
    }

    @Test
    fun `the preview takes the shape of the screen`() {
        // Given the screen, with the window's size noted
        var window = IntSize.Zero
        setContent(WallpaperUiState(), Calls()) { window = it }

        // When the preview is laid out
        val preview = composeRule.onNodeWithTag("wallpaper_preview").fetchSemanticsNode().size

        // Then it has the window's shape, not a fixed phone shape
        assertEquals(window.width.toFloat() / window.height, preview.width.toFloat() / preview.height, 0.003f)
    }

    @Test
    fun `the capture link opens the capture screen straight away`() {
        // Given no copy
        val calls = Calls()
        setContent(WallpaperUiState(), calls)

        // When the link is tapped
        scrollTo("wallpaper_screenshot_link")
        composeRule.onNodeWithTag("wallpaper_screenshot_link").performClick()

        // Then the capture screen is requested once, with no dialog in between
        assertEquals(1, calls.takeScreenshot)
        composeRule.onNodeWithTag("wallpaper_screenshot_dialog").assertDoesNotExist()
    }

    @Test
    fun `upload a screenshot opens the picker`() {
        // Given no copy
        val calls = Calls()
        setContent(WallpaperUiState(), calls)

        // When the upload row is tapped
        scrollTo("wallpaper_upload_row")
        composeRule.onNodeWithTag("wallpaper_upload_row").performClick()

        // Then the picker is requested once and the capture screen is not
        assertEquals(1, calls.screenshot)
        assertEquals(0, calls.takeScreenshot)
    }

    @Test
    fun `with a matching copy the current wallpaper card stays and says it is in use`() {
        // Given a matching copy
        setContent(WallpaperUiState(copy = bitmap(10, 20)), Calls())

        // Then the card is still there and marks itself as already in use
        scrollTo("wallpaper_screenshot_link")
        composeRule.onNodeWithTag("wallpaper_screenshot_link").assertIsDisplayed()
        composeRule.onNodeWithTag("wallpaper_screenshot_link").assertTextContains("Already in use", substring = true)
    }

    @Test
    fun `with no copy or a stale one the current wallpaper card is not marked in use`() {
        // Given a stale copy
        setContent(WallpaperUiState(copy = bitmap(10, 20), stale = true), Calls())

        // Then the card offers the screenshot instead
        scrollTo("wallpaper_screenshot_link")
        composeRule.onNodeWithTag("wallpaper_screenshot_link").assertTextContains("Take a screenshot", substring = true)
    }

    @Test
    fun `the fit step for a screenshot has no home or lock choice`() {
        // Given a screenshot being framed
        setContent(WallpaperUiState(picked = bitmap(200, 400), copyOnly = true), Calls())

        // Then the home and lock options are absent and the button says what it does
        composeRule.onNodeWithTag("wallpaper_fit_home").assertDoesNotExist()
        composeRule.onNodeWithText("Use for glass").assertIsDisplayed()
    }

    @Test
    fun `the fit step warns when setting your own image turns the daily wallpaper off`() {
        // Given an own image framed while the daily wallpaper is on
        setContent(WallpaperUiState(picked = bitmap(200, 400), turnsOffDailyWallpaper = true), Calls())

        // Then the note shows
        composeRule.onNodeWithTag("wallpaper_fit_turns_off_daily").assertIsDisplayed()
    }

    @Test
    fun `with another screen known the fit step outlines what it will show`() {
        // Given a photo framed for a foldable: a larger inner screen and a smaller outer one
        val screens = persistentListOf(ScreenSize(2208, 1840), ScreenSize(1080, 2092))
        setContent(WallpaperUiState(picked = bitmap(2208, 1840), fitScreens = screens), Calls())

        // Then the outline and its note show
        composeRule.onNodeWithTag("wallpaper_fit_outline").assertIsDisplayed()
        composeRule.onNodeWithTag("wallpaper_fit_other_screen").assertIsDisplayed()
    }

    @Test
    fun `with one screen the fit step has no outline`() {
        // Given a photo framed on a phone
        setContent(WallpaperUiState(picked = bitmap(200, 400), fitScreens = persistentListOf(ScreenSize(1080, 2400))), Calls())

        // Then there is no outline or note
        composeRule.onNodeWithTag("wallpaper_fit_outline").assertDoesNotExist()
        composeRule.onNodeWithTag("wallpaper_fit_other_screen").assertDoesNotExist()
    }

    @Test
    fun `a screenshot of the current wallpaper is framed alone even on a foldable`() {
        // Given a screenshot being framed while two screens are known
        val screens = persistentListOf(ScreenSize(2208, 1840), ScreenSize(1080, 2092))
        setContent(WallpaperUiState(picked = bitmap(200, 400), copyOnly = true, fitScreens = screens), Calls())

        // Then it has no outline, since it is a picture of the screen being used
        composeRule.onNodeWithTag("wallpaper_fit_outline").assertDoesNotExist()
    }

    @Test
    fun `a screen without a copy is suggested and can be dismissed`() {
        // Given a copy on one screen and none on another
        var dismissed = 0
        composeRule.setContent {
            FacetLauncherTheme {
                WallpaperContent(
                    uiState = WallpaperUiState(
                        copy = bitmap(10, 20),
                        otherScreenPrompt = OtherScreenPrompt(OtherScreenPromptKind.MissingCopy, persistentListOf("screen:2208x1840")),
                    ),
                    onBack = {}, onChooseWallpaper = {}, onUseScreenshot = {}, onTakeScreenshot = {}, onSetSystemWallpaper = {},
                    onAcceptOffer = {}, onDeclineOffer = {}, onRemoveCopy = {}, onCancelFit = {}, onConfirmFit = { _, _ -> },
                    onDismissOtherScreen = { dismissed++ },
                )
            }
        }

        // Then the card shows, and not now reports once
        composeRule.onNodeWithTag("wallpaper_other_screen_card").assertIsDisplayed()
        composeRule.onNodeWithTag("wallpaper_other_screen_dismiss").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun `a foldable seen on one screen gets the unfold hint`() {
        // Given a foldable with one screen seen
        setContent(WallpaperUiState(copy = bitmap(10, 20), otherScreenPrompt = OtherScreenPrompt(OtherScreenPromptKind.FoldableUnseen, persistentListOf("foldable"))), Calls())

        // Then the hint card shows
        composeRule.onNodeWithTag("wallpaper_other_screen_card").assertIsDisplayed()
        composeRule.onNodeWithText("Using a foldable?").assertIsDisplayed()
    }

    @Test
    fun `the card offers to capture when the missing screen is the one showing`() {
        // Given a missing copy on this screen
        val calls = Calls()
        setContent(WallpaperUiState(copy = bitmap(10, 20), otherScreenPrompt = OtherScreenPrompt(OtherScreenPromptKind.MissingCopy, persistentListOf("screen:1080x2092"), thisScreen = true)), calls)

        // When the capture button is tapped
        scrollTo("wallpaper_other_screen_capture")
        composeRule.onNodeWithTag("wallpaper_other_screen_capture").performClick()

        // Then the capture flow opens
        assertEquals(1, calls.takeScreenshot)
    }

    @Test
    fun `the card names the orientation when the other one is captured and this one is showing`() {
        // Given the phone is held in an orientation with no capture while the other has one
        setContent(
            WallpaperUiState(copy = bitmap(10, 20), otherScreenPrompt = OtherScreenPrompt(OtherScreenPromptKind.MissingCopy, persistentListOf("screen:2400x1080"), thisScreen = true, otherOrientation = true)),
            Calls(),
        )

        // Then the card is about this orientation, and can capture right here
        scrollTo("wallpaper_other_screen_capture")
        composeRule.onNodeWithText("We don't have a capture for this orientation").assertIsDisplayed()
        composeRule.onNodeWithTag("wallpaper_other_screen_capture").assertIsDisplayed()
    }

    @Test
    fun `the card asks to turn the phone when the missing orientation is not the one showing`() {
        // Given the other orientation lacks a capture
        setContent(
            WallpaperUiState(copy = bitmap(10, 20), otherScreenPrompt = OtherScreenPrompt(OtherScreenPromptKind.MissingCopy, persistentListOf("screen:2400x1080"), otherOrientation = true)),
            Calls(),
        )

        // Then the card is about one of the orientations, with no capture button
        composeRule.onNodeWithText("We don't have a capture for one of your orientations").assertIsDisplayed()
        composeRule.onNodeWithTag("wallpaper_other_screen_capture").assertDoesNotExist()
    }

    @Test
    fun `the card has no capture button when the missing screen is another one`() {
        // Given a missing copy on a screen not showing
        setContent(WallpaperUiState(copy = bitmap(10, 20), otherScreenPrompt = OtherScreenPrompt(OtherScreenPromptKind.MissingCopy, persistentListOf("screen:2208x1840"))), Calls())

        // Then there is no capture button
        composeRule.onNodeWithTag("wallpaper_other_screen_capture").assertDoesNotExist()
    }

    @Test
    fun `with nothing to suggest there is no other screen card`() {
        // Given no suggestion
        setContent(WallpaperUiState(copy = bitmap(10, 20)), Calls())

        // Then there is no card
        composeRule.onNodeWithTag("wallpaper_other_screen_card").assertDoesNotExist()
    }

    @Test
    fun `the fit step has no daily wallpaper note otherwise`() {
        // Given an image framed with the daily wallpaper off
        setContent(WallpaperUiState(picked = bitmap(200, 400)), Calls())

        // Then there is no note
        composeRule.onNodeWithTag("wallpaper_fit_turns_off_daily").assertDoesNotExist()
    }

    @Test
    fun `the offer after the system picker can be accepted or declined`() {
        // Given the offer is showing
        val calls = Calls()
        setContent(WallpaperUiState(offerCopy = true), calls)

        // When each button is tapped
        composeRule.onNodeWithTag("wallpaper_offer_accept").performClick()
        composeRule.onNodeWithTag("wallpaper_offer_decline").performClick()

        // Then each reports once
        assertEquals(1, calls.accepted)
        assertEquals(1, calls.declined)
    }

    @Test
    fun `without an offer the offer card is absent`() {
        // Given no offer
        setContent(WallpaperUiState(), Calls())

        // Then the card does not exist
        composeRule.onNodeWithTag("wallpaper_offer").assertDoesNotExist()
    }

    @Test
    fun `with a copy the status says glass is on and the copy can be removed`() {
        // Given a stored copy
        val calls = Calls()
        setContent(WallpaperUiState(copy = bitmap(10, 20)), calls)

        // Then it says glass is on
        composeRule.onNodeWithTag("wallpaper_status").assertTextContains("Glass effects are on", substring = true)

        // When the copy is removed
        scrollTo("wallpaper_remove_row")
        composeRule.onNodeWithTag("wallpaper_remove_row").performClick()

        // Then removal is reported
        assertEquals(1, calls.removed)
    }

    @Test
    fun `there is no remove row without a copy`() {
        // Given no copy
        setContent(WallpaperUiState(), Calls())

        // Then nothing offers to remove one
        composeRule.onNodeWithTag("wallpaper_remove_row").assertDoesNotExist()
    }

    @Test
    fun `a stale copy is not shown in the preview`() {
        // Given a stale copy
        setContent(WallpaperUiState(copy = bitmap(10, 20), stale = true), Calls())

        // Then the preview does not show the old image
        val description = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.getString(com.facetlauncher.app.R.string.wallpaper_preview_description)
        composeRule.onNodeWithTag("wallpaper_preview").assertExists()
        composeRule.onAllNodes(androidx.compose.ui.test.hasContentDescription(description)).assertCountEquals(0)
    }

    @Test
    fun `a live wallpaper is noted as a still frame`() {
        // Given a live wallpaper
        setContent(WallpaperUiState(copy = bitmap(10, 20), liveWallpaper = true), Calls())

        // Then the note shows
        composeRule.onNodeWithTag("wallpaper_live_note").assertIsDisplayed()
    }

    @Test
    fun `no live note for a still wallpaper`() {
        setContent(WallpaperUiState(copy = bitmap(10, 20)), Calls())
        composeRule.onNodeWithTag("wallpaper_live_note").assertDoesNotExist()
    }

    @Test
    fun `a wallpaper whose original could not be kept says a new screen will need a capture`() {
        // Given a wallpaper that was set without keeping its original
        setContent(WallpaperUiState(copy = bitmap(10, 20), originalNotKept = true), Calls())

        // Then the note shows
        composeRule.onNodeWithTag("wallpaper_original_not_kept").assertIsDisplayed()
    }

    @Test
    fun `a stale copy says the wallpaper changed`() {
        // Given a copy that no longer matches the system wallpaper
        setContent(WallpaperUiState(copy = bitmap(10, 20), stale = true), Calls())

        // Then the screen says so
        composeRule.onNodeWithTag("wallpaper_stale").assertIsDisplayed()
    }

    @Test
    fun `the fit step sets for home by default and for the lock screen when chosen`() {
        // Given a photo being framed
        val calls = Calls()
        setContent(WallpaperUiState(picked = bitmap(300, 400)), calls)
        composeRule.onNodeWithTag("wallpaper_fit_set").assertIsEnabled()

        // When set with the default choice
        composeRule.onNodeWithTag("wallpaper_fit_set").performClick()

        // Then it is for Home only, with the part of the photo in view
        assertEquals(false, calls.confirmedLock)
        assertNotNull(calls.confirmedRect)

        // And after choosing Home and lock it is for both
        composeRule.onNodeWithTag("wallpaper_fit_home_lock").performClick()
        composeRule.onNodeWithTag("wallpaper_fit_set").performClick()
        assertEquals(true, calls.confirmedLock)
    }

    @Test
    fun `cancelling the fit step reports it`() {
        // Given a photo being framed
        val calls = Calls()
        setContent(WallpaperUiState(picked = bitmap(300, 400)), calls)

        // When cancelled
        composeRule.onNodeWithTag("wallpaper_fit_cancel").performClick()

        // Then it is reported and nothing was confirmed
        assertEquals(1, calls.cancelled)
        assertNull(calls.confirmedLock)
    }

    @Test
    fun `a previewed photo shows whole with its credit and no framing yet`() {
        // Given a daily photo being previewed
        setContent(WallpaperUiState(picked = bitmap(1200, 600), credit = "© Someone", previewing = true), Calls())

        // Then the preview shows with its credit, and the fit step does not
        composeRule.onNodeWithTag("wallpaper_preview_image").assertIsDisplayed()
        composeRule.onNodeWithTag("wallpaper_preview_credit").assertTextContains("© Someone")
        composeRule.onNodeWithTag("wallpaper_fit_step").assertDoesNotExist()
    }

    @Test
    fun `use this photo on the preview goes on to framing and cancel or back leaves`() {
        // Given a photo being previewed
        val calls = Calls()
        setContent(WallpaperUiState(picked = bitmap(300, 400), previewing = true), calls)

        // When use, cancel and the header arrow are tapped
        composeRule.onNodeWithTag("wallpaper_preview_use").performClick()
        composeRule.onNodeWithTag("wallpaper_preview_cancel").performClick()
        composeRule.onNodeWithTag("back_button").performClick()

        // Then each reports, and nothing was confirmed
        assertEquals(1, calls.positioned)
        assertEquals(2, calls.cancelledPreview)
        assertEquals(0, calls.cancelled)
        assertNull(calls.confirmedLock)
    }

    @Test
    fun `the back arrow on the fit step cancels it`() {
        // Given a photo being framed
        val calls = Calls()
        setContent(WallpaperUiState(picked = bitmap(300, 400)), calls)

        // When the header's back arrow is tapped
        composeRule.onNodeWithTag("back_button").performClick()

        // Then it is a cancel and nothing was confirmed
        assertEquals(1, calls.cancelled)
        assertNull(calls.confirmedLock)
    }

    /** A landscape photo framed in the screen-shaped window: it can be moved sideways and zoomed. */
    private fun fitStep(calls: Calls) = setContent(WallpaperUiState(picked = bitmap(1200, 600)), calls)

    private fun confirm() = composeRule.onNodeWithTag("wallpaper_fit_set").performClick()

    @Test
    fun `a long drag moves the framed part by the whole distance`() {
        // Given a photo wider than the window, framed at its centre
        val calls = Calls()
        fitStep(calls)

        // When it is dragged left across most of the window in one continuous gesture
        composeRule.onNodeWithTag("wallpaper_fit_window").performTouchInput {
            swipe(start = Offset(width * 0.8f, centerY), end = Offset(width * 0.2f, centerY), durationMillis = 800)
        }
        confirm()

        // Then the framed part moved right by about 60% of its own width, not just the first step of the drag
        val rect = calls.confirmedRect!!
        val centredLeft = (1200f - rect.width()) / 2f
        val expected = 0.6f * rect.width()
        assertTrue("moved ${rect.left - centredLeft} of about $expected", rect.left - centredLeft in (expected * 0.85f)..(expected * 1.15f))
    }

    @Test
    fun `pinching apart zooms in and double tap resets it`() {
        // Given a photo framed to cover the window, which shows all of its height
        val calls = Calls()
        fitStep(calls)

        // When two fingers spread apart
        composeRule.onNodeWithTag("wallpaper_fit_window").performTouchInput {
            pinch(
                start0 = Offset(width * 0.4f, centerY), end0 = Offset(width * 0.2f, centerY),
                start1 = Offset(width * 0.6f, centerY), end1 = Offset(width * 0.8f, centerY),
                durationMillis = 600,
            )
        }
        confirm()

        // Then a smaller part of the photo is shown
        assertTrue("height ${calls.confirmedRect!!.height()}", calls.confirmedRect!!.height() < 300f)

        // And a double tap shows the whole height again
        composeRule.onNodeWithTag("wallpaper_fit_window").performTouchInput { doubleClick() }
        confirm()
        assertEquals(600f, calls.confirmedRect!!.height(), 1f)
    }

    @Test
    fun `the credit of a daily photo shows on the framed photo exactly as given`() {
        // Given a daily photo with a credit being framed
        setContent(WallpaperUiState(picked = bitmap(1200, 600), credit = "© lightphoto/Getty Image"), Calls())

        // Then the credit shows as given
        composeRule.onNodeWithTag("wallpaper_fit_credit").assertIsDisplayed()
        composeRule.onNodeWithTag("wallpaper_fit_credit").assertTextContains("© lightphoto/Getty Image")
    }

    @Test
    fun `a photo the user chose has no credit footer`() {
        // Given a chosen photo with no credit
        setContent(WallpaperUiState(picked = bitmap(1200, 600)), Calls())

        // Then there is no footer
        composeRule.onNodeWithTag("wallpaper_fit_credit").assertDoesNotExist()
    }

    @Test
    fun `a loader covers the screen while the wallpaper is being set`() {
        // Given a photo being set as the wallpaper
        setContent(WallpaperUiState(picked = bitmap(1200, 600), isWorking = true), Calls())

        // Then the loader shows with its message
        composeRule.onNodeWithTag("wallpaper_working").assertIsDisplayed()
        composeRule.onNodeWithText("Setting your wallpaper…").assertIsDisplayed()
    }

    @Test
    fun `the loader says saving when only a copy is being stored`() {
        // Given a screenshot being stored
        setContent(WallpaperUiState(picked = bitmap(1200, 600), isWorking = true, copyOnly = true), Calls())
        composeRule.onNodeWithText("Saving…").assertIsDisplayed()
    }

    @Test
    fun `the loader says opening while a chosen photo is being read`() {
        // Given a photo being read, before there is one to frame
        setContent(WallpaperUiState(isWorking = true), Calls())

        // Then the loader shows with its own message
        composeRule.onNodeWithTag("wallpaper_working").assertIsDisplayed()
        composeRule.onNodeWithText("Opening the photo…").assertIsDisplayed()
    }

    @Test
    fun `there is no loader when nothing is being done`() {
        // Given a photo being framed and nothing running
        setContent(WallpaperUiState(picked = bitmap(1200, 600)), Calls())

        // Then no loader shows
        composeRule.onNodeWithTag("wallpaper_working").assertDoesNotExist()
    }
}
