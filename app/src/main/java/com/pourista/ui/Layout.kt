package com.pourista.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pourista.ui.theme.AppTheme

@Composable
fun isWideLayout(): Boolean {
    val configuration = LocalConfiguration.current
    return if (AppTheme.isClassic) {
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    } else {
        configuration.screenWidthDp >= 840
    }
}

/** The width beyond which a line is uncomfortable to read: the list is kept inside it. */
val ReadableWidth: Dp = 720.dp

/**
 * The side padding of a list. On a narrow screen it is ordinary padding, on a wide one exactly
 * enough for the line not to stretch across the whole width of a tablet: reading it by eye would
 * then be impossible.
 */
@Composable
fun listSidePadding(minimum: Dp = 16.dp): Dp {
    val rail = if (!AppTheme.isClassic && isWideLayout()) 80.dp else 0.dp
    val width = LocalConfiguration.current.screenWidthDp.dp - rail
    return maxOf(minimum, (width - ReadableWidth) / 2)
}
