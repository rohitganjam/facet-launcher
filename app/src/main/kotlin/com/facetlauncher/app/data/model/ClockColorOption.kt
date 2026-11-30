package com.facetlauncher.app.data.model

import androidx.annotation.StringRes
import com.facetlauncher.app.R

/**
 * A text color choice shared by the clock, calendar, and app-list/dock labels
 * ([LauncherSettings.appLabelColorOption]), independently pickable per surface. Lives in
 * `data/model` so it can be a real typed field on [LauncherSettings] — the actual
 * [androidx.compose.ui.graphics.Color] each option resolves to (`ui/theme/ClockColors.kt`'s
 * `ClockColorOption.resolve()`) stays in the UI layer, since [THEME] is theme(light/dark)-aware.
 *
 * [THEME] (the default) follows the theme: dark text in light theme, light text in dark theme.
 * [LIGHT] and [DARK] stay put, since Home text sits on a wallpaper that a theme change leaves alone.
 *
 * [ACCENT_PRIMARY]/[ACCENT_SECONDARY] both track Settings → Theme → Accent color's own two tonal
 * extremes (`ui/theme/Color.kt`'s `accentTonalExtremes()`) — the same "Basic colors" swatch pick,
 * or the wallpaper's own Material You tones when "Wallpaper colors" is selected there, rather than
 * a fixed color of their own. [ACCENT_PRIMARY] always matches the phone's current theme mode
 * (`ui/theme/ClockColors.kt`'s `resolve()` — effectively the same tone as [Accent] itself);
 * [ACCENT_SECONDARY] is deliberately the *other* tonal extreme, kept available as its own pickable
 * option for a user who prefers that specific tone regardless of theme (see chat history — an
 * earlier version pinned both options to a fixed light/dark tone rather than tracking the theme).
 * Whichever option is picked, the text gets `homeTextShadow()`'s dark shadow, plus a light edge when it is dark and neutral
 * (`homeTextOutlined`).
 */
enum class ClockColorOption(@param:StringRes val displayNameRes: Int) {
    THEME(R.string.clock_color_theme),
    LIGHT(R.string.clock_color_light),
    DARK(R.string.clock_color_dark),
    ACCENT_PRIMARY(R.string.clock_color_accent_primary),
    ACCENT_SECONDARY(R.string.clock_color_accent_secondary),
}
