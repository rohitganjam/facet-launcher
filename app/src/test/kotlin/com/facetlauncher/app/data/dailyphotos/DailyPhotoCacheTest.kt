package com.facetlauncher.app.data.dailyphotos

import com.facetlauncher.app.data.model.DailyPhotoSource
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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
    fun `an unsplash full size photo is found the day it was saved and gone the next day`() {
        // Given one saved today
        val now = Instant.now()
        val url = "https://images.unsplash.com/photo-1?ixid=a"
        DailyPhotoCache(tempFolder.root, Clock.fixed(now, ZoneOffset.UTC)).writeOriginal(url, bytes)

        // Then it is found the same day
        assertArrayEquals(bytes, DailyPhotoCache(tempFolder.root, Clock.fixed(now, ZoneOffset.UTC)).readOriginal(url))

        // And a day or more later it is not, and is deleted
        val later = DailyPhotoCache(tempFolder.root, Clock.fixed(now.plus(2, ChronoUnit.DAYS), ZoneOffset.UTC))
        assertNull(later.readOriginal(url))
        assertNull(DailyPhotoCache(tempFolder.root, Clock.fixed(now, ZoneOffset.UTC)).readOriginal(url))
    }

    @Test
    fun `a new unsplash list clears the full size photos of earlier days even when still listed`() {
        // Given a full-size photo saved today
        val now = Instant.now()
        val url = "https://images.unsplash.com/photo-1?ixid=a"
        DailyPhotoCache(tempFolder.root, Clock.fixed(now, ZoneOffset.UTC)).writeOriginal(url, bytes)

        // When a list that still has it is stored two days later
        val later = DailyPhotoCache(tempFolder.root, Clock.fixed(now.plus(2, ChronoUnit.DAYS), ZoneOffset.UTC))
        later.writeFeed(DailyPhotoSource.UNSPLASH, "us", "[]", listOf(url), listOf(url))

        // Then the file is gone from the folder, not only unreadable
        assertEquals(0, File(tempFolder.root, "unsplash/originals").listFiles()!!.size)
    }

    @Test
    fun `thumbnails and other sources' full size photos are still kept for days while listed`() {
        // Given an Unsplash thumbnail and a Bing full size photo saved today
        val now = Instant.now()
        val thumb = "https://images.unsplash.com/photo-1?ixid=a&w=400"
        val bing = "https://www.bing.com/th?id=one_UHD.jpg"
        val today = DailyPhotoCache(tempFolder.root, Clock.fixed(now, ZoneOffset.UTC))
        today.writeThumbnail(DailyPhotoSource.UNSPLASH, thumb, bytes)
        today.writeOriginal(bing, bytes)

        // Then two days later both are still there
        val later = DailyPhotoCache(tempFolder.root, Clock.fixed(now.plus(2, ChronoUnit.DAYS), ZoneOffset.UTC))
        assertArrayEquals(bytes, later.readThumbnail(DailyPhotoSource.UNSPLASH, thumb))
        assertArrayEquals(bytes, later.readOriginal(bing))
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
