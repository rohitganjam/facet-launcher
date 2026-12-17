package com.facetlauncher.app.ui.nativewidget

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.CountdownSetting
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.domain.WidgetTier
import com.facetlauncher.app.ui.home.rememberTickingNow
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

/** A short box at least this wide sets the number beside the text rather than above it. */
private val SIDE_BY_SIDE_WIDTH = 120.dp

/** The days to the chosen date (or since it), with the note. Until a date is chosen, and on any tap, [onConfigure] opens its settings. */
@Composable
internal fun CountdownNativeWidget(tier: WidgetTier, size: DpSize, setting: CountdownSetting?, onConfigure: () -> Unit) {
    val clock = remember { Clock.systemDefaultZone() }
    val now by rememberTickingNow(clock)
    Box(
        modifier = Modifier.fillMaxSize().clickable(onClick = onConfigure).testTag("countdown_widget"),
        contentAlignment = Alignment.Center,
    ) {
        val date = setting?.date
        if (date == null) {
            Text(
                text = stringResource(R.string.native_widget_countdown_set),
                style = MaterialTheme.typography.labelMedium,
                color = Muted,
                textAlign = TextAlign.Center,
            )
            return@Box
        }
        Counting(tier, size, date, setting.note, now.toLocalDate())
    }
}

@Composable
private fun Counting(tier: WidgetTier, size: DpSize, date: LocalDate, note: String?, today: LocalDate) {
    val days = ChronoUnit.DAYS.between(today, date).toInt()
    val count = if (days == 0) stringResource(R.string.native_widget_countdown_today) else kotlin.math.abs(days).toString()
    val unit = when {
        days > 0 -> pluralStringResource(R.plurals.native_widget_countdown_days_left, days)
        days < 0 -> pluralStringResource(R.plurals.native_widget_countdown_days_ago, -days)
        else -> null
    }
    val locale = LocalConfiguration.current.locales[0]
    val dateText = remember(date, locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date) }
    val short = size.height < 100.dp
    when {
        tier == WidgetTier.LARGE -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            NumberAndUnit(count, unit, large = true)
            Column(modifier = Modifier.weight(1f, fill = false)) {
                if (note != null) NoteText(note, maxLines = 2, align = TextAlign.Start)
                Text(dateText, style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 1)
            }
        }
        short && size.width >= SIDE_BY_SIDE_WIDTH -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberAndUnit(count, unit, large = false)
            BesideText(note, dateText, Modifier.weight(1f, fill = false))
        }
        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NumberAndUnit(count, unit, large = tier == WidgetTier.MEDIUM)
            if (note != null && size.height >= 100.dp) NoteText(note, maxLines = if (tier == WidgetTier.MEDIUM) 2 else 1, align = TextAlign.Center)
        }
    }
}

/** Beside the number in a short box: the note, or the date when there is none, each in its own style. */
@Composable
private fun BesideText(note: String?, dateText: String, modifier: Modifier = Modifier) {
    Text(
        text = note ?: dateText,
        style = if (note != null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
        color = Ink,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun NumberAndUnit(count: String, unit: String?, large: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // "Today" is a word, so it takes a smaller style than a number to fit the same box.
        val style = when {
            unit == null -> if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleSmall
            large -> MaterialTheme.typography.displayMedium
            else -> MaterialTheme.typography.headlineSmall
        }
        Text(count, style = style, color = Accent, maxLines = 1)
        if (unit != null) Text(unit, style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 1)
    }
}

@Composable
private fun NoteText(note: String, maxLines: Int, align: TextAlign) {
    Text(
        text = note,
        style = MaterialTheme.typography.bodyLarge,
        color = Ink,
        textAlign = align,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Preview
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CountdownMediumPreview() = FacetLauncherTheme { NativeWidgetPreviewBox(NativeWidgetType.COUNTDOWN, 148, 148) }

@Preview
@Composable
private fun CountdownLargePreview() = FacetLauncherTheme { NativeWidgetPreviewBox(NativeWidgetType.COUNTDOWN, 300, 148) }
