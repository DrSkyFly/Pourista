package com.pourista.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val defaults = Typography()

/** Табличные цифры сохраняют положение показаний при смене веса и времени. */
private const val TabularFigures = "tnum"

/** Единая шкала: действие, показатель и подпись имеют разную визуальную силу. */
val FutulaTypography = Typography(
    displayLarge = defaults.displayLarge.copy(
        fontWeight = FontWeight.Medium,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = TabularFigures,
    ),
    displayMedium = defaults.displayMedium.copy(
        fontWeight = FontWeight.Medium,
        letterSpacing = (-1).sp,
        fontFeatureSettings = TabularFigures,
    ),
    displaySmall = defaults.displaySmall.copy(
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.75).sp,
        fontFeatureSettings = TabularFigures,
    ),
    headlineLarge = defaults.headlineLarge.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.7).sp,
        fontFeatureSettings = TabularFigures,
    ),
    headlineMedium = defaults.headlineMedium.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = TabularFigures,
    ),
    headlineSmall = defaults.headlineSmall.copy(
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = TabularFigures,
    ),
    titleLarge = defaults.titleLarge.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = defaults.titleMedium.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    titleSmall = defaults.titleSmall.copy(
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
    ),
    bodyLarge = defaults.bodyLarge.copy(letterSpacing = 0.sp),
    bodyMedium = defaults.bodyMedium.copy(letterSpacing = 0.sp),
    bodySmall = defaults.bodySmall.copy(letterSpacing = 0.1.sp),
    labelLarge = defaults.labelLarge.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
        fontFeatureSettings = TabularFigures,
    ),
    labelMedium = defaults.labelMedium.copy(
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = TabularFigures,
    ),
    labelSmall = defaults.labelSmall.copy(
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = TabularFigures,
    ),
)

/** Основное показание читается с расстояния и сохраняет чёткие штрихи в тёмной теме. */
val WeightReadoutStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Medium,
    fontSize = 72.sp,
    lineHeight = 78.sp,
    letterSpacing = (-2).sp,
    fontFeatureSettings = TabularFigures,
)

val CompactReadoutStyle = WeightReadoutStyle.copy(
    fontSize = 56.sp,
    lineHeight = 62.sp,
    letterSpacing = (-1.5).sp,
)

/** Вторичные показатели сохраняют общий характер, не споря с основным весом. */
val MetricValueStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Medium,
    fontSize = 26.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.4).sp,
    fontFeatureSettings = TabularFigures,
)

internal val ClassicTypography = Typography(
    displayLarge = defaults.displayLarge.copy(fontFeatureSettings = TabularFigures),
    displayMedium = defaults.displayMedium.copy(fontFeatureSettings = TabularFigures),
    displaySmall = defaults.displaySmall.copy(fontFeatureSettings = TabularFigures),
    headlineLarge = defaults.headlineLarge.copy(fontFeatureSettings = TabularFigures),
    headlineMedium = defaults.headlineMedium.copy(fontFeatureSettings = TabularFigures),
    headlineSmall = defaults.headlineSmall.copy(fontFeatureSettings = TabularFigures),
    titleLarge = defaults.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = defaults.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = defaults.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = defaults.labelLarge.copy(fontWeight = FontWeight.Medium),
)

/** The main weight reading on the brew screen. */
internal val ClassicWeightReadoutStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Light,
    fontSize = 76.sp,
    lineHeight = 80.sp,
    letterSpacing = (-2).sp,
    fontFeatureSettings = TabularFigures,
)

/**
 * The same reading on the compact brew screen. It gives up a third of its height and stays the
 * largest figure there: the charts move up under it, and the weight is still read from arm's length.
 */
internal val ClassicCompactReadoutStyle = ClassicWeightReadoutStyle.copy(
    fontSize = 60.sp,
    lineHeight = 64.sp,
    letterSpacing = (-1.5).sp,
)

/** The timer and the secondary large values. */
internal val ClassicMetricValueStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Normal,
    fontSize = 30.sp,
    lineHeight = 34.sp,
    fontFeatureSettings = TabularFigures,
)
