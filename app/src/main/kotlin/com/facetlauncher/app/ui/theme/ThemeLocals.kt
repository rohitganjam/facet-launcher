package com.facetlauncher.app.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.facetlauncher.app.data.icon.StyledIconCache
import com.facetlauncher.app.data.model.IconRenderMode
import com.facetlauncher.app.data.model.IconShape
import com.facetlauncher.app.data.model.WallpaperAccentRole
import com.facetlauncher.app.data.model.WallpaperPalette

/**
 * Whether the app is currently rendering dark — resolved once by [FacetLauncherTheme] from
 * [com.facetlauncher.app.data.model.ThemeMode] (an explicit Light/Dark override, or System
 * following [androidx.compose.foundation.isSystemInDarkTheme]) and read from here by every
 * color in `Color.kt` instead of each calling `isSystemInDarkTheme()` itself, so the in-app
 * override actually takes effect everywhere a color is used.
 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/** Whether the wallpaper behind this content calls for light text; `null` where the theme decides. */
val LocalWallpaperContentDark = compositionLocalOf<Boolean?> { null }

/** Android's one answer for the whole system wallpaper, for when there is no copy to judge; `null` where it cannot say. */
val LocalSystemWallpaperDark = compositionLocalOf<Boolean?> { null }

/** The same for a Facet widget on Home, judged through its own panel; its text follows it while its "Text colour" is automatic. */
val LocalWidgetContentDark = compositionLocalOf<Boolean?> { null }

/**
 * F11's accent-source settings, provided once at the root by [FacetLauncherTheme] so [Accent]
 * (a plain top-level color, not a composable parameter) can read them without every call site
 * threading them through. Defaults here (Material You on, no custom pick) only apply to
 * previews/tests that render without going through [FacetLauncherTheme] explicitly.
 */
val LocalAccentFromSystem = staticCompositionLocalOf { true }
val LocalCustomAccentSwatch = compositionLocalOf<AccentSwatch?> { null }

/** Which wallpaper-derived tonal role [Accent] resolves to when [LocalAccentFromSystem] is `true` — see [WallpaperAccentRole]. */
val LocalWallpaperAccentRole = staticCompositionLocalOf { WallpaperAccentRole.PRIMARY }

/**
 * Bumped by [FacetLauncherTheme] on every `ON_RESUME` so [Accent]'s dynamic-color lookup re-reads
 * the OS's current wallpaper-derived palette instead of trusting a value cached from whenever the
 * Activity was first composed. Needed because Facet, as the Home app, is almost always *resumed*
 * rather than freshly launched — without this, a wallpaper/theme-palette change made in system
 * Settings would only show up in Facet after a full force-stop, not just returning to Home (see
 * chat history).
 */
val LocalDynamicColorRefreshSignal = staticCompositionLocalOf { 0 }

/** Facet's own Material You palette for the wallpaper (see `WallpaperPaletteRepository`); `null` falls back to the system's. */
val LocalWallpaperPalette = staticCompositionLocalOf<WallpaperPalette?> { null }

/**
 * F11's global icon-rendering mode, provided once at the root by [FacetLauncherTheme] so
 * [com.facetlauncher.app.ui.components.AppIcon] — called from a dozen+ surfaces (Home, Drawer,
 * Dock, context menu, pickers) — can read it without every call site threading it through.
 */
val LocalIconRenderMode = staticCompositionLocalOf { IconRenderMode.SYSTEM_DEFAULT }

/** Global app-icon outline, provided alongside [LocalIconRenderMode] for the same reason. */
val LocalIconShape = staticCompositionLocalOf { IconOutline(IconShape.SQUIRCLE) }

/** The icon outline, and whether it also clips an icon pack's own icons, which otherwise keep the pack's shape. */
data class IconOutline(val shape: IconShape, val clipsPackIcons: Boolean = false)

/** Settings → Appearance → Icons → Icon size, as a factor (1 = 100%); see `AppIconSize.scaled`. */
val LocalIconScale = staticCompositionLocalOf { 1f }

/** Makes the glyph and outline icon pictures; the root provides the app-wide one, a bare one serves previews and tests. */
val LocalStyledIconCache = staticCompositionLocalOf { StyledIconCache() }
