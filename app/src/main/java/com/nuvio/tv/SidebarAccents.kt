package com.nuvio.tv

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Each main menu entry's own colour, picked by its icon. Null (the profile row, or anything new
 * from upstream) keeps Nuvio's normal colours.
 */
internal fun sidebarAccent(iconRes: Int?, icon: ImageVector?): Color? = when {
    icon == Icons.Default.Home -> Color(0xFFE8B84B)
    icon == Icons.Default.Explore -> Color(0xFFF59E5B)
    iconRes == R.raw.sidebar_search -> Color(0xFF4FD1C5)
    iconRes == R.raw.sidebar_library -> Color(0xFF7BD88F)
    icon == Icons.Default.LiveTv -> Color(0xFF5B9DF2)
    icon == Icons.Default.EmojiEvents -> Color(0xFFF2709C)
    icon == Icons.Default.VideoLibrary -> Color(0xFFB08AE8)
    icon == Icons.Default.RadioButtonChecked -> Color(0xFFFF7B72)
    iconRes == R.raw.sidebar_settings -> Color(0xFFC3C8D8)
    else -> null
}

/** Dark text and icons on a highlighted entry filled with its colour. */
internal val SidebarAccentInk = Color(0xFF0B1020)
