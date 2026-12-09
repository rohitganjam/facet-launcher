package com.facetlauncher.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted

/** A daily goal with minus and plus buttons either side of its value. */
@Composable
fun GoalStepperRow(
    title: String,
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    canDecrease: Boolean,
    canIncrease: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp).testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
        IconButton(onClick = onDecrease, enabled = canDecrease, modifier = Modifier.testTag("${testTag}_minus")) {
            Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.native_widget_goal_decrease), tint = if (canDecrease) Ink else Muted)
        }
        Text(text = value, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.testTag("${testTag}_value"))
        IconButton(onClick = onIncrease, enabled = canIncrease, modifier = Modifier.testTag("${testTag}_plus")) {
            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.native_widget_goal_increase), tint = if (canIncrease) Ink else Muted)
        }
    }
}
