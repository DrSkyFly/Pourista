package com.pourista.data.model

import com.pourista.data.db.BrewNotesEntity
import com.pourista.data.db.BrewWithNotes

data class BrewNotes(
    val bean: String? = null,
    val roaster: String? = null,
    val grinder: String? = null,
    val grindSetting: String? = null,
    /** Paper: "Hario", "Cafec Abaca". */
    val filterName: String? = null,
    val brewer: String? = null,
    val waterTemp: String? = null,
    val extra: String? = null,
) {
    val isEmpty: Boolean
        get() = listOf(bean, roaster, grinder, grindSetting, filterName, brewer, waterTemp, extra)
            .all { it.isNullOrBlank() }
}

/**
 * A brew from the history. The chart and its source are saved together so a brew can
 * be shared even after the original recipe is edited or deleted.
 */
data class BrewRecord(
    val id: Long,
    val brewedAt: Long,
    val doseGrams: Float,
    val weightGrams: Float,
    val elapsedMs: Long,
    val weightSeries: List<Float>,
    val flowSeries: List<Float>,
    val flowRateAvg: Float,
    val recipeId: Long?,
    val recipeName: String?,
    val notes: BrewNotes,
    val recipeChart: Boolean = false,
    val rating: Int? = null,
    /** Filename in app-private photo storage. */
    val photoRef: String? = null,
)

private val photoFilename = Regex("[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}\\.jpg")

fun isBrewPhotoRef(value: String): Boolean = photoFilename.matches(value)

private fun String.toSeries(): List<Float> =
    split(';').mapNotNull { it.trim().toFloatOrNull() }

fun BrewWithNotes.toDomain(): BrewRecord = BrewRecord(
    id = brew.id,
    brewedAt = brew.brewedAt,
    doseGrams = brew.doseGrams,
    weightGrams = brew.weightGrams,
    elapsedMs = brew.elapsedMs,
    weightSeries = brew.weightSeries.toSeries(),
    flowSeries = brew.flowSeries.toSeries(),
    flowRateAvg = brew.flowRateAvg,
    recipeId = brew.recipeId,
    recipeName = brew.recipeName,
    recipeChart = brew.recipeChart,
    rating = brew.rating?.takeIf { it in 1..5 },
    photoRef = brew.photoRef?.takeIf(::isBrewPhotoRef),
    notes = notes?.toDomain() ?: BrewNotes(),
)

fun BrewNotesEntity.toDomain(): BrewNotes = BrewNotes(
    bean = bean,
    roaster = roaster,
    grinder = grinder,
    grindSetting = grindSetting,
    filterName = filterName,
    brewer = brewer,
    waterTemp = waterTemp,
    extra = note,
)
