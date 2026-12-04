package com.pourista.data.repo

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pourista.data.db.AppDatabase
import com.pourista.data.model.BrewNotes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrewRatingPhotoTest {
    @Test
    fun updateUndoAndRestoreRespectLocalPhotoOwnership() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = BrewRepository(db.brewDao())
            val id = repo.saveBrew(
                brewedAt = 100, doseGrams = 15f, weightGrams = 220f, elapsedMs = 60_000,
                weightSeries = listOf(0f, 220f), flowSeries = listOf(0f, 5f), flowRateAvg = 5f,
                recipeId = 12, recipeName = "V60", notes = BrewNotes(extra = "Morning"),
            )
            val firstPhoto = "00000000-0000-4000-8000-000000000001.jpg"
            val secondPhoto = "00000000-0000-4000-8000-000000000002.jpg"
            repo.updateRating(id, 4)
            assertNull(repo.updatePhoto(id, firstPhoto))
            assertEquals(firstPhoto, repo.updatePhoto(id, secondPhoto))
            assertTrue(runCatching { repo.updateRating(id, 6) }.isFailure)
            assertTrue(runCatching { repo.updatePhoto(id, "../invalid.jpg") }.isFailure)
            val saved = repo.observeBrew(id).first()!!
            assertEquals(4, saved.rating)
            assertEquals(secondPhoto, saved.photoRef)
            assertEquals(setOf(secondPhoto), repo.photoReferences())

            val deleted = requireNotNull(repo.deleteForUndo(id))
            assertEquals(saved, deleted)
            assertNull(repo.deleteForUndo(id))
            assertTrue(runCatching { repo.updatePhoto(id, firstPhoto) }.isFailure)
            repo.restoreDeleted(deleted)
            val undone = repo.exportAll().single()
            assertEquals(saved, undone)
            assertTrue(repo.containsBrew(id))
            assertEquals(secondPhoto, repo.updatePhoto(id, firstPhoto))
            repo.restoreDeleted(saved)
            assertEquals(firstPhoto, repo.observeBrew(id).first()!!.photoRef)

            repo.deleteBrew(undone.id)
            repo.restoreAll(listOf(saved))
            val portable = repo.exportAll().single()
            assertEquals(4, portable.rating)
            assertNull(portable.photoRef)
            assertNull(portable.recipeId)
            repo.updateRating(portable.id, null)
            assertNull(repo.exportAll().single().rating)
        } finally {
            db.close()
        }
    }
}
