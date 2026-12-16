package com.facetlauncher.app.ui.home.clock

import com.facetlauncher.app.ui.theme.LocalWallpaperContentDark
import androidx.compose.runtime.CompositionLocalProvider
import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import com.facetlauncher.app.ui.theme.LightContent
import com.facetlauncher.app.ui.theme.homeTextShadow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.data.model.WeatherIconStyle
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.ClockAlignment
import com.facetlauncher.app.data.model.ClockColorOption
import com.facetlauncher.app.data.model.ClockDateStyle
import com.facetlauncher.app.data.model.ClockFontOption
import com.facetlauncher.app.data.model.ClockTemplateId
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.ui.components.AppliedBadge
import com.facetlauncher.app.ui.components.ProvideFrozenGlass
import com.facetlauncher.app.ui.components.LocalHomeClockArea
import com.facetlauncher.app.ui.components.rememberAreaTone
import com.facetlauncher.app.ui.components.SettingsScreenHeader
import com.facetlauncher.app.ui.components.CardDivider
import com.facetlauncher.app.ui.components.GlassBackgroundRow
import com.facetlauncher.app.ui.components.LabeledDropdownRow
import com.facetlauncher.app.ui.components.LocalSettingsRowInset
import com.facetlauncher.app.ui.components.SettingsCard
import com.facetlauncher.app.ui.components.StickyHeaderLayout
import com.facetlauncher.app.ui.home.CLOCK_PANEL_PADDING
import com.facetlauncher.app.ui.home.ClockPanel
import com.facetlauncher.app.ui.home.weather.WeatherIconKind
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Hairline
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.SurfaceContainer
import com.facetlauncher.app.ui.theme.resolve
import com.facetlauncher.app.ui.theme.resolveOnFill
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Entry point for the launcher default (Settings' "Default clock style" row) and, with a `facetId` in the ViewModel's
 * `SavedStateHandle`, for a facet's own clock — real, persisted, actually applied to Home via
 * [com.facetlauncher.app.ui.home.ClockBlock].
 */
@Composable
fun ClockStyleGalleryRoute(
    onBack: () -> Unit,
    viewModel: ClockStyleGalleryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ClockStyleGalleryScreen(
        uiState = uiState,
        actions = ClockStyleGalleryActions(
            onTemplateSelect = viewModel::setClockTemplateId,
            onFontOptionChange = viewModel::setClockFontOption,
            onColorOptionChange = viewModel::setClockColorOption,
            onAccentColorOptionChange = viewModel::setClockAccentColorOption,
            onUse24HourTimeChange = viewModel::setUse24HourTime,
            onShowMeridiemChange = viewModel::setClockShowMeridiem,
            onDateStyleChange = viewModel::setClockDateStyle,
            onGlassChange = viewModel::setClockGlass,
            onResetClockPosition = viewModel::resetClockPosition,
        ),
        onBack = onBack,
    )
}

/** What the clock style screen's controls do. */
internal class ClockStyleGalleryActions(
    val onTemplateSelect: (ClockTemplateId) -> Unit = {},
    val onFontOptionChange: (ClockFontOption) -> Unit = {},
    val onColorOptionChange: (ClockColorOption) -> Unit = {},
    val onAccentColorOptionChange: (ClockColorOption) -> Unit = {},
    val onUse24HourTimeChange: (Boolean) -> Unit = {},
    val onShowMeridiemChange: (Boolean) -> Unit = {},
    val onDateStyleChange: (ClockDateStyle) -> Unit = {},
    val onGlassChange: (GlassStyle) -> Unit = {},
    val onResetClockPosition: () -> Unit = {},
)

/**
 * Stateless clock-style picker. Order: every [ClockTemplateId] as its own selectable card in a horizontally scrolling row under its hints
 * (tapping one selects it and gives it an [Accent] border), then the clock's background, font, color, time and date controls.
 */
@Composable
private fun ClockStyleGalleryScreen(
    uiState: ClockStyleGalleryUiState,
    actions: ClockStyleGalleryActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controlsEnabled = true
    val sample = rememberClockPreviewSample(uiState.showWeather, uiState.weatherIconStyle)
    val holes = remember { CardHoles() }
    val listState = rememberLazyListState()
    val rowScroll = rememberScrollState()
    val cardShape = MaterialTheme.shapes.medium
    val scroll = { listState.firstVisibleItemIndex + listState.firstVisibleItemScrollOffset + rowScroll.value }

    StickyHeaderLayout(
        modifier = modifier,
        header = { SettingsScreenHeader(title = stringResource(R.string.settings_clock_calendar_title), onBack = onBack) },
        content = { headerHeight ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .fillAroundCards(holes, SurfaceContainer, cardShape, scroll)
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .onPlaced { holes.viewport = it }
                    .testTag("clock_style_gallery_list"),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = headerHeight + 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item {
                    // The cards scroll sideways over the wallpaper: their glass is a picture built once, not a blur redone every frame.
                    ProvideFrozenGlass(uiState.glass, scroll) { TemplateCarousel(uiState, controlsEnabled, sample, rowScroll, holes, actions.onTemplateSelect) }
                }
                item { SectionLabel(R.string.clock_style_clock_section) }
                item { ClockStyleCard(uiState, controlsEnabled, actions) }
                item { SectionLabel(R.string.clock_style_position_section) }
                item {
                    SettingsCard(fullBleedRows = true) {
                        ClockPositionResetRow(onClick = actions.onResetClockPosition)
                    }
                }
            }
        },
    )
}

