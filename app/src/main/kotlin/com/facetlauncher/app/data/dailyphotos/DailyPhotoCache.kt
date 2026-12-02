package com.facetlauncher.app.data.dailyphotos

import com.facetlauncher.app.data.model.DailyPhotoSource
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/** A feed as stored: the JSON, and the calendar day it was fetched on. */
data class CachedFeed(val json: String, val day: LocalDate)

/**
 * A day's feed, thumbnails and opened full-size photos on disk under [root] (the app's cache folder, which the system may clear: that only costs one
 * more fetch). A feed is current for the rest of the calendar day it was fetched on; the first fetch of a new day replaces it and drops the thumbnails
 * and full-size photos it no longer lists, so a photo still in the list is never downloaded twice.
 */
class DailyPhotoCache(private val root: File, private val clock: Clock) {

    fun today(): LocalDate = LocalDate.now(clock)

    private fun dir(source: DailyPhotoSource) = File(root, source.name.lowercase())
    private fun feedFile(source: DailyPhotoSource, country: String) = File(dir(source), "feed_$country.txt")
    private fun thumbFile(source: DailyPhotoSource, url: String) = File(File(dir(source), "thumbs"), fileName(url))

    /**
     * The name [url] is stored under. Unsplash's query carries tracking that can differ between lists, so its photos are known by the path
     * alone; elsewhere the query can be what names the photo.
     */
    private fun fileName(url: String): String = sha1(if (isUnsplash(url)) url.substringBefore('?') else url)

    private fun isUnsplash(url: String): Boolean = runCatching { URI(url).host }.getOrNull().equals(UNSPLASH_IMAGE_HOST, ignoreCase = true)

    fun readFeed(source: DailyPhotoSource, country: String): CachedFeed? = runCatching {
        val file = feedFile(source, country)
        if (!file.isFile) return@runCatching null
        val text = file.readText()
        val split = text.indexOf('\n')
        if (split < 0) return@runCatching null
        CachedFeed(json = text.substring(split + 1), day = LocalDate.parse(text.substring(0, split)))
    }.getOrNull()

    /** Stores [json] as fetched today, and drops every thumbnail of [source] whose address is not in [keepThumbUrls] and every full-size photo not in [keepImageUrls]. */
    fun writeFeed(source: DailyPhotoSource, country: String, json: String, keepThumbUrls: List<String>, keepImageUrls: List<String>) {
        runCatching {
            val file = feedFile(source, country)
            file.parentFile?.mkdirs()
            file.writeText("${today()}\n$json")
            val keep = keepThumbUrls.map(::fileName).toSet()
            File(dir(source), "thumbs").listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
            val keepImages = keepImageUrls.map(::fileName).toSet()
            // An Unsplash photo is also dropped once its day is over, listed or not.
            File(dir(source), "originals").listFiles()
                ?.filter { it.name !in keepImages || (source == DailyPhotoSource.UNSPLASH && savedDay(it) != today()) }
                ?.forEach { it.delete() }
        }
    }

    private fun savedDay(file: File): LocalDate = Instant.ofEpochMilli(file.lastModified()).atZone(clock.zone).toLocalDate()

    fun readThumbnail(source: DailyPhotoSource, url: String): ByteArray? = runCatching { thumbFile(source, url).takeIf { it.isFile }?.readBytes() }.getOrNull()

    fun writeThumbnail(source: DailyPhotoSource, url: String, bytes: ByteArray) {
        runCatching {
            val file = thumbFile(source, url)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
    }

    /** Full-size photos live with their source's feed: each source's addresses are on their own host, so the address says which. */
    private fun originalFile(url: String): File {
        val host = URI(url).host
        val source = when {
            host.equals(BING_HOST, ignoreCase = true) -> DailyPhotoSource.BING
            host.equals(UNSPLASH_IMAGE_HOST, ignoreCase = true) -> DailyPhotoSource.UNSPLASH
            else -> DailyPhotoSource.SPOTLIGHT
        }
        return File(File(dir(source), "originals"), fileName(url))
    }

    /**
     * [url]'s full-size photo if it was saved and its feed still lists it. An Unsplash photo is kept for the day it was saved on only,
     * as Unsplash allows short-term caching but not an archive.
     */
    fun readOriginal(url: String): ByteArray? = runCatching {
        val file = originalFile(url).takeIf { it.isFile } ?: return@runCatching null
        if (isUnsplash(url) && savedDay(file) != today()) {
            file.delete()
            return@runCatching null
        }
        file.readBytes()
    }.getOrNull()

    fun writeOriginal(url: String, bytes: ByteArray) {
        runCatching {
            val file = originalFile(url)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
    }

    private fun sha1(text: String): String = MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
