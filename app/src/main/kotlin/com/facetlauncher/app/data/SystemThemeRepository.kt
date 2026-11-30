package com.facetlauncher.app.data

import android.content.Context
import com.facetlauncher.app.data.model.isLauncherDark
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SystemThemeRepository @Inject constructor(@param:ApplicationContext private val context: Context) {
    /** Whether the launcher would be in dark theme under the stored `ThemeMode` name [themeMode]. */
    fun isLauncherDark(themeMode: String): Boolean = isLauncherDark(themeMode, context.isSystemDark())
}