/** Where the template cards are, so the screen's fill can leave the wallpaper showing through each one. */
private class CardHoles {
    var outer: LayoutCoordinates? = null
    var viewport: LayoutCoordinates? = null
    val cards = mutableMapOf<ClockTemplateId, LayoutCoordinates>()
    var version by mutableIntStateOf(0)
}

/**
 * Fills with [color] everywhere but the template cards. Card positions are read at draw time, and [scroll] reads the scroll
 * offsets so the holes are redrawn in the same frame the cards move.
 */
private fun Modifier.fillAroundCards(holes: CardHoles, color: Color, shape: Shape, scroll: () -> Int): Modifier =
    onPlaced { holes.outer = it }.drawBehind {
        scroll()
        holes.version
        val outer = holes.outer?.takeIf { it.isAttached }
        val viewport = holes.viewport?.takeIf { it.isAttached }
        if (outer == null || viewport == null) {
            drawRect(color)
            return@drawBehind
        }
        val cards = Path()
        holes.cards.values.filter { it.isAttached }.forEach { card ->
            val bounds = outer.localBoundingBoxOf(card, clipBounds = false)
            cards.addPath(Path().apply { addOutline(shape.createOutline(bounds.size, layoutDirection, this@drawBehind)) }, bounds.topLeft)
        }
        val visible = Path().apply { op(cards, Path().apply { addRect(outer.localBoundingBoxOf(viewport, clipBounds = false)) }, PathOperation.Intersect) }
        clipPath(visible, ClipOp.Difference) { drawRect(color) }
    }

@Composable
private fun SectionLabel(@StringRes textRes: Int) {
    Text(text = stringResource(textRes), style = MaterialTheme.typography.labelSmall, color = Muted)
}

