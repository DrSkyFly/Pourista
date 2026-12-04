package com.pourista.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pourista.BuildConfig
import com.pourista.ui.components.ReleaseNotesDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseNotesDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun latestAndPreviousReleaseShowOneItemPerChange() {
        assertEquals(BuildConfig.VERSION_NAME, ReleaseNotes.all.first().version)
        compose.setContent { ReleaseNotesDialog(onDismiss = {}) }

        val offset = if (BuildConfig.PLAY_LINK) 1 else 0
        for ((index, release) in ReleaseNotes.all.take(2).withIndex()) {
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(offset + index)
            val changes = compose.activity.getString(release.body).lines()
            assertTrue(changes.size > 1)
            for (change in changes) {
                compose.onNodeWithText(change.trim().removePrefix("•").trimStart())
                    .performScrollTo().assertIsDisplayed()
            }
        }
    }
}
