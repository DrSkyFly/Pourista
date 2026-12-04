package com.pourista.data.repo

import com.pourista.data.db.BrewDao
import com.pourista.data.db.BrewEntity
import com.pourista.data.db.BrewNotesEntity
import com.pourista.data.model.BrewNotes
import com.pourista.data.model.BrewRecord
import com.pourista.data.model.toDomain
import com.pourista.data.model.isBrewPhotoRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BrewRepository(private val dao: BrewDao) {

    fun observeBrews(query: String): Flow<List<BrewRecord>> {
        val source = if (query.isBlank()) {
            dao.observeBrews()
        } else {
            dao.searchBrews(query.trim().lowercase().escapedForLike())
        }
        return source.map { rows -> rows.map { it.toDomain() } }
    }

    fun observeBrew(id: Long): Flow<BrewRecord?> =
        dao.observeBrew(id).map { it?.toDomain() }

    suspend fun containsBrew(id: Long): Boolean = dao.containsBrew(id)

    fun observeBeans(): Flow<List<String>> = dao.observeBeans()

    fun observeRoasters(): Flow<List<String>> = dao.observeRoasters()

    fun observeGrinders(): Flow<List<String>> = dao.observeGrinders()

    suspend fun saveBrew(
        brewedAt: Long,
        doseGrams: Float,
        weightGrams: Float,
        elapsedMs: Long,
        weightSeries: List<Float>,
        flowSeries: List<Float>,
        flowRateAvg: Float,
        recipeId: Long?,
        recipeName: String?,
        notes: BrewNotes,
        recipeChart: Boolean = false,
        rating: Int? = null,
        photoRef: String? = null,
        id: Long = 0,
    ): Long {
        require(rating == null || rating in 1..5)
        require(photoRef == null || isBrewPhotoRef(photoRef))
        return dao.insertBrewWithNotes(
            brew = BrewEntity(
                id = id,
                brewedAt = brewedAt,
                doseGrams = doseGrams,
                weightGrams = weightGrams,
                elapsedMs = elapsedMs,
                flowRateAvg = flowRateAvg,
                weightSeries = weightSeries.joinToString(";"),
                flowSeries = flowSeries.joinToString(";"),
                recipeId = recipeId,
                recipeName = recipeName,
                recipeChart = recipeChart,
                rating = rating,
                photoRef = photoRef,
            ),
            notes = notes.toEntity(brewId = 0),
        )
    }

    suspend fun updateRating(brewId: Long, rating: Int?) {
        require(rating == null || rating in 1..5)
        check(dao.updateRating(brewId, rating) == 1) { "Brew no longer exists" }
    }

    suspend fun updatePhoto(brewId: Long, photoRef: String?): String? {
        require(photoRef == null || isBrewPhotoRef(photoRef))
        return dao.replacePhoto(brewId, photoRef)?.takeIf(::isBrewPhotoRef)
    }

    suspend fun photoReferences(): Set<String> = dao.photoReferences().filter(::isBrewPhotoRef).toSet()

    suspend fun updateNotes(brewId: Long, notes: BrewNotes) {
        val existing = dao.notesForBrew(brewId)
        if (existing == null) {
            dao.insertNotes(notes.toEntity(brewId))
        } else {
            dao.updateNotes(notes.toEntity(brewId).copy(id = existing.id))
        }
    }

    suspend fun deleteBrew(id: Long) = dao.deleteBrew(id)

    suspend fun deleteForUndo(id: Long): BrewRecord? = dao.deleteForUndo(id)?.toDomain()

    /** The whole history — for a backup. */
    suspend fun exportAll(): List<BrewRecord> = dao.allBrews().map { it.toDomain() }

    /**
     * Restoring from a backup. Duplicates are cut off by the time of the brew: a backup can
     * be loaded twice, and the history must not double. The link to the recipe is not
     * restored — on a new installation recipes have different ids, while the record carries
     * a name of its own, and the chart and the notes do not depend on it.
     */
    suspend fun restoreAll(records: List<BrewRecord>): Int {
        val known = dao.brewTimestamps().toMutableSet()
        var restored = 0
        records.forEach { record ->
            if (!known.add(record.brewedAt)) return@forEach
            insertRecord(record.copy(id = 0L, recipeId = null, photoRef = null))
            restored++
        }
        return restored
    }

    suspend fun restoreDeleted(record: BrewRecord) {
        require(record.id > 0)
        insertRecord(record)
    }

    private suspend fun insertRecord(record: BrewRecord) = saveBrew(
        id = record.id,
        brewedAt = record.brewedAt,
        doseGrams = record.doseGrams,
        weightGrams = record.weightGrams,
        elapsedMs = record.elapsedMs,
        weightSeries = record.weightSeries,
        flowSeries = record.flowSeries,
        flowRateAvg = record.flowRateAvg,
        recipeId = record.recipeId,
        recipeName = record.recipeName,
        notes = record.notes,
        recipeChart = record.recipeChart,
        rating = record.rating,
        photoRef = record.photoRef,
    )
}

/** %, _ and the escape itself steer LIKE; typed into a search they are just characters. */
private fun String.escapedForLike(): String =
    replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

private fun BrewNotes.toEntity(brewId: Long) = BrewNotesEntity(
    id = 0,
    brewId = brewId,
    bean = bean,
    roaster = roaster,
    grinder = grinder,
    grindSetting = grindSetting,
    filterName = filterName,
    brewer = brewer,
    waterTemp = waterTemp,
    note = extra,
)
