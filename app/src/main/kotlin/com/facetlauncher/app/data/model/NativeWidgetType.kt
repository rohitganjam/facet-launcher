package com.facetlauncher.app.data.model

/** A widget Facet draws itself, as opposed to one hosted from an installed app. Stored by name, so never rename a value. */
enum class NativeWidgetType {
    WEATHER, AGENDA, NOW_PLAYING,

    /** Today's steps against a goal. */
    STEPS,

    /** Screen-on time today. */
    SCREEN_TIME,

    /** Times the phone was unlocked today. */
    UNLOCKS,

    /** Glasses of water against a goal; a tap adds one. */
    WATER,

    /** The four activity numbers together. */
    PULSE;

    fun readsSteps() = this == STEPS || this == PULSE

    fun readsUsage() = this == SCREEN_TIME || this == UNLOCKS || this == PULSE

    fun readsWater() = this == WATER || this == PULSE
}
