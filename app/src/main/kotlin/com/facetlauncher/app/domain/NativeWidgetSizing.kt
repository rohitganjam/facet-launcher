package com.facetlauncher.app.domain

import com.facetlauncher.app.data.model.NativeWidgetType

/** How much a widget shows. The thresholds below are tuned to the sizes the Hub's cells can produce, but Home reaches the same tiers from a plain dp size. */
enum class WidgetTier { SMALL, MEDIUM, LARGE }

/** The Hub's span for a widget of [type] when it is added. */
data class WidgetSpan(val cols: Int, val rows: Int)

/** The Hub's cell and gap on a typical phone, used to turn spans into dp for Home's defaults. */
private const val NOMINAL_CELL_DP = 72
private const val NOMINAL_GAP_DP = 4

private fun spanDp(count: Int) = NOMINAL_CELL_DP * count + NOMINAL_GAP_DP * (count - 1)

/** The smallest span the Hub lets [type] shrink to: the smallest size at which its [WidgetTier.SMALL] layout still reads. */
fun NativeWidgetType.minSpan(): WidgetSpan = when (this) {
    NativeWidgetType.WEATHER -> WidgetSpan(1, 1)
    NativeWidgetType.AGENDA, NativeWidgetType.NOTE -> WidgetSpan(2, 1)
    NativeWidgetType.NOW_PLAYING -> WidgetSpan(1, 1)
    NativeWidgetType.STEPS, NativeWidgetType.SCREEN_TIME, NativeWidgetType.UNLOCKS, NativeWidgetType.WATER, NativeWidgetType.COUNTDOWN -> WidgetSpan(1, 1)
    NativeWidgetType.PULSE -> WidgetSpan(2, 2)
}

/** The span the Hub gives [type] when it is added. */
fun NativeWidgetType.defaultSpan(): WidgetSpan = when (this) {
    NativeWidgetType.WEATHER -> WidgetSpan(2, 2)
    NativeWidgetType.AGENDA -> WidgetSpan(3, 2)
    NativeWidgetType.NOW_PLAYING -> WidgetSpan(4, 1)
    NativeWidgetType.STEPS, NativeWidgetType.SCREEN_TIME, NativeWidgetType.UNLOCKS, NativeWidgetType.WATER, NativeWidgetType.COUNTDOWN, NativeWidgetType.NOTE -> WidgetSpan(2, 2)
    NativeWidgetType.PULSE -> WidgetSpan(4, 2)
}

/** The smallest Home size in dp: the minimum span's size on a nominal Hub grid. */
fun NativeWidgetType.minSizeDp(): Pair<Int, Int> = minSpan().let { spanDp(it.cols) to spanDp(it.rows) }

/** The Home size in dp before the user resizes: the default span's size on a nominal Hub grid. */
fun NativeWidgetType.defaultSizeDp(): Pair<Int, Int> = defaultSpan().let { spanDp(it.cols) to spanDp(it.rows) }

/** Whether [this] has settings of its own to offer at this size: Weather and Agenda from [WidgetTier.MEDIUM] up, since the small layouts show too little for a choice to matter; the widgets with a goal, Countdown (its date) and Now playing (its default player), always. */
fun NativeWidgetType.isConfigurable(widthDp: Int, heightDp: Int): Boolean = when (this) {
    NativeWidgetType.NOW_PLAYING, NativeWidgetType.STEPS, NativeWidgetType.WATER, NativeWidgetType.PULSE, NativeWidgetType.COUNTDOWN -> true
    // A new note opens nothing: it has no setting it needs before it is useful.
    NativeWidgetType.NOTE -> false
    else -> tierFor(widthDp, heightDp) != WidgetTier.SMALL
}

/** The layout [this] draws in a box of [widthDp] by [heightDp]; Hub tiles and Home pages both ask this, so a size gives the same layout on either. */
fun NativeWidgetType.tierFor(widthDp: Int, heightDp: Int): WidgetTier = when (this) {
    NativeWidgetType.WEATHER -> weatherTier(widthDp, heightDp)
    NativeWidgetType.AGENDA -> agendaTier(widthDp, heightDp)
    NativeWidgetType.NOTE -> noteTier(widthDp, heightDp)
    NativeWidgetType.NOW_PLAYING -> nowPlayingTier(widthDp, heightDp)
    NativeWidgetType.STEPS, NativeWidgetType.SCREEN_TIME, NativeWidgetType.UNLOCKS, NativeWidgetType.WATER, NativeWidgetType.COUNTDOWN -> activityTier(widthDp, heightDp)
    NativeWidgetType.PULSE -> if (widthDp >= 220) WidgetTier.LARGE else WidgetTier.SMALL
}

private fun weatherTier(w: Int, h: Int) = when {
    w >= 220 && h >= 140 -> WidgetTier.LARGE
    w >= 140 || h >= 140 -> WidgetTier.MEDIUM
    else -> WidgetTier.SMALL
}

/** A note shows its first line while short, what fits from a 2x2, and all of it, scrolling, when also wide. */
private fun noteTier(w: Int, h: Int) = when {
    w >= 220 && h >= 140 -> WidgetTier.LARGE
    h >= 140 -> WidgetTier.MEDIUM
    else -> WidgetTier.SMALL
}

private fun agendaTier(w: Int, h: Int) = when {
    w >= 220 && h >= 220 -> WidgetTier.LARGE
    h >= 140 -> WidgetTier.MEDIUM
    else -> WidgetTier.SMALL
}

/** The activity widgets: a number alone while small, a ring or bar from a 2×2, and a wider card with the goal line beside it. */
private fun activityTier(w: Int, h: Int) = when {
    w >= 220 && h >= 140 -> WidgetTier.LARGE
    w >= 140 && h >= 140 -> WidgetTier.MEDIUM
    else -> WidgetTier.SMALL
}

private fun nowPlayingTier(w: Int, h: Int) = when {
    w >= 300 && h >= 140 -> WidgetTier.LARGE
    w >= 220 || h >= 140 -> WidgetTier.MEDIUM
    else -> WidgetTier.SMALL
}

/** The Now playing layouts, chosen from the dp box the widget draws in (inside its inset) rather than from a [WidgetTier]. */
enum class NowPlayingLayout { TILE, COMPACT, STRIP, COVER_CARD, CARD, FULL }

fun nowPlayingLayoutFor(widthDp: Int, heightDp: Int): NowPlayingLayout = when {
    widthDp < COVER_CARD_MIN_INNER_DP -> NowPlayingLayout.TILE
    heightDp < COVER_CARD_MIN_INNER_DP -> if (widthDp < 190) NowPlayingLayout.COMPACT else NowPlayingLayout.STRIP
    heightDp >= 180 -> NowPlayingLayout.FULL
    widthDp < 200 -> NowPlayingLayout.COVER_CARD
    else -> NowPlayingLayout.CARD
}

/** A 2×2 is a cover card and a 1×1 a tile: 100dp inside the 8dp inset (116 outside) lets a 2×2 in down to a 320dp phone's 56dp cells, and keeps a 1×1 (80 outside at most) out. */
private const val COVER_CARD_MIN_INNER_DP = 100
