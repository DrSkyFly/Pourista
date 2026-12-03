package com.pourista.ui.history

import com.pourista.data.model.BrewRecord

/** Старые записи без весов содержат ряд нулей: наличие точек ещё не означает измерения. */
internal fun BrewRecord.hasChartData(): Boolean =
    weightSeries.size > 1 && weightSeries.all { it.isFinite() } &&
        (recipeChart || weightSeries.any { it > 0f })

internal fun BrewRecord.hasFlowChartData(): Boolean =
    flowSeries.size > 1 && flowSeries.all { it.isFinite() }
