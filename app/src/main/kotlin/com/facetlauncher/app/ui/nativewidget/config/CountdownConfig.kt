package com.facetlauncher.app.ui.nativewidget.config

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.CountdownSetting
import com.facetlauncher.app.data.model.NativeWidgetConfig
import com.facetlauncher.app.ui.components.DismissOnHomePress
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Hairline
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Surface
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MAX_NOTE_LENGTH = 40
private const val DAY_MILLIS = 86_400_000L

/** A Countdown's own note and date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CountdownConfig(config: NativeWidgetConfig, onConfigChange: (NativeWidgetConfig) -> Unit) {
    val setting = config.countdown ?: CountdownSetting()
    fun change(next: CountdownSetting) = onConfigChange(config.copy(countdown = next.takeUnless { it == CountdownSetting() }))
    // Held here while typing: the saved value comes back a moment later and would move the cursor.
    var note by rememberSaveable { mutableStateOf(setting.note.orEmpty()) }
    var picking by rememberSaveable { mutableStateOf(false) }

    Column {
        OutlinedTextField(
            value = note,
            onValueChange = {
                note = it.take(MAX_NOTE_LENGTH)
                change(setting.copy(note = note.ifBlank { null }))
            },
            label = { Text(stringResource(R.string.native_widget_countdown_note)) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Ink,
                unfocusedTextColor = Ink,
                focusedBorderColor = Accent,
                unfocusedBorderColor = Hairline,
                focusedLabelColor = Accent,
                unfocusedLabelColor = Muted,
                cursorColor = Accent,
            ),
            modifier = Modifier.fillMaxWidth().testTag("hub_widget_config_countdown_note"),
        )
        val locale = LocalConfiguration.current.locales[0]
        val dateText = setting.date?.let { remember(it, locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(it) } }
        Row(
            modifier = Modifier.fillMaxWidth().clickable { picking = true }.padding(vertical = 14.dp).testTag("hub_widget_config_countdown_date"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.native_widget_countdown_date), style = MaterialTheme.typography.bodyLarge, color = Ink)
            Text(dateText ?: stringResource(R.string.native_widget_countdown_set), style = MaterialTheme.typography.bodyLarge, color = Accent)
        }

        if (picking) {
            DismissOnHomePress { picking = false }
            // The picker works in UTC midnights, which are exactly epoch days.
            val state = rememberDatePickerState(initialSelectedDateMillis = setting.date?.toEpochDay()?.times(DAY_MILLIS))
            val colors = DatePickerDefaults.colors(
                containerColor = Surface,
                titleContentColor = Muted,
                headlineContentColor = Ink,
                weekdayContentColor = Muted,
                subheadContentColor = Muted,
                navigationContentColor = Ink,
                yearContentColor = Ink,
                currentYearContentColor = Accent,
                selectedYearContainerColor = Accent,
                dayContentColor = Ink,
                selectedDayContainerColor = Accent,
                todayContentColor = Accent,
                todayDateBorderColor = Accent,
                dividerColor = Hairline,
            )
            DatePickerDialog(
                onDismissRequest = { picking = false },
                confirmButton = {
                    TextActionButton(
                        text = stringResource(R.string.action_save),
                        onClick = {
                            state.selectedDateMillis?.let { change(setting.copy(note = note.ifBlank { null }, date = LocalDate.ofEpochDay(it / DAY_MILLIS))) }
                            picking = false
                        },
                        modifier = Modifier.testTag("countdown_date_save"),
                    )
                },
                dismissButton = { TextActionButton(text = stringResource(R.string.action_cancel), onClick = { picking = false }) },
                colors = colors,
            ) {
                DatePicker(state = state, colors = colors)
            }
        }
    }
}
