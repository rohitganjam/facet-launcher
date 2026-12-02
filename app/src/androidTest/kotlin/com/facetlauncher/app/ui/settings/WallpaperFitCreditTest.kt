package com.facetlauncher.app.ui.settings

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.LinkAnnotation
import com.facetlauncher.app.data.model.UnsplashCredit
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WallpaperFitCreditTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `the preview credits an unsplash photo with the same links`() {
        // Given an Unsplash photo being previewed
        val profile = "https://unsplash.com/@alex?utm_source=facet_launcher&utm_medium=referral"
        val page = "https://unsplash.com/photos/misty-ridge-1?utm_source=facet_launcher&utm_medium=referral"
        composeRule.setContent {
            FacetLauncherTheme {
                WallpaperPreviewStep(
                    photo = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888),
                    credit = "Alex Doe",
                    unsplash = UnsplashCredit("Alex Doe", profile, "https://api.unsplash.com/photos/1/download", page),
                    onCancel = {},
                    onUse = {},
                )
            }
        }

        // Then the strip over the photo names both, each a link
        val node = composeRule.onNodeWithTag("wallpaper_preview_credit", useUnmergedTree = true)
        node.assertTextEquals("Photo by Alex Doe on Unsplash")
        val text = node.fetchSemanticsNode().config[SemanticsProperties.Text].first()
        assertEquals(listOf(profile, page), text.getLinkAnnotations(0, text.length).map { (it.item as LinkAnnotation.Url).url })
    }

    @Test
    fun `an unsplash photo is credited with links to the photographer and the photo`() {
        // Given an Unsplash photo being framed
        val profile = "https://unsplash.com/@alex?utm_source=facet_launcher&utm_medium=referral"
        val page = "https://unsplash.com/photos/misty-ridge-1?utm_source=facet_launcher&utm_medium=referral"
        composeRule.setContent {
            FacetLauncherTheme {
                WallpaperFitStep(
                    photo = Bitmap.createBitmap(200, 400, Bitmap.Config.ARGB_8888),
                    isWorking = false,
                    failed = false,
                    copyOnly = false,
                    credit = "Alex Doe",
                    onCancel = {},
                    onConfirm = { _, _ -> },
                    unsplash = UnsplashCredit("Alex Doe", profile, "https://api.unsplash.com/photos/1/download", page),
                )
            }
        }

        // Then the credit names both, each a link
        val node = composeRule.onNodeWithTag("wallpaper_fit_credit", useUnmergedTree = true)
        node.assertTextEquals("Photo by Alex Doe on Unsplash")
        val text = node.fetchSemanticsNode().config[SemanticsProperties.Text].first()
        val links = text.getLinkAnnotations(0, text.length).map { (it.item as LinkAnnotation.Url).url }
        assertEquals(listOf(profile, page), links)
    }
}
