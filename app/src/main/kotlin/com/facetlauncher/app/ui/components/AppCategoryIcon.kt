package com.facetlauncher.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.ui.graphics.vector.ImageVector
import com.facetlauncher.app.data.model.AppCategory

/** The icon of a category, on the drawer's tabs and in the menu's Category list. */
internal fun AppCategory.icon(): ImageVector = when (this) {
    AppCategory.SOCIAL -> Icons.Outlined.People
    AppCategory.ENTERTAINMENT -> Icons.Outlined.PlayCircle
    AppCategory.PRODUCTIVITY -> Icons.Outlined.WorkOutline
    AppCategory.UTILITIES -> Icons.Outlined.Build
    AppCategory.SHOPPING -> Icons.Outlined.ShoppingCart
    AppCategory.OTHER -> Icons.Outlined.GridView
}
