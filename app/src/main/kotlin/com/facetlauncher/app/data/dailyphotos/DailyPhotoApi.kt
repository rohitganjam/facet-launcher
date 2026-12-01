package com.facetlauncher.app.data.dailyphotos

import com.facetlauncher.app.BuildConfig
import com.facetlauncher.app.data.di.IoDispatcher
import com.facetlauncher.app.data.model.DailyPhotoSource
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The daily photo service: single calls, no caching and no retries, which belong to [DailyPhotoRepository]. `null` is any failure. */
interface DailyPhotoApi {
    /** The feed's JSON, as served. */
    suspend fun feedJson(source: DailyPhotoSource, country: String): String?

    /** The bytes at [url] (an address [isAllowedImageUrl] accepts), or `null` when it fails or is larger than [maxBytes]. */
    suspend fun download(url: String, maxBytes: Int): ByteArray?

    /** `true` when this build has an Unsplash access key. */
    val hasUnsplash: Boolean get() = false

    /** Tells Unsplash its photo was used, at the photo's [downloadLocation]. A failure is ignored. */
    suspend fun trackDownload(downloadLocation: String) {}
}

/**
 * Bing's photo of the day and Windows Spotlight from Microsoft's own services, and Unsplash's API. With [MetWeatherApi][com.facetlauncher.app.data.weather.MetWeatherApi]
 * the only code that opens a network connection in the app, and only when the user opens Daily photos or picks a photo.
 */
@Singleton
class HttpDailyPhotoApi @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : DailyPhotoApi {

    override val hasUnsplash: Boolean = BuildConfig.UNSPLASH_ACCESS_KEY.isNotEmpty()

    override suspend fun feedJson(source: DailyPhotoSource, country: String): String? = when (source) {
        DailyPhotoSource.BING -> withBrowserAgentFallback(USER_AGENT) { agent ->
            fetchText(bingFeedUrl(country, Locale.getDefault()), agent)?.takeIf { parseBingFeed(it)?.isNotEmpty() == true }
        }
        DailyPhotoSource.SPOTLIGHT -> withBrowserAgentFallback(USER_AGENT) { agent ->
            fetchSpotlight(spotlightCandidates(country, Locale.getDefault()), SPOTLIGHT_CALLS, SPOTLIGHT_ENOUGH) { c, l -> fetchText(spotlightUrl(c, l), agent) }
        }
        // No browser fallback: Unsplash knows the app by its key.
        DailyPhotoSource.UNSPLASH ->
            if (hasUnsplash) mergeUnsplashResponses(unsplashFeedUrls(BuildConfig.UNSPLASH_COLLECTION_ID).mapNotNull { fetchUnsplash(it) }) else null
    }

    private suspend fun fetchUnsplash(address: String): String? = request(address, MAX_UNSPLASH_FEED_BYTES, USER_AGENT, unsplashKey = true)?.toString(Charsets.UTF_8)

    override suspend fun trackDownload(downloadLocation: String) {
        if (hasUnsplash && isUnsplashApiUrl(downloadLocation)) request(downloadLocation, MAX_FEED_BYTES, USER_AGENT, unsplashKey = true)
    }

    private suspend fun fetchText(address: String, userAgent: String): String? = request(address, MAX_FEED_BYTES, userAgent)?.toString(Charsets.UTF_8)

    override suspend fun download(url: String, maxBytes: Int): ByteArray? = if (isAllowedImageUrl(url)) request(url, maxBytes, USER_AGENT) else null

    private suspend fun request(address: String, maxBytes: Int, userAgent: String, unsplashKey: Boolean = false): ByteArray? = withContext(ioDispatcher) {
        runCatching {
            val connection = URL(address).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("User-Agent", userAgent)
                if (unsplashKey) {
                    // A redirect would carry the key to wherever it points.
                    connection.instanceFollowRedirects = false
                    connection.setRequestProperty("Authorization", "Client-ID ${BuildConfig.UNSPLASH_ACCESS_KEY}")
                    connection.setRequestProperty("Accept-Version", "v1")
                }
                if (connection.responseCode != HttpURLConnection.HTTP_OK || connection.contentLength > maxBytes) return@runCatching null
                connection.inputStream.use { readAtMost(it, maxBytes) }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    /** All of [input], or `null` when it is longer than [maxBytes] (it stops reading as soon as that is known). */
    private fun readAtMost(input: java.io.InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_BYTES)
        var total = 0
        var read = input.read(buffer)
        while (read >= 0 && total <= maxBytes) {
            out.write(buffer, 0, read)
            total += read
            read = input.read(buffer)
        }
        return out.toByteArray().takeIf { total <= maxBytes }
    }

    internal companion object {
        private const val TIMEOUT_MS = 15_000
        private const val BUFFER_BYTES = 16 * 1024
        private const val MAX_FEED_BYTES = 256 * 1024
        private const val BING_URL = "https://$BING_HOST/HPImageArchive.aspx"
        private const val SPOTLIGHT_URL = "https://fd.api.iris.microsoft.com/v4/api/selection?placement=88000820&bcnt=4&fmt=json"

        /** Spotlight answers a random 4 each time, so a few calls make a fuller set: asking stops at [SPOTLIGHT_ENOUGH] different photos, or after this many calls. */
        private const val SPOTLIGHT_CALLS = 3
        private const val SPOTLIGHT_ENOUGH = 8

        /** The days of Bing's archive asked for. */
        const val FEED_COUNT = 7

        val USER_AGENT = "FacetLauncher/${BuildConfig.VERSION_NAME} github.com/rohitganjam/facet-launcher"

        /** The photos of the curated [collectionId], or when none is set, of each of Unsplash's [UNSPLASH_TOPICS]. */
        fun unsplashFeedUrls(collectionId: String): List<String> {
            val lists = if (collectionId.isEmpty()) UNSPLASH_TOPICS.map { "topics/$it" } else listOf("collections/$collectionId")
            return lists.map { "https://$UNSPLASH_API_HOST/$it/photos?per_page=$UNSPLASH_COUNT" }
        }

        private val UNSPLASH_TOPICS = listOf("wallpapers", "textures-patterns")
        private const val UNSPLASH_COUNT = 20

        /** Unsplash describes each photo at length, so its lists outgrow [MAX_FEED_BYTES]. */
        private const val MAX_UNSPLASH_FEED_BYTES = 1024 * 1024

        fun spotlightUrl(country: String, locale: String): String = "$SPOTLIGHT_URL&country=$country&locale=$locale"

        fun bingFeedUrl(country: String, phone: Locale): String = "$BING_URL?format=js&idx=0&n=$FEED_COUNT&mkt=${localeTag(country, phone)}"
    }
}
