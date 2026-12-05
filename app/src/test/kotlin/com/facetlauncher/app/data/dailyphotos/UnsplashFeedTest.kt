package com.facetlauncher.app.data.dailyphotos

import com.facetlauncher.app.data.model.DailyPhotoSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnsplashFeedTest {

    private fun item(
        id: String = "photo-1",
        small: String = "https://images.unsplash.com/photo-1?ixid=a&w=400",
        raw: String = "https://images.unsplash.com/photo-1?ixid=a",
        name: String = "Alex Doe",
        profile: String = "https://unsplash.com/@alex",
        page: String = "https://unsplash.com/photos/misty-ridge-1",
    ) = """{"id":"$id","description":null,"alt_description":"misty ridge","urls":{"raw":"$raw","small":"$small"},
        "links":{"html":"$page"},"user":{"name":"$name","links":{"html":"$profile"}}}"""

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
        assertEquals("photo-1", photo.unsplash!!.photoId)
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
    fun `a photo that cannot be credited or reported or is on another host is left out`() {
        // Given photos each missing something the app needs, one of them with an id that could change the address it is reported at
        val json = listOf(
            item(name = " "),
            item(profile = "https://example.com/@alex"),
            item(id = ""),
            item(id = "../other"),
            item(id = "a/b"),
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
    fun `the proxy is asked for the list and told about a use at its own addresses`() {
        assertEquals("https://proxy.example/v1/photos", HttpDailyPhotoApi.unsplashListUrl("https://proxy.example"))
        assertEquals("https://proxy.example/v1/photos", HttpDailyPhotoApi.unsplashListUrl("https://proxy.example/"))
        assertEquals("https://proxy.example/v1/photos/abc_1/download", HttpDailyPhotoApi.unsplashDownloadUrl("https://proxy.example/", "abc_1"))
    }

    @Test
    fun `the daily wallpaper cannot use unsplash`() {
        assertEquals(listOf(DailyPhotoSource.BING, DailyPhotoSource.SPOTLIGHT), DailyPhotoSource.entries.filter { it.rotates })
    }
}
