package com.facetlauncher.app.ui.home.clock

import androidx.compose.foundation.clickable
import com.facetlauncher.app.ui.nativewidget.longPressFallback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.theme.homeIconShadow
import com.facetlauncher.app.ui.theme.homeTextShadow
import com.facetlauncher.app.ui.components.HomeText
import com.facetlauncher.app.ui.components.OnSolidFill

/**
 * The next-alarm accessory item: [AlarmClockIcon] plus its time, in [color]. Renders nothing when
 * [text] is `null` (no alarm set) — a true layout drop, not a hidden placeholder, so a caller's
 * `Row` collapses around whatever items are actually present.
 */
@Composable
fun AlarmAccessoryContent(
    text: String?,
    color: Color,
    family: FontFamily,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Medium,
    iconAtEnd: Boolean = false,
) {
    if (text == null) return
    IconAndText(
        modifier = modifier,
        iconAtEnd = iconAtEnd,
        icon = { AlarmClockIcon(tint = color, modifier = Modifier.size(ClockAccessoryIconSize).homeIconShadow(color)) },
        text = { HomeText(text = text, style = TextStyle(fontFamily = family, fontWeight = fontWeight, fontSize = fontSize, shadow = homeTextShadow()), color = color) },
    )
}

/** What tapping the battery item does (opens Settings > Battery); a local so the templates' accessory rows need no extra parameter. */
@Suppress("CompositionLocalAllowlist") // Read by every template's accessory row; threading it as a parameter would touch all of them.
internal val LocalBatteryClick = compositionLocalOf<() -> Unit> { {} }

/** What a long press on a tappable accessory does (opens the widget sheet); the accessories' own tap would otherwise swallow it. */
@Suppress("CompositionLocalAllowlist") // Same reason as LocalBatteryClick.
internal val LocalAccessoryLongPress = compositionLocalOf<() -> Unit> { {} }

/** An accessory's icon and its text side by side: the icon first, or after the text when [iconAtEnd] (a right-aligned layout). */
@Composable
internal fun IconAndText(icon: @Composable () -> Unit, text: @Composable () -> Unit, iconAtEnd: Boolean, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val first = if (iconAtEnd) text else icon
        val second = if (iconAtEnd) icon else text
        first()
        second()
    }
}

/**
 * The battery accessory item: [BatteryIcon] plus a bare percentage, always in [mutedColor] — only
 * the icon's own glyph (see [batteryIconState]) changes with [isCharging]/[percent], not the
 * color of either the icon or the text — battery deliberately has a flat, un-accented look. Renders nothing when [percent] is `null` — same true-drop
 * behavior as [AlarmAccessoryContent].
 */
@Composable
fun BatteryAccessoryContent(
    percent: Int?,
    isCharging: Boolean,
    mutedColor: Color,
    family: FontFamily,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Medium,
    iconAtEnd: Boolean = false,
) {
    if (percent == null) return
    IconAndText(
        modifier = modifier.longPressFallback(LocalAccessoryLongPress.current).clickable(role = Role.Button, onClick = LocalBatteryClick.current),
        iconAtEnd = iconAtEnd,
        icon = { BatteryIcon(tint = mutedColor, state = batteryIconState(percent, isCharging), modifier = Modifier.size(BatteryIconSize).homeIconShadow(mutedColor)) },
        text = { HomeText(text = stringResource(R.string.percent_format, percent), style = TextStyle(fontFamily = family, fontWeight = fontWeight, fontSize = fontSize, shadow = homeTextShadow()), color = mutedColor) },
    )
}

/** What sits between two items of an accessory row. */
internal sealed interface AccessorySeparator {
    /** The middot every plain row uses. */
    data object Dot : AccessorySeparator

    data object None : AccessorySeparator

    /** A template's own mark (a rule, a colon, a square). */
    class Custom(val content: @Composable () -> Unit) : AccessorySeparator
}

/**
 * How a template wants its accessory row laid out; the items, their order (alarm, battery, weather, then the activity items) and
 * their wrapping are the same for every template. [itemModifier] is a pill, cell or band around each item; [alarmModifier] and
 * [alarmColor] set the alarm apart (an accent chip, an accent colour), and [alarmOnSolid] draws it on that solid fill. [spread]
 * spaces the items between the edges instead of side by side. [vertical] stacks them one per line, aligned by [horizontalAlignment], with each icon after its text when [iconAtEnd]. [twoColumns] stacks them in two aligned columns, filled row by row, with [spacing] between the columns (separators are not drawn).
 */
