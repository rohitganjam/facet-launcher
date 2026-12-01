package com.facetlauncher.app.data.dailyphotos

import com.facetlauncher.app.data.model.DailyPhotoSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnsplashFeedTest {

    private fun item(
        small: String = "https://images.unsplash.com/photo-1?ixid=a&w=400",
        raw: String = "https://images.unsplash.com/photo-1?ixid=a",
        name: String = "Alex Doe",
        profile: String = "https://unsplash.com/@alex",
        download: String = "https://api.unsplash.com/photos/1/download?ixid=a",
        page: String = "https://unsplash.com/photos/misty-ridge-1",
    ) = """{"description":null,"alt_description":"misty ridge","urls":{"raw":"$raw","small":"$small"},
        "links":{"html":"$page","download_location":"$download"},"user":{"name":"$name","links":{"html":"$profile"}}}"""

    @Test
    fun `a photo carries its credit and the addresses unsplash returned`() {
        // Given a list with one photo
        val photos = parseUnsplashFeed("[${item()}]")!!

        // Then the returned addresses are used, only sized, and the credit links back with the referral parameters
        val photo = photos.single()
        assertEquals("misty ridge", photo.title)
        assertEquals("Alex Doe", photo.credit)
        assertEquals("https://images.unsplash.com/photo-1?ixid=a&w=400", photo.thumbUrl)
        assertEquals("https://images.unsplash.com/photo-1?ixid=a&w=3072&h=3072&fit=max&q=85&fm=jpg", photo.imageUrl)
        assertEquals("https://unsplash.com/@alex?utm_source=facet_launcher&utm_medium=referral", photo.unsplash!!.profileUrl)
        assertEquals("https://api.unsplash.com/photos/1/download?ixid=a", photo.unsplash!!.downloadLocation)
        assertEquals("https://unsplash.com/photos/misty-ridge-1?utm_source=facet_launcher&utm_medium=referral", photo.unsplash!!.photoUrl)
    }

    @Test
    fun `a photo page on another host is not linked`() {
        // Given a photo whose page is not on Unsplash
        val photo = parseUnsplashFeed("[${item(page = "https://example.com/photos/1")}]")!!.single()

        // Then it is still offered, with no page to link
        assertNull(photo.unsplash!!.photoUrl)
    }

    @Test
    fun `a photo that cannot be credited or tracked or is on another host is left out`() {
        // Given photos each missing something the app needs
        val json = listOf(
            item(name = " "),
            item(profile = "https://example.com/@alex"),
            item(download = "https://example.com/download"),
            item(raw = "https://example.com/photo"),
            item(small = "http://images.unsplash.com/photo"),
        ).joinToString(",", "[", "]")

        // Then none are offered
        assertTrue(parseUnsplashFeed(json)!!.isEmpty())
    }

    @Test
    fun `an error answer is not a feed`() {
        assertNull(parseUnsplashFeed("""{"errors":["OAuth error: The access token is invalid"]}"""))
        assertNull(parseFeed(DailyPhotoSource.UNSPLASH, "not json"))
    }

    @Test
    fun `the lists asked for are the curated collection or else both topics`() {
        assertEquals(listOf("https://api.unsplash.com/collections/abc/photos?per_page=20"), HttpDailyPhotoApi.unsplashFeedUrls("abc"))
        assertEquals(
            listOf(
                "https://api.unsplash.com/topics/wallpapers/photos?per_page=20",
                "https://api.unsplash.com/topics/textures-patterns/photos?per_page=20",
            ),
            HttpDailyPhotoApi.unsplashFeedUrls(""),
        )
    }

    @Test
    fun `two lists are interleaved without repeats and a failed one is skipped`() {
        // Given two lists sharing a photo, and an error answer
        val merged = mergeUnsplashResponses(listOf("""[{"id":"a"},{"id":"b"},{"id":"c"}]""", """{"errors":["x"]}""", """[{"id":"x"},{"id":"a"}]"""))

        // Then they take turns and the repeat appears once
        assertEquals("""[{"id":"a"},{"id":"x"},{"id":"b"},{"id":"c"}]""", merged)
        assertNull(mergeUnsplashResponses(listOf("not json", "[]")))
        assertNull(mergeUnsplashResponses(emptyList()))
    }

    @Test
    fun `the access key only ever goes to unsplash's api`() {
        assertTrue(isUnsplashApiUrl("https://api.unsplash.com/photos/1/download"))
        assertFalse(isUnsplashApiUrl("http://api.unsplash.com/photos/1/download"))
        assertFalse(isUnsplashApiUrl("https://api.unsplash.com.example.com/download"))
    }

    @Test
    fun `the daily wallpaper cannot use unsplash`() {
        assertEquals(listOf(DailyPhotoSource.BING, DailyPhotoSource.SPOTLIGHT), DailyPhotoSource.entries.filter { it.rotates })
    }
}