@Composable
private fun TemplateHints() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = stringResource(R.string.clock_style_tap_to_select), style = MaterialTheme.typography.labelSmall, color = Muted)
        Text(text = stringResource(R.string.clock_style_long_press_hint), style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

/** The clock's background, then its font, colors, time format and date style. */
@Composable
private fun ClockStyleCard(uiState: ClockStyleGalleryUiState, controlsEnabled: Boolean, actions: ClockStyleGalleryActions) {
    SettingsCard {
        GlassBackgroundRow(
            title = stringResource(R.string.clock_background),
            selected = uiState.glass,
            onSelect = actions.onGlassChange,
            enabled = controlsEnabled,
            testTag = "clock_glass_row",
            includeSolid = true,
        )
        CardDivider()
        LabeledDropdownRow(
            title = stringResource(R.string.clock_style_font_label),
            options = ClockFontOption.entries,
            selected = uiState.fontOption,
            label = { stringResource(it.displayNameRes) },
            onSelect = actions.onFontOptionChange,
            enabled = controlsEnabled,
            testTag = "clock_font_row",
        )
        CardDivider()
        LabeledDropdownRow(
            title = stringResource(R.string.clock_style_primary_font_color),
            options = ClockColorOption.entries,
            selected = uiState.colorOption,
            label = { stringResource(it.displayNameRes) },
            onSelect = actions.onColorOptionChange,
            enabled = controlsEnabled,
            testTag = "clock_color_row",
        )
        CardDivider()
        // Always visible, even for templates with no accent element in their design — per direct request, so picking
        // one isn't gated behind first scrolling down to an accent-using template and back up. It's simply inert for
        // a non-accent template, the way "Show meridiem" stays visible (dimmed) while 24-hour time is on.
        LabeledDropdownRow(
            title = stringResource(R.string.appearance_accent_color),
            options = ClockColorOption.entries,
            selected = uiState.accentColorOption,
            label = { stringResource(it.displayNameRes) },
            onSelect = actions.onAccentColorOptionChange,
            enabled = controlsEnabled,
            testTag = "clock_accent_color_row",
        )
        CardDivider()
        TimeFormatRows(uiState, controlsEnabled, actions)
        CardDivider()
        LabeledDropdownRow(
            title = stringResource(R.string.clock_style_date_style),
            options = ClockDateStyle.entries,
            selected = uiState.dateStyle,
            label = { stringResource(it.displayNameRes) },
            onSelect = actions.onDateStyleChange,
            enabled = controlsEnabled,
            testTag = "clock_date_style_row",
        )
    }
}

/** The 24-hour switch and, under it, the meridiem switch, which is dimmed and inert while 24-hour time is on. */
@Composable
private fun ColumnScope.TimeFormatRows(uiState: ClockStyleGalleryUiState, controlsEnabled: Boolean, actions: ClockStyleGalleryActions) {
    val use24HourTime = uiState.use24HourTime
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp).alpha(if (controlsEnabled) 1f else 0.4f),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(R.string.settings_time_format_24h), style = MaterialTheme.typography.bodyLarge, color = Ink)
        Switch(
            checked = use24HourTime,
            onCheckedChange = actions.onUse24HourTimeChange,
            enabled = controlsEnabled,
            modifier = Modifier.testTag("clock_use_24_hour_time_toggle"),
        )
    }
    CardDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp)
            .alpha(if (use24HourTime || !controlsEnabled) 0.4f else 1f),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(R.string.clock_style_show_meridiem), style = MaterialTheme.typography.bodyLarge, color = Ink)
        Switch(
            checked = uiState.showMeridiem && !use24HourTime,
            onCheckedChange = actions.onShowMeridiemChange,
            enabled = !use24HourTime && controlsEnabled,
            modifier = Modifier.testTag("clock_show_meridiem_toggle"),
        )
    }
}

/** Fixed sample values, so every card in the gallery shows its accessory row the same way and templates compare side by side. */
private class ClockPreviewSample(val now: LocalDateTime, val nextAlarmMillis: Long, val weather: ClockWeatherAccessory?)

private const val SAMPLE_BATTERY_PERCENT = 64

@Composable
private fun rememberClockPreviewSample(showWeather: Boolean, weatherIconStyle: WeatherIconStyle): ClockPreviewSample {
    val fixedClock = remember { Clock.fixed(Instant.parse("2026-08-27T21:05:00Z"), ZoneId.of("UTC")) }
    val now = remember { LocalDateTime.now(fixedClock) }
    // Against the real system zone, not the fixed UTC one: ClockDisplay formats nextAlarmMillis via ZoneId.systemDefault(),
    // the same as Home does.
    val nextAlarmMillis = remember { LocalDate.now().plusDays(1).atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val weather = if (showWeather) {
        remember(weatherIconStyle) { ClockWeatherAccessory(WeatherIconKind.PARTLY_SUN, "21°C", "21°C, Partly cloudy", onClick = {}, iconStyle = weatherIconStyle) }
    } else {
        null
    }
    return ClockPreviewSample(now, nextAlarmMillis, weather)
}

/** The most of the screen width a template card may take; a wider clock is scaled down to fit. */
private const val TEMPLATE_CARD_MAX_WIDTH_FRACTION = 0.6f
private val TemplateCardPadding = 16.dp
private val TemplateCardMinWidth = 140.dp

/** The hints, then every template in one horizontally scrolling row that runs to the screen edges. */
@Composable
private fun TemplateCarousel(
    uiState: ClockStyleGalleryUiState,
    controlsEnabled: Boolean,
    sample: ClockPreviewSample,
    rowScroll: ScrollState,
    holes: CardHoles,
    onTemplateSelect: (ClockTemplateId) -> Unit,
) {
    val cardMaxWidth = LocalConfiguration.current.screenWidthDp.dp * TEMPLATE_CARD_MAX_WIDTH_FRACTION
    val appliedCard = rememberAppliedCardCentring(uiState.loaded)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TemplateHints()
        // The list pads its sides; the row steps out of that padding so the cards scroll edge to edge.
        Box(modifier = Modifier.fullBleed(LIST_SIDE_PADDING).horizontalScroll(rowScroll).testTag("clock_template_row")) {
            EqualSizeRow(spacing = 12.dp, modifier = Modifier.padding(horizontal = LIST_SIDE_PADDING)) { measuring ->
                ClockTemplateId.entries.forEach { id ->
                    val placed = if (measuring) Modifier else Modifier.cardHole(holes, id)
                    ClockTemplateCard(
                        id, uiState, controlsEnabled, sample, cardMaxWidth, onTemplateSelect,
                        modifier = placed.then(if (id == uiState.templateId) appliedCard else Modifier),
                        tagged = !measuring,
                    )
                }
            }
        }
    }
}