@Immutable
internal data class AccessoryRowStyle(
    val separator: AccessorySeparator = AccessorySeparator.Dot,
    val itemModifier: Modifier = Modifier,
    val alarmModifier: Modifier? = null,
    val alarmColor: Color? = null,
    val alarmOnSolid: Boolean = false,
    val spacing: Dp = 8.dp,
    val lineSpacing: Dp = 4.dp,
    val spread: Boolean = false,
    val vertical: Boolean = false,
    val twoColumns: Boolean = false,
    val horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    val iconAtEnd: Boolean = false,
)

/**
 * The accessory line every template ends with: the alarm, the battery, the weather and the activity items, in that order, wrapping
 * onto a new line when they do not fit, laid out as [style] says (a middot between items by default). Renders nothing when
 * there is nothing to show.
 */
@Composable
fun ClockAccessoryRow(
    nextAlarmText: String?,
    batteryPercent: Int?,
    isCharging: Boolean,
    family: FontFamily,
    mutedColor: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Medium,
) = ClockAccessoryRow(nextAlarmText, batteryPercent, isCharging, family, mutedColor, AccessoryRowStyle(), modifier, fontSize, fontWeight)

@Composable
internal fun ClockAccessoryRow(
    nextAlarmText: String?,
    batteryPercent: Int?,
    isCharging: Boolean,
    family: FontFamily,
    mutedColor: Color,
    style: AccessoryRowStyle,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Medium,
) {
    val items = accessoryItems(nextAlarmText, batteryPercent, isCharging, family, mutedColor, style, fontSize, fontWeight, LocalClockWeather.current, LocalClockExtraAccessories.current)
    if (items.isEmpty()) return
    val content = @Composable {
        items.forEachIndexed { index, item ->
            if (index > 0) AccessorySeparatorContent(style.separator, family, fontWeight, fontSize, mutedColor)
            // Spread rows keep at least [spacing] between items when they only just fit
            if (style.spread && index > 0) Box(Modifier.padding(start = style.spacing)) { item() } else item()
        }
    }
    if (style.twoColumns) {
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(style.spacing)) {
            listOf(0, 1).forEach { column ->
                Column(horizontalAlignment = style.horizontalAlignment, verticalArrangement = Arrangement.spacedBy(style.lineSpacing)) {
                    items.filterIndexed { index, _ -> index % 2 == column }.forEach { it() }
                }
            }
        }
    } else if (style.vertical) {
        Column(modifier = modifier, horizontalAlignment = style.horizontalAlignment, verticalArrangement = Arrangement.spacedBy(style.lineSpacing)) { content() }
    } else {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = if (style.spread) Arrangement.SpaceBetween else Arrangement.spacedBy(style.spacing),
            verticalArrangement = Arrangement.spacedBy(style.lineSpacing),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

private fun accessoryItems(
    nextAlarmText: String?,
    batteryPercent: Int?,
    isCharging: Boolean,
    family: FontFamily,
    mutedColor: Color,
    style: AccessoryRowStyle,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    weather: ClockWeatherAccessory?,
    extras: List<ClockExtraAccessory>,
): List<@Composable () -> Unit> = buildList {
    if (nextAlarmText != null) add { AlarmItem(nextAlarmText, style.alarmColor ?: mutedColor, family, style, fontSize, fontWeight) }
    if (batteryPercent != null) add { BatteryAccessoryContent(batteryPercent, isCharging, mutedColor, family, style.itemModifier, fontSize, fontWeight, style.iconAtEnd) }
    if (weather != null) add { WeatherAccessoryContent(mutedColor, family, style.itemModifier, fontSize, fontWeight, style.iconAtEnd) }
    extras.forEach { extra -> add { ExtraAccessoryItem(extra, mutedColor, family, style.itemModifier, fontSize, fontWeight, style.iconAtEnd) } }
}

@Composable
private fun AlarmItem(text: String, color: Color, family: FontFamily, style: AccessoryRowStyle, fontSize: TextUnit, fontWeight: FontWeight) {
    val alarm = @Composable { AlarmAccessoryContent(text, color, family, style.alarmModifier ?: style.itemModifier, fontSize, fontWeight, style.iconAtEnd) }
    if (style.alarmOnSolid) OnSolidFill { alarm() } else alarm()
}

@Composable
private fun AccessorySeparatorContent(separator: AccessorySeparator, family: FontFamily, fontWeight: FontWeight, fontSize: TextUnit, color: Color) {
    when (separator) {
        AccessorySeparator.Dot -> AccessoryDot(family, fontWeight, fontSize, color)
        AccessorySeparator.None -> Unit
        is AccessorySeparator.Custom -> separator.content()
    }
}

@Composable
internal fun AccessoryDot(family: FontFamily, fontWeight: FontWeight, fontSize: TextUnit, color: Color) {
    HomeText(text = stringResource(R.string.clock_accessory_separator_dot), style = TextStyle(fontFamily = family, fontWeight = fontWeight, fontSize = fontSize, shadow = homeTextShadow()), color = color)
}
