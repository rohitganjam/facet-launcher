package com.facetlauncher.app.data.model

/**
 * The removed "Theme inverted" choices, rewritten as the fixed colour they were showing: [isDark] is whether the launcher is in
 * dark theme at the moment of the rewrite, so nothing changes on screen. Every function leaves any other value alone.
 */
private const val LEGACY_INVERTED = "THEME_INVERTED"

/** A [ClockColorOption] name: inverted was dark text in dark theme and light text in light theme. */
fun upgradeInvertedTextColor(name: String, isDark: Boolean): String =
    if (name != LEGACY_INVERTED) name else (if (isDark) ClockColorOption.DARK else ClockColorOption.LIGHT).name

/** An [IconRenderMode] name, whose inverted modes all ended `_INVERTED`; follows [upgradeInvertedTextColor]. */
fun upgradeInvertedIconMode(name: String, isDark: Boolean): String {
    if (!name.endsWith("_INVERTED")) return name
    return name.removeSuffix("INVERTED") + (if (isDark) "DARK" else "LIGHT")
}

/** Whether the launcher is in dark theme for a stored [ThemeMode] name; anything but an explicit choice follows the phone. */
fun isLauncherDark(themeMode: String?, systemDark: Boolean): Boolean = when (themeMode) {
    ThemeMode.LIGHT.name -> false
    ThemeMode.DARK.name -> true
    else -> systemDark
}

/** The inverted solid fill was the theme's text colour, so it was light in dark theme: the opposite way round to text. */
private fun invertedFill(isDark: Boolean): GlassStyle = if (isDark) GlassStyle.SOLID_LIGHT else GlassStyle.SOLID_DARK

/** The exact text to swap inside a stored widget configuration (`NativeWidgetConfig.encode()`'s compact JSON). */
fun invertedWidgetConfigReplacements(isDark: Boolean): List<Pair<String, String>> {
    val text = upgradeInvertedTextColor(LEGACY_INVERTED, isDark)
    val fill = invertedFill(isDark).name
    return listOf("color" to text, "accentColor" to text, "glass" to fill, "calendarGlass" to fill)
        .map { (key, value) -> "\"$key\":\"$LEGACY_INVERTED\"" to "\"$key\":\"$value\"" }
}

fun upgradeInvertedWidgetConfig(encoded: String?, isDark: Boolean): String? =
    encoded?.let { invertedWidgetConfigReplacements(isDark).fold(it) { config, (old, new) -> config.replace(old, new) } }