private val LIST_SIDE_PADDING = 24.dp

/** Registers this card with [holes]; a card that has left the screen is skipped once its coordinates detach. */
private fun Modifier.cardHole(holes: CardHoles, id: ClockTemplateId): Modifier =
    onPlaced { holes.cards[id] = it }.onSizeChanged { holes.version++ }

/**
 * A modifier for the applied card that, once, when the gallery opens, scrolls the row so that card sits in the middle of the screen.
 * Later taps change which card is applied but never move the row under the finger.
 */
@Composable
private fun rememberAppliedCardCentring(loaded: Boolean): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val screenWidthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    // Only once the facet's real style is in: before that the applied card is the placeholder's, not the user's.
    LaunchedEffect(loaded) {
        if (!loaded) return@LaunchedEffect
        snapshotFlow { size }.first { it.width > 0 }
        withFrameNanos { }
        // Asking for a rect wider than the card, by the same margin each side, is what centres it.
        val margin = (screenWidthPx - size.width) / 2f
        requester.bringIntoView(Rect(-margin, 0f, size.width + margin, size.height.toFloat()))
    }
    return Modifier.bringIntoViewRequester(requester).onSizeChanged { size = it }
}

/**
 * Lays the cards out side by side, every one as wide and as tall as the largest, so the row moves evenly. A measure can only happen once per
 * child, so the cards are composed twice: once to find the largest (`measuring` is true, nothing in it is tagged) and once to show.
 */
@Composable
private fun EqualSizeRow(spacing: Dp, modifier: Modifier = Modifier, content: @Composable (measuring: Boolean) -> Unit) {
    SubcomposeLayout(modifier = modifier) { constraints ->
        val cards = { measuring: Boolean -> subcompose(measuring) { content(measuring) } }
        val natural = cards(true).map { it.measure(Constraints(maxWidth = Constraints.Infinity)) }
        val cellWidth = natural.maxOfOrNull { it.width } ?: 0
        val height = natural.maxOfOrNull { it.height } ?: 0
        val placeables = cards(false).map { it.measure(Constraints.fixed(cellWidth, height)) }
        val gap = spacing.roundToPx()
        val width = placeables.sumOf { it.width } + gap * (placeables.size - 1).coerceAtLeast(0)
        layout(width.coerceIn(constraints.minWidth, constraints.maxWidth), height) {
            var x = 0
            placeables.forEach { placeable ->
                placeable.place(x, 0)
                x += placeable.width + gap
            }
        }
    }
}

