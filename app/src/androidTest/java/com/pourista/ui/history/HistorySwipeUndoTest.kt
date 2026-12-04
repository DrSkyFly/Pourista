package com.pourista.ui.history

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pourista.R
import com.pourista.appContainer
import com.pourista.data.model.BrewNotes
import com.pourista.ui.theme.PouristaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HistorySwipeUndoTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun undoRestoresATappableCardThatCanBeSwipedAgain() {
        val container = compose.activity.appContainer
        val undo = compose.activity.getString(R.string.action_undo)
        val filter = "undo-" + System.nanoTime()
        val name = "Test pour " + filter
        val id = runBlocking {
            container.brews.saveBrew(
                brewedAt = System.currentTimeMillis(), doseGrams = 15f, weightGrams = 250f,
                elapsedMs = 60_000L, weightSeries = emptyList(), flowSeries = emptyList(),
                flowRateAvg = 0f, recipeId = null, recipeName = name, notes = BrewNotes(),
            )
        }
        try {
            var openedId: Long? = null
            compose.setContent {
                PouristaTheme {
                    val history = viewModel { HistoryViewModel(container).apply { setQuery(filter) } }
                    HistoryScreen(history, onOpen = { openedId = it })
                }
            }
            compose.waitUntil(10_000) { hasText(name) }
            // Repeat on the same row, once immediately and once after its disappearance animation.
            for (delayBeforeUndo in listOf(0L, 1_000L)) {
                compose.onNodeWithText(name).performTouchInput { swipeLeft() }
                compose.waitUntil(10_000) { hasText(undo) }
                assertFalse(runBlocking { container.brews.containsBrew(id) })
                if (delayBeforeUndo > 0) compose.mainClock.advanceTimeBy(delayBeforeUndo)
                compose.onNodeWithText(undo).performClick()
                compose.waitUntil(10_000) { hasText(name) && !hasText(undo) }
                compose.mainClock.advanceTimeBy(2_000)
                compose.onNodeWithText(name).assertIsDisplayed().performTouchInput { click() }
                compose.runOnIdle {
                    assertEquals(id, openedId)
                    openedId = null
                }
                compose.onNodeWithText(undo).assertDoesNotExist()
                assertTrue(runBlocking { container.brews.containsBrew(id) })
            }
        } finally {
            runBlocking { container.brews.deleteBrew(id) }
        }
    }

    private fun hasText(value: String): Boolean =
        compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
}
