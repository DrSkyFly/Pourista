package com.pourista.ui.photo

import android.Manifest
import android.graphics.Color
import android.graphics.Rect
import android.hardware.camera2.CameraManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pourista.R
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrewSquareCameraTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun squareShowsSquareViewfinderBeforeShutterAndSavesSquarePhoto() {
        val activity = compose.activity
        val cameras = activity.getSystemService(CameraManager::class.java)
        assumeTrue("Requires a camera", cameras?.cameraIdList?.isNotEmpty() == true)
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(activity.packageName, Manifest.permission.CAMERA)
        val saved = AtomicReference<String>()
        try {
            compose.setContent {
                BrewPhoto(BrewPhotoPreview(null, false), onPhotoChange = saved::set, takeOnOpen = true)
            }
            val square = activity.getString(R.string.brew_photo_square)
            val shutter = hasText(activity.getString(R.string.brew_take_photo)) and hasClickAction() and isEnabled()
            compose.onNodeWithText(square).performClick()
            compose.onNode(shutter).performClick()

            val preview = compose.onNodeWithContentDescription(square)
            preview.assertIsDisplayed()
            val bounds = preview.fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.width > 0)
            assertEquals(bounds.width, bounds.height, 1f)

            // The camera enables its shutter only after it has started streaming into the viewfinder.
            compose.waitUntil(30_000) { compose.onAllNodes(shutter).fetchSemanticsNodes().isNotEmpty() }
            val cameraNode = preview.fetchSemanticsNode()
            val dialogNode = compose.onNode(isDialog()).fetchSemanticsNode()
            val shutterNode = compose.onNode(shutter).fetchSemanticsNode()
            val (frame, dialog, button) = compose.runOnIdle {
                Triple(cameraNode.screenBounds(), dialogNode.screenBounds(), shutterNode.screenBounds())
            }
            assertBlackMargins(frame, dialog, button.top)
            compose.onNode(shutter).performClick()
            compose.waitUntil(30_000) { saved.get() != null }
            val photo = requireNotNull(BrewPhotoStorage.load(activity, saved.get()))
            try {
                assertTrue(photo.width > 0)
                assertEquals(photo.width, photo.height)
            } finally {
                photo.recycle()
            }
        } finally {
            saved.get()?.let { BrewPhotoStorage.delete(activity, it) }
        }
    }

    private fun SemanticsNode.screenBounds(): Rect {
        val origin = positionOnScreen
        val x = origin.x.roundToInt()
        val y = origin.y.roundToInt()
        return Rect(x, y, x + size.width, y + size.height)
    }

    private fun assertBlackMargins(frame: Rect, dialog: Rect, shutterTop: Int) {
        val screenshot = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        val density = compose.activity.resources.displayMetrics.density
        val gap = (6 * density).roundToInt().coerceAtLeast(1)
        try {
            fun assertBlack(x: Int, y: Int) {
                val color = screenshot.getPixel(x, y)
                assertTrue("Camera image visible outside square at ($x, $y): $color",
                    maxOf(Color.red(color), Color.green(color), Color.blue(color)) <= 8)
            }
            // Sample in the camera area, away from system bars and the row of buttons.
            if (frame.top - dialog.top > 4 * gap && shutterTop - frame.bottom > 4 * gap) {
                assertBlack(frame.centerX(), frame.top - gap)
                assertBlack(frame.centerX(), frame.bottom + gap)
            }
            if (frame.left - dialog.left > 4 * gap && dialog.right - frame.right > 4 * gap) {
                assertBlack(frame.left - gap, frame.centerY())
                assertBlack(frame.right + gap, frame.centerY())
            }
        } finally {
            screenshot.recycle()
        }
    }
}
