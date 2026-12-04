package com.pourista.ui.history

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pourista.R
import com.pourista.appContainer
import com.pourista.core.formatRatio
import com.pourista.data.model.BrewNotes
import com.pourista.ui.theme.PouristaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinalWeightTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun historyShowsSavedWeightAndRatioWhenTheSamplesAreMissing() {
        val activity = compose.activity
        val container = activity.appContainer
        val name = "Final weight test ${System.nanoTime()}"
        val id = runBlocking {
            container.brews.saveBrew(
                brewedAt = System.currentTimeMillis(), doseGrams = 18f, weightGrams = 250f,
                elapsedMs = 180_000L, weightSeries = emptyList(), flowSeries = emptyList(),
                flowRateAvg = 0f, recipeId = null, recipeName = name, notes = BrewNotes(),
            )
        }
        try {
            compose.setContent {
                var openId by remember { mutableStateOf<Long?>(null) }
                PouristaTheme {
                    val selected = openId
                    if (selected == null) {
                        val history = viewModel { HistoryViewModel(container).apply { setQuery(name) } }
                        HistoryScreen(history, onOpen = { openId = it })
                    } else {
                        val detail = viewModel { BrewDetailViewModel(container, selected) }
                        BrewDetailScreen(detail, onClose = { openId = null })
                    }
                }
            }
            val weight = "250 ${activity.getString(R.string.unit_gram)}"
            val ratio = activity.getString(R.string.readout_ratio) + " " + formatRatio(18f, 250f)
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText(weight, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(weight, substring = true).assertIsDisplayed().performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText(ratio).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(weight).assertIsDisplayed()
            compose.onNodeWithText(ratio).assertIsDisplayed()
            compose.onNodeWithText(activity.getString(R.string.refresh_history_without_measurements))
                .assertDoesNotExist()
        } finally {
            runBlocking { container.brews.deleteBrew(id) }
        }
    }
}
