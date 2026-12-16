package com.facetlauncher.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.contentColorFor

/** A filled accent disc with a check, ringed in [ring] so it stands out, marking the applied one of several choices. */
@Composable
fun AppliedBadge(ring: Color, modifier: Modifier = Modifier, contentDescription: String = stringResource(R.string.clock_style_applied)) {
    Box(
        modifier = modifier.size(22.dp).background(Accent, CircleShape).border(1.5.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Check, contentDescription = contentDescription, tint = contentColorFor(Accent), modifier = Modifier.size(14.dp))
    }
}
