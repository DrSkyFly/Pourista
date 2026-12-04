package com.pourista.ui.share

import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.IntentCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pourista.R
import com.pourista.appContainer
import com.pourista.data.model.BrewNotes
import com.pourista.ui.history.BrewDetailScreen
import com.pourista.ui.history.BrewDetailViewModel
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrewShareNotesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun chartsUseTheEditedBeanBeforeSavingTheBrew() {
        val activity = compose.activity
        val container = activity.appContainer
        val savedBean = "Original bean"
        val updatedBean = "New Huila lot"
        val id = runBlocking {
            container.brews.saveBrew(
                brewedAt = System.currentTimeMillis(), doseGrams = 16f, weightGrams = 256f,
                elapsedMs = 180_000, weightSeries = listOf(0f, 30f, 90f, 160f, 256f),
                flowSeries = listOf(0f, 2f, 4f, 3f, 0f), flowRateAvg = 3f,
                recipeId = null, recipeName = "V60", notes = BrewNotes(bean = savedBean),
            )
        }
        val chooser = AtomicReference<Intent>()
        val context = object : ContextWrapper(activity) {
            override fun startActivity(intent: Intent) {
                if (intent.action == Intent.ACTION_CHOOSER) chooser.set(intent) else super.startActivity(intent)
            }
        }
        try {
            compose.setContent {
                CompositionLocalProvider(LocalContext provides context) {
                    BrewDetailScreen(
                        viewModel = viewModel { BrewDetailViewModel(container, id) },
                        onClose = {},
                    )
                }
            }
            val beanField = hasSetTextAction() and hasText(savedBean)
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty()
            }
            fun shareCharts(): ByteArray {
                chooser.set(null)
                compose.onNodeWithContentDescription(activity.getString(R.string.history_share)).performClick()
                compose.onNodeWithText(activity.getString(R.string.brew_share_charts_only)).performClick()
                compose.waitUntil(10_000) { chooser.get() != null }
                val send = requireNotNull(IntentCompat.getParcelableExtra(chooser.get(), Intent.EXTRA_INTENT, Intent::class.java))
                val uri = requireNotNull(IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
                return requireNotNull(activity.contentResolver.openInputStream(uri)).use { it.readBytes() }
            }
            val original = shareCharts()
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(beanField)
            compose.onNode(beanField).performTextReplacement(updatedBean)
            val unsaved = shareCharts()
            assertFalse("The shared caption must change with the field", original.contentEquals(unsaved))
            assertEquals(savedBean, runBlocking { container.brews.observeBrew(id).first() }?.notes?.bean)

            compose.onNodeWithText(activity.getString(R.string.refresh_history_save_notes)).performClick()
            runBlocking { container.brews.observeBrew(id).first { it?.notes?.bean == updatedBean } }
            assertArrayEquals("Saving the same text must leave the shared PNG unchanged", unsaved, shareCharts())
        } finally {
            runBlocking { container.brews.deleteBrew(id) }
        }
    }
}