/** Widens this by [padding] on each side, so content inside a padded list can reach the screen edges. */
private fun Modifier.fullBleed(padding: Dp): Modifier = layout { measurable, constraints ->
    val extra = padding.roundToPx() * 2
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

/** A card's clock, scaled to fit [maxWidth], on the same background panel as Home's when the clock has one. */
@Composable
private fun TemplatePreview(glass: GlassStyle, maxWidth: Dp, tagged: Boolean, clock: @Composable () -> Unit) {
    if (glass == GlassStyle.OFF) {
        ScaleDownToFit(maxWidth = maxWidth, content = clock)
    } else {
        // Around the scaled clock, not scaled with it, so the panel's padding and corners are Home's.
        ClockPanel(style = glass, modifier = if (tagged) Modifier.testTag("clock_glass_panel") else Modifier) {
            ScaleDownToFit(maxWidth = maxWidth - CLOCK_PANEL_PADDING * 2, content = clock)
        }
    }
}

/** Draws [content] at its natural size, or scaled down from the top-left to fit [maxWidth] when it is wider. */
@Composable
private fun ScaleDownToFit(maxWidth: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, _ ->
        val placeable = measurables.single().measure(Constraints(maxWidth = Constraints.Infinity))
        val limit = maxWidth.roundToPx()
        val scale = if (placeable.width > limit) limit.toFloat() / placeable.width else 1f
        layout((placeable.width * scale).roundToInt(), (placeable.height * scale).roundToInt()) {
            placeable.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

/** One selectable template, see-through to the wallpaper: its name, a check while applied, and a live preview in the current style. */
@Composable
private fun ClockTemplateCard(
    id: ClockTemplateId,
    uiState: ClockStyleGalleryUiState,
    controlsEnabled: Boolean,
    sample: ClockPreviewSample,
    cardMaxWidth: Dp,
    onTemplateSelect: (ClockTemplateId) -> Unit,
    modifier: Modifier = Modifier,
    tagged: Boolean = true,
) {
    val selected = id == uiState.templateId
    val shape = MaterialTheme.shapes.medium
    // The clock takes its colours as Home would, from where Home's clock sits (else from this card).
    val tone = rememberAreaTone(uiState.glass, fixedArea = LocalHomeClockArea.current?.bounds)
    Column(
        modifier = Modifier
            // Not in the measuring copy, which is never placed.
            .then(if (tagged) modifier else Modifier)
            .widthIn(min = TemplateCardMinWidth, max = cardMaxWidth)
            .fillMaxHeight()
            .clip(shape)
            .border(width = if (selected) 2.dp else 1.dp, color = if (selected) Accent else Hairline, shape = shape)
            .clickable(enabled = controlsEnabled, onClick = { onTemplateSelect(id) })
            .alpha(if (controlsEnabled) 1f else 0.4f)
            .then(if (tagged) Modifier.testTag("clock_template_card_${id.name}") else Modifier)
            .padding(TemplateCardPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // On the wallpaper, so styled like Home's own text rather than the screen's.
            Text(
                text = stringResource(id.displayNameRes),
                style = MaterialTheme.typography.titleSmall.copy(shadow = homeTextShadow()),
                color = LightContent,
            )
            if (selected) AppliedBadge(ring = LightContent)
        }
        CompositionLocalProvider(LocalWallpaperContentDark provides tone.dark) {
            Box(modifier = tone.modifier) {
                TemplatePreview(uiState.glass, maxWidth = cardMaxWidth - TemplateCardPadding * 2, tagged = tagged) {
                    val textColor = uiState.colorOption.resolve()
                    ClockDisplay(
                        templateId = id,
                        fontOption = uiState.fontOption,
                        now = sample.now,
                        use24HourTime = uiState.use24HourTime,
                        showMeridiem = uiState.showMeridiem,
                        textColor = textColor,
                        mutedTextColor = textColor,
                        onFillTextColor = uiState.colorOption.resolveOnFill(),
                        onFillMutedTextColor = uiState.colorOption.resolveOnFill(),
                        accentColor = uiState.accentColorOption.resolve(),
                        dateStyle = uiState.dateStyle,
                        launcherFontOption = uiState.launcherFontOption,
                        clockAlignment = ClockAlignment.LEFT,
                        nextAlarmMillis = sample.nextAlarmMillis,
                        batteryPercent = SAMPLE_BATTERY_PERCENT,
                        isCharging = false,
                        weather = sample.weather,
                    )
                }
            }
        }
    }
}

/**
 * Direct one-tap action, no confirmation: the facet stops owning its clock placement and returns to the launcher's
 * fallback (a facet's placement is set on Home, never inherited by choice). Consistent with this screen's other
 * immediate-effect controls.
 */
@Composable
private fun ClockPositionResetRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("reset_clock_position_row")
            .padding(horizontal = LocalSettingsRowInset.current, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(R.string.clock_style_reset_position), style = MaterialTheme.typography.bodyLarge, color = Ink)
    }
}

@Preview(showBackground = true, heightDp = 3200)
@Composable
private fun ClockStyleGalleryScreenPreview() {
    FacetLauncherTheme {
        ClockStyleGalleryScreen(uiState = ClockStyleGalleryUiState(), actions = ClockStyleGalleryActions(), onBack = {})
    }
}
