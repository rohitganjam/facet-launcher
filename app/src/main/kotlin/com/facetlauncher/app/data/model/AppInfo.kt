package com.facetlauncher.app.data.model

import android.os.Process
import android.os.UserHandle
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * A single launchable app activity, as surfaced by `LauncherApps`. [userHandle] is the real
 * identity — the actual Android user this activity was enumerated from, used for launch routing,
 * Favorites/Dock/Folder dedup, and uninstall cleanup; [profile] is a display-only category
 * derived from it (see [AppProfile]'s own doc) and must never be used in place of [userHandle]
 * for any of those. `@Immutable`, not just a plain `data class` — [UserHandle] is a framework
 * type the Compose compiler can't infer stability for on its own, and this class is passed
 * through Compose pervasively (Home/Drawer/Dock rows).
 */
@Immutable
data class AppInfo(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: ImageBitmap?,
    /** The app's themed-icon layer's coverage (alpha only, small), or null when it ships none. */
    val monochromeIcon: ImageBitmap? = null,
    val profile: AppProfile = AppProfile.PERSONAL,
    val userHandle: UserHandle = Process.myUserHandle(),
    val firstInstallTime: Long = 0L,
    val lastUpdateTime: Long = 0L,
    /** [icon] came from the applied icon pack, which gives it its own shape, so it is drawn unclipped. */
    val iconFromPack: Boolean = false,
    /** `ApplicationInfo.category` as the developer declared it; -1 (`CATEGORY_UNDEFINED`) when the app declares none. */
    val systemCategory: Int = -1,
    /** The category the bundled app list gives this package, or null when it is not on it. */
    val bundledCategory: AppCategory? = null,
    /** A hidden app turned up by search, which is marked as one. Never set on the installed list itself. */
    val isHiddenResult: Boolean = false,
) {
    /** Unique per installed activity per user — a stable list/reorder key. The same app in a Work Profile shares its package and activity, so those two alone collide. */
    val listKey: String get() = "$packageName/$activityName/${userHandle.hashCode()}"
}

/**
 * This launcher's own `applicationId` (`app/build.gradle.kts`) — a real, installed, launchable
 * app like any other, but one that would never make sense to show in its own app lists (Home's
 * Recents/Most Used, the App Drawer): launching yourself from within yourself is meaningless.
 * A plain compile-time constant rather than reading it from `Context.packageName` — the
 * `data/`/`domain/` classes that need it ([LaunchHistoryRepository], [GetInstalledAppsUseCase])
 * would otherwise need `Context` injected purely to exclude one known, fixed string, and
 * [GetInstalledAppsUseCase] specifically isn't supposed to touch Android framework APIs at all.
 */
const val FACET_LAUNCHER_PACKAGE_NAME = "com.facetlauncher.app"
