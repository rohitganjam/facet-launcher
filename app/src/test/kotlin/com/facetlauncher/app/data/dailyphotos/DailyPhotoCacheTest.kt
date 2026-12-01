package com.facetlauncher.app.data.dailyphotos

import com.facetlauncher.app.data.model.DailyPhotoSource
import java.time.Clock
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DailyPhotoCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val bytes = byteArrayOf(1, 2, 3)

    private fun cache() = DailyPhotoCache(tempFolder.root, Clock.systemUTC())

    @Test
    fun `an unsplash photo is kept and found when only its query changes`() {
        // Given a saved thumbnail and original
        val cache = cache()
        val old = "https://images.unsplash.com/photo-1?ixid=monday"
        val new = "https://images.unsplash.com/photo-1?ixid=tuesday"
        cache.writeThumbnail(DailyPhotoSource.UNSPLASH, old, bytes)
        cache.writeOriginal(old, bytes)

        // When the next list gives the same photo with another query
        cache.writeFeed(DailyPhotoSource.UNSPLASH, "us", "[]", listOf(new), listOf(new))

        // Then both are still there under the new address
        assertArrayEquals(bytes, cache.readThumbnail(DailyPhotoSource.UNSPLASH, new))
        assertArrayEquals(bytes, cache.readOriginal(new))
    }

    @Test
    fun `an unsplash photo no longer listed is dropped`() {
        // Given a saved photo
        val cache = cache()
        val gone = "https://images.unsplash.com/photo-1?ixid=a"
        cache.writeThumbnail(DailyPhotoSource.UNSPLASH, gone, bytes)
        cache.writeOriginal(gone, bytes)

        // When a list without it is stored
        val other = "https://images.unsplash.com/photo-2?ixid=a"
        cache.writeFeed(DailyPhotoSource.UNSPLASH, "us", "[]", listOf(other), listOf(other))

        // Then it is gone
        assertNull(cache.readThumbnail(DailyPhotoSource.UNSPLASH, gone))
        assertNull(cache.readOriginal(gone))
    }

    @Test
    fun `elsewhere the query still tells photos apart`() {
        // Given a saved thumbnail whose query names it
        val cache = cache()
        cache.writeThumbnail(DailyPhotoSource.BING, "https://www.bing.com/th?id=one", bytes)

        // Then another query is another photo
        assertNull(cache.readThumbnail(DailyPhotoSource.BING, "https://www.bing.com/th?id=two"))
    }
}
