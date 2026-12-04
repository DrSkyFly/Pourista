package com.pourista.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pourista.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BottomBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun backgroundContentDoesNotShowThroughNavigation() {
        val backdrop = mutableStateOf(Color.Magenta)
        compose.setContent {
            Column {
                Box(Modifier.background(backdrop.value).testTag("bar")) {
                    BottomBar(rememberNavController())
                }
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.tab_history)).assertIsDisplayed()
        val bar = compose.onNodeWithTag("bar")
        val first = bar.captureToImage().asAndroidBitmap()
        compose.runOnIdle { backdrop.value = Color.Cyan }
        val second = bar.captureToImage().asAndroidBitmap()
        assertTrue("The tab bar must cover the content underneath it", first.sameAs(second))
    }
}
