package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class PopupLayoutMetrics(
    val maxWidth: Dp = 412.dp,
    val maxHeight: Dp = 915.dp
) {
    val isCompactWidth: Boolean get() = maxWidth < 360.dp
    val isVeryNarrowWidth: Boolean get() = maxWidth < 300.dp
    val isCompactHeight: Boolean get() = maxHeight < 520.dp
    val isVeryCompactHeight: Boolean get() = maxHeight < 380.dp

    val horizontalPadding: Dp get() = if (isVeryNarrowWidth) 8.dp else if (isCompactWidth) 11.dp else 16.dp
    val cardPadding: Dp get() = if (isVeryNarrowWidth) 10.dp else if (isCompactWidth) 12.dp else 16.dp
    val sectionSpacing: Dp get() = if (isCompactHeight) 10.dp else 16.dp
}

val LocalPopupMetrics = staticCompositionLocalOf { PopupLayoutMetrics() }
