package com.facetlauncher.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.facetlauncher.app.data.di.IoDispatcher
import com.facetlauncher.app.data.model.MediaPlayerChoice
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The installed music apps: the ones that offer a media browser service, which is what a player declares to be controlled from outside. */
@Singleton
class MusicAppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    /** The music apps that can be opened, by name. */
    suspend fun musicApps(): List<MediaPlayerChoice> = withContext(ioDispatcher) {
        val manager = context.packageManager
        manager.queryIntentServices(Intent(MEDIA_BROWSER_SERVICE), PackageManager.GET_META_DATA)
            .mapNotNull { it.serviceInfo?.packageName }
            .distinct()
            .filter { manager.getLaunchIntentForPackage(it) != null }
            .mapNotNull { pkg ->
                runCatching { MediaPlayerChoice(pkg, manager.getApplicationLabel(manager.getApplicationInfo(pkg, 0)).toString()) }.getOrNull()
            }
            .sortedBy { it.label.lowercase() }
    }

    private companion object {
        const val MEDIA_BROWSER_SERVICE = "android.media.browse.MediaBrowserService"
    }
}
