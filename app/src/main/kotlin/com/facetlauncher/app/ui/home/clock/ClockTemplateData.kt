package com.facetlauncher.app.ui.home.clock

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.facetlauncher.app.data.model.ClockDateStyle
import java.time.LocalDateTime
import java.util.Locale

/**
 * Everything every clock template reads, resolved once by [ClockDisplay]. Templates are extensions on
 * this, so a template names only what it uses and ignores the rest (e.g. a template with no date line
 * never reads [dateStyle]).
 */
@Immutable
internal data class ClockTemplateData(
    val now: LocalDateTime,
    val use24HourTime: Boolean,
    /** `null` when no AM/PM marker applies — see [ClockDisplay]. */
    val meridiem: String?,
    val locale: Locale,
    val family: FontFamily,
    val textColor: Color,
    val mutedTextColor: Color,
    val horizontalAlignment: Alignment.Horizontal,
    val dateStyle: ClockDateStyle,
    val accentColor: Color,
    val nextAlarmText: String?,
    val batteryPercent: Int?,
    val isCharging: Boolean,
    /** Whether the weather accessory is shown (the item itself comes through [LocalClockWeather]). */
    val hasWeather: Boolean = false,
    /** [textColor] for text on a fill the template paints itself, which the wallpaper does not decide. */
    val onFillTextColor: Color = textColor,
    val onFillMutedTextColor: Color = mutedTextColor,
) {
    /** Whether any of the alarm, battery and weather accessories is shown, so a template knows whether to lay out its accessory area at all. */
    val hasAccessories: Boolean get() = nextAlarmText != null || batteryPercent != null || hasWeather
}
