package com.pourista.ui.history

import com.pourista.data.model.BrewRecord

/** Старые записи без весов содержат ряд нулей: наличие точек ещё не означает измерения. */
internal fun BrewRecord.hasChartData(): Boolean =
    weightSeries.size > 1 && weightSeries.all { it.isFinite() } &&
        (recipeChart || weightSeries.any { it > 0f })

internal fun BrewRecord.hasFlowChartData(): Boolean =
    flowSeries.size > 1 && flowSeries.all { it.isFinite() }

/** All charts for a saved brew span its timer, even if samples were missed between readings. */
internal val BrewRecord.chartDurationSec: Int
    get() = if (elapsedMs > 0) {
        (elapsedMs / 1000L).coerceAtMost(Int.MAX_VALUE / 2L).toInt()
    } else {
        // Older backups may contain samples without an elapsed time.
        maxOf(weightSeries.lastIndex, flowSeries.lastIndex, 0)
    }
