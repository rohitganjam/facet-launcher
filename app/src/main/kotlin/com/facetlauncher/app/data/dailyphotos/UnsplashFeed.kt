package com.facetlauncher.app.data.dailyphotos

import com.facetlauncher.app.data.model.DailyPhoto
import com.facetlauncher.app.data.model.UnsplashCredit
import java.net.URI
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
private data class UnsplashPhoto(
    val id: String? = null,
    val description: String? = null,
    @SerialName("alt_description") val altDescription: String? = null,
    val urls: UnsplashUrls? = null,
    val links: UnsplashLinks? = null,
    val user: UnsplashUser? = null,
)

@Serializable
private data class UnsplashUrls(val raw: String? = null, val small: String? = null)

@Serializable
private data class UnsplashLinks(val html: String? = null)

@Serializable
private data class UnsplashUser(val name: String? = null, val links: UnsplashUserLinks? = null)

@Serializable
private data class UnsplashUserLinks(val html: String? = null)

private val unsplashJson = Json { ignoreUnknownKeys = true }

internal const val UNSPLASH_IMAGE_HOST = "images.unsplash.com"
private const val UNSPLASH_SITE_HOST = "unsplash.com"

/** The referral parameters Unsplash asks for on every link back. */
private const val UTM = "utm_source=facet_launcher&utm_medium=referral"

/** The Unsplash home page, for the second half of a credit. */
internal const val UNSPLASH_HOME_URL = "https://$UNSPLASH_SITE_HOST/?$UTM"

/** The long side held to what the fit step decodes, whichever way the photo is turned, and never enlarged. */
private const val ORIGINAL_PARAMS = "w=3072&h=3072&fit=max&q=85&fm=jpg"

private fun String.withQuery(query: String): String = this + (if ('?' in this) "&" else "?") + query

private fun isHttpsOn(url: String, host: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && uri.host.equals(host, ignoreCase = true)
}

private val PHOTO_ID = Regex("[A-Za-z0-9_-]+")

/**
 * The photos in the proxy's list, or `null` when it is not one. A photo without everything needed to credit it and report its use is left
 * out. The image addresses are the ones Unsplash returned, with only its own sizing parameters added.
 */
internal fun parseUnsplashFeed(json: String): List<DailyPhoto>? {
    val photos = runCatching { unsplashJson.decodeFromString<List<UnsplashPhoto>>(json) }.getOrNull() ?: return null
    return photos.mapNotNull { it.toDailyPhoto() }
}

private fun UnsplashPhoto.toDailyPhoto(): DailyPhoto? {
    val thumb = urls?.small?.takeIf(::isAllowedImageUrl) ?: return null
    val original = urls.raw?.takeIf(::isAllowedImageUrl)?.withQuery(ORIGINAL_PARAMS) ?: return null
    val credit = toCredit() ?: return null
    return DailyPhoto(
        title = (description ?: altDescription).orEmpty().trim(),
        credit = credit.photographer,
        thumbUrl = thumb,
        imageUrl = original,
        unsplash = credit,
    )
}

private fun UnsplashPhoto.toCredit(): UnsplashCredit? {
    val name = user?.name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val profile = user.links?.html?.takeIf { isHttpsOn(it, UNSPLASH_SITE_HOST) } ?: return null
    val photoId = id?.takeIf { PHOTO_ID.matches(it) } ?: return null
    val page = links?.html?.takeIf { isHttpsOn(it, UNSPLASH_SITE_HOST) }?.withQuery(UTM)
    return UnsplashCredit(photographer = name, profileUrl = profile.withQuery(UTM), photoId = photoId, photoUrl = page)
}
