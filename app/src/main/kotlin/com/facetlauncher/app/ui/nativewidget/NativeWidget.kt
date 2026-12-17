package com.facetlauncher.app.ui.nativewidget

import com.facetlauncher.app.ui.theme.LocalIsDarkTheme
import com.facetlauncher.app.ui.theme.LocalWidgetContentDark
import com.facetlauncher.app.data.model.WidgetTextTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.facetlauncher.app.data.model.NoteContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.data.model.NativeWidgetConfig
import com.facetlauncher.app.data.model.NativeWidgetRef
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.domain.WidgetTier
import com.facetlauncher.app.domain.tierFor
import com.facetlauncher.app.ui.components.LocalFrostLuma
import com.facetlauncher.app.ui.components.glassBackground
import com.facetlauncher.app.ui.components.rememberAreaTone

/** The inset around a widget's content, matching the 4dp padding hosted widgets get. */
private val CONTENT_INSET = 8.dp

/** Whether a native widget has settings to open: every one has at least its background. */
val NativeWidgetType.hasSettings: Boolean get() = true

@StringRes
fun NativeWidgetType.labelRes(): Int = when (this) {
    NativeWidgetType.WEATHER -> R.string.native_widget_weather
    NativeWidgetType.AGENDA -> R.string.native_widget_agenda
    NativeWidgetType.NOW_PLAYING -> R.string.native_widget_now_playing
    NativeWidgetType.STEPS -> R.string.native_widget_steps
    NativeWidgetType.SCREEN_TIME -> R.string.native_widget_screen_time
    NativeWidgetType.UNLOCKS -> R.string.native_widget_unlocks
    NativeWidgetType.WATER -> R.string.native_widget_water
    NativeWidgetType.PULSE -> R.string.native_widget_pulse
    NativeWidgetType.COUNTDOWN -> R.string.native_widget_countdown
    NativeWidgetType.NOTE -> R.string.native_widget_note
}

/**
 * A widget Facet draws itself, filling [size]. The Hub tile and the Home page both call this with the box they
 * have, and the layout follows from the box alone ([tierFor]), so a size gives the same widget on either.
 */
@Composable
fun NativeWidget(
    type: NativeWidgetType,
    size: DpSize,
    state: NativeWidgetState,
    actions: NativeWidgetActions,
    modifier: Modifier = Modifier,
    /** Which placed widget this is, so it reads its own settings and its taps say which one. */
    ref: NativeWidgetRef? = null,
) {
    val tier = type.tierFor(size.width.value.toInt(), size.height.value.toInt())
    val shownState = state.withOverride(ref?.let { state.overrides[it] })
    val openWeather = { actions.onOpenWeather(ref) }
    val glass = ref?.let { state.overrides[it]?.glass } ?: NativeWidgetConfig.DEFAULT_GLASS
    val frostTone = LocalFrostLuma.current?.let { rememberAreaTone(glass, luma = it) }
    val isDarkTheme = widgetContentIsDark(ref?.let { state.overrides[it]?.textTheme }, glass, frostTone?.dark)
    // Held out here: the editor follows the app's theme, not the light or dark the widget takes from what is behind it.
    var editingNote by rememberSaveable { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(size)
            .then(frostTone?.modifier ?: Modifier)
            .glassBackground(glass, MaterialTheme.shapes.large, sampleWallpaper = true)
            .testTag("native_widget_${type.name}"),
    ) {
        CompositionLocalProvider(LocalIsDarkTheme provides isDarkTheme) {
            Crossfade(targetState = tier, modifier = Modifier.fillMaxSize().padding(CONTENT_INSET), label = "nativeWidgetTier") { shown ->
                Box(modifier = Modifier.fillMaxSize().testTag("native_widget_tier_${shown.name}")) {
                    NativeWidgetContent(type, shown, size, shownState, actions, openWeather, { ref?.let(actions.onConfigure) }) {
                        if (it == null) editingNote = true else ref?.let { widget -> actions.onNoteChange(widget, it) }
                    }
                }
            }
        }
    }
    if (editingNote && ref != null) {
        NoteEditorSheet(note = shownState.note ?: NoteContent(), onChange = { actions.onNoteChange(ref, it) }, onDismiss = { editingNote = false })
    }
}

/**
 * Whether the widget draws light text. It follows what is behind its panel (Home's wallpaper, or a frosted backdrop as on the Hub), else the
 * theme; a widget can force either without touching the panel, and a fixed solid fill takes whichever tone reads on it.
 */
@Composable
private fun widgetContentIsDark(textTheme: WidgetTextTheme?, glass: GlassStyle, frostDark: Boolean?): Boolean = when {
    textTheme == WidgetTextTheme.LIGHT_TEXT -> true
    textTheme == WidgetTextTheme.DARK_TEXT -> false
    glass == GlassStyle.SOLID_LIGHT -> false
    glass == GlassStyle.SOLID_DARK -> true
    else -> LocalWidgetContentDark.current ?: frostDark ?: LocalIsDarkTheme.current
}

@Composable
private fun NativeWidgetContent(type: NativeWidgetType, tier: WidgetTier, size: DpSize, state: NativeWidgetState, actions: NativeWidgetActions, onOpenWeather: () -> Unit, onConfigure: () -> Unit,
    /** A Note's text: a new value to save, or `null` to open its editor. */
    onNote: (NoteContent?) -> Unit,
) {
    val inner = DpSize(size.width - CONTENT_INSET * 2, size.height - CONTENT_INSET * 2)
    when (type) {
        NativeWidgetType.WEATHER -> WeatherNativeWidget(tier, inner, state.weather, onOpenWeather, state.access.locationMissing, actions.onRequestLocationAccess)
        NativeWidgetType.AGENDA -> AgendaNativeWidget(tier, state.calendar, actions.onOpenEvent, state.access.calendarMissing, actions.onRequestCalendarAccess)
        NativeWidgetType.NOW_PLAYING -> NowPlayingNativeWidget(inner, state.media, actions.media, state.access.notificationsMissing, actions.onRequestNotificationAccess)
        NativeWidgetType.STEPS, NativeWidgetType.SCREEN_TIME, NativeWidgetType.UNLOCKS, NativeWidgetType.WATER, NativeWidgetType.PULSE ->
            ActivityNativeWidget(type, tier, inner, state, actions)
        NativeWidgetType.COUNTDOWN -> CountdownNativeWidget(tier, inner, state.countdown, onConfigure)
        NativeWidgetType.NOTE -> NoteNativeWidget(tier, state.note, onEdit = { onNote(null) }, onChange = { onNote(it) })
    }
}
