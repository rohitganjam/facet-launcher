package com.facetlauncher.app.data.dailyphotos

import android.content.Context
import android.util.Base64
import com.facetlauncher.app.BuildConfig
import com.google.android.gms.tasks.Task
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.StandardIntegrityManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * What the app puts in a Play Integrity token's request hash, so a token is good for one photo only: SHA-256 of its id in base64url without
 * padding. The proxy computes the same.
 */
internal fun integrityRequestHash(photoId: String): String =
    Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(photoId.toByteArray()), Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

/** A proof from Google Play that a report comes from our genuine app, for the proxy to check. */
interface IntegrityTokens {
    /** A token made for [photoId], or `null` when there is none to give (no Play services, offline, or not set up). */
    suspend fun tokenFor(photoId: String): String?
}

/** Play Integrity's standard requests. The token provider is prepared once and kept, which makes each later token quick. */
@Singleton
class PlayIntegrityTokens @Inject constructor(
    @ApplicationContext private val context: Context,
) : IntegrityTokens {
    private var provider: StandardIntegrityManager.StandardIntegrityTokenProvider? = null

    override suspend fun tokenFor(photoId: String): String? {
        val project = BuildConfig.PLAY_CLOUD_PROJECT_NUMBER
        if (project == 0L) return null
        return try {
            val tokenProvider = provider ?: prepare(project).also { provider = it }
            val request = StandardIntegrityManager.StandardIntegrityTokenRequest.builder().setRequestHash(integrityRequestHash(photoId)).build()
            tokenProvider.request(request).await().token()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun prepare(project: Long): StandardIntegrityManager.StandardIntegrityTokenProvider =
        IntegrityManagerFactory.createStandard(context)
            .prepareIntegrityToken(StandardIntegrityManager.PrepareIntegrityTokenRequest.builder().setCloudProjectNumber(project).build())
            .await()
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
}
