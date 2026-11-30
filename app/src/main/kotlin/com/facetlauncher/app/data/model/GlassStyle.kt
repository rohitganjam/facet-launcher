package com.facetlauncher.app.data.model

import androidx.annotation.StringRes
import com.facetlauncher.app.R

/** The frosted-glass panel behind a Home component; [OFF] draws none. Each component (dock, apps list items, calendar, media row) has its own. */
enum class GlassStyle(@param:StringRes val displayNameRes: Int) {
    OFF(R.string.glass_style_off),

    /** A soft white wash, brighter at the top, with a hairline edge. */
    FROST(R.string.glass_style_frost),

    /** A blurred dark tint with a faint rim; the best contrast for text on any wallpaper. */
    DARK_FROST(R.string.glass_style_dark_frost),

    /** An almost clear fill with a bright diagonal edge. */
    CLEAR_GLASS(R.string.glass_style_clear_glass),

    /** Clear glass under a dark wash: the wallpaper stays sharp, darker. */
    DARK_GLASS(R.string.glass_style_dark_glass),

    /** A strong white fill with an inner highlight along the top. */
    BRIGHT(R.string.glass_style_bright),

    /** Bright's counterpart for dark: a light blur, a darkened backdrop under a smoke wash, and a subtle rim. */
    DIM(R.string.glass_style_dim),

    /** The launcher accent colour as the wash. */
    ACCENT(R.string.glass_style_accent),

    /** Not glass: the theme's own surface at 60% opacity. Offered by widgets only. */
    THEME(R.string.glass_style_theme),

    /** Not glass: a light fill at 60% opacity whatever the theme. Offered by widgets only. */
    SOLID_LIGHT(R.string.glass_style_solid_light),

    /** Not glass: a dark fill at 60% opacity whatever the theme. Offered by widgets only. */
    SOLID_DARK(R.string.glass_style_solid_dark),
    ;

    /** `true` for the solid, non-glass fills, which only widgets offer. */
    val isSolid: Boolean get() = this == THEME || this == SOLID_LIGHT || this == SOLID_DARK

    companion object {
        /** What every glass picker offers: all but the solid fills. */
        val glassOnly: List<GlassStyle> = entries.filterNot { it.isSolid }
    }
}
