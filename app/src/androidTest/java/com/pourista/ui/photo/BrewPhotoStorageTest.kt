package com.pourista.ui.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrewPhotoStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val stripes = listOf(Color.RED, Color.YELLOW, Color.CYAN, Color.MAGENTA, Color.GREEN, Color.BLUE)

    @Test
    fun squareStoresTheCenterWhileOriginalKeepsTheEntireLandscapeFrame() {
        verifyCapture(width = 144, height = 72, rotated = false)
    }

    @Test
    fun rotatedSquareKeepsEveryPixelOfTheShortSideBelowTheLimit() {
        verifyCapture(width = 2304, height = 1152, rotated = true)
    }

    @Test
    fun largeSquareReaches2048PixelsAfterExifRotation() {
        verifyCapture(width = 4200, height = 2100, rotated = true)
    }

    private fun verifyCapture(width: Int, height: Int, rotated: Boolean) {
        val name = BrewPhotoStorage.createCapture(context)
        try {
            val uri = BrewPhotoStorage.captureUri(context, name)
            val source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(source)
                val paint = Paint()
                stripes.forEachIndexed { index, color ->
                    paint.color = color
                    canvas.drawRect(width * index / 6f, 0f, width * (index + 1) / 6f, height.toFloat(), paint)
                }
                context.contentResolver.openOutputStream(uri)!!.use {
                    assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 98, it))
                }
            } finally {
                source.recycle()
            }
            if (rotated) {
                context.contentResolver.openFileDescriptor(uri, "rw")!!.use { fd ->
                    val exif = ExifInterface(fd.fileDescriptor)
                    exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                    exif.saveAttributes()
                }
            }

            for (shape in BrewPhotoShape.entries) {
                assertEquals(name, BrewPhotoStorage.saveCapture(context, name, shape))
                val photo = requireNotNull(BrewPhotoStorage.load(context, name))
                try {
                    // The landscape source has a 2:1 ratio. After clockwise rotation the stripes run down the frame.
                    val longSide = minOf(width, 2048)
                    val square = shape == BrewPhotoShape.SQUARE
                    val squareSide = minOf(height, 2048)
                    if (square) {
                        assertEquals(squareSide, photo.width)
                        assertEquals(squareSide, photo.height)
                    } else {
                        assertEquals(if (rotated) longSide / 2 else longSide, photo.width)
                        assertEquals(if (rotated) longSide else longSide / 2, photo.height)
                    }
                    val positions = if (square) listOf(1, 3, 5, 7).map { it / 8f }
                        else stripes.indices.map { (it + 0.5f) / stripes.size }
                    val expected = if (square) stripes.subList(1, 5) else stripes
                    positions.forEachIndexed { index, fraction ->
                        val x = if (rotated) photo.width / 2 else (photo.width * fraction).toInt()
                        val y = if (rotated) (photo.height * fraction).toInt() else photo.height / 2
                        assertColorNear(expected[index], photo.getPixel(x, y))
                    }
                } finally {
                    photo.recycle()
                }
            }
        } finally {
            BrewPhotoStorage.discardCapture(context, name)
            BrewPhotoStorage.delete(context, name)
        }
    }

    private fun assertColorNear(expected: Int, actual: Int) {
        // The camera input and persisted output are both JPEGs.
        assertTrue(abs(Color.red(expected) - Color.red(actual)) < 18)
        assertTrue(abs(Color.green(expected) - Color.green(actual)) < 18)
        assertTrue(abs(Color.blue(expected) - Color.blue(actual)) < 18)
    }
}
