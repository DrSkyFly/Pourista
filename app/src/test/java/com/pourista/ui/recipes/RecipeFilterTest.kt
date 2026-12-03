package com.pourista.ui.recipes

import com.pourista.data.model.Recipe
import org.junit.Assert.assertEquals
import org.junit.Test

class RecipeFilterTest {
    @Test
    fun `author originals stay in their own tab and a personal copy joins normal filters`() {
        val original = Recipe(
            id = 1, name = "Morning cup", brewer = "V60", doseGrams = 15f,
            waterGrams = 250f, waterTempC = 93, authorKey = "morning",
            lastUsedAt = 300L, isFavorite = true,
        )
        val personalCopy = original.copy(id = 2, authorKey = null, lastUsedAt = 100L)
        val recent = personalCopy.copy(id = 3, isFavorite = false, lastUsedAt = 200L)
        val recipes = listOf(original, personalCopy, recent)

        assertEquals(listOf(original), RecipeFilter.AUTHOR.select(recipes))
        assertEquals(listOf(personalCopy, recent), RecipeFilter.ALL.select(recipes))
        assertEquals(listOf(personalCopy), RecipeFilter.FAVORITES.select(recipes))
        assertEquals(listOf(recent, personalCopy), RecipeFilter.RECENT.select(recipes))
    }
}
