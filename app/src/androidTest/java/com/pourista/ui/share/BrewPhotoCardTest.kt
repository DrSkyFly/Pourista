package com.pourista.ui.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pourista.data.model.BrewNotes
import com.pourista.data.model.BrewRecord
import com.pourista.data.prefs.BrewShareTheme
import com.pourista.ui.theme.AppPalette
import com.pourista.ui.theme.LightAccents
import com.pourista.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrewPhotoCardTest {
    @Test
    fun combinedImageDrawsAvailableChartsBelowTheSamePhotograph() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val photo = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.CYAN)
        val brew = BrewRecord(
            id = 2, brewedAt = 0, doseGrams = 18f, weightGrams = 42f, elapsedMs = 8_100,
            weightSeries = listOf(0f, 15f, 32f, 42f), flowSeries = listOf(0f, 5f, 5f, 0f),
            flowRateAvg = 5f, recipeId = null, recipeName = "V60", notes = BrewNotes(), recipeChart = true,
        )
        val colors = BrewShareTheme.LIGHT.colors(context, AppPalette.COPPER, classic = false)
        val plain = BrewPhotoCard.render(context, photo, brew, colors)
        val combined = BrewPhotoCard.render(context, photo, brew, colors, includeCharts = true)
        val weightOnly = BrewPhotoCard.render(context, photo, brew.copy(flowSeries = emptyList()), colors, includeCharts = true)
        try {
            assertTrue(combined.height > weightOnly.height && weightOnly.height > plain.height)
            for (card in listOf(plain, combined, weightOnly)) {
                assertEquals(Color.CYAN, card.getPixel(card.width / 2, 400))
            }
            val weight = LightColors.primary.toArgb()
            val flow = LightAccents.water.toArgb()
            fun containsLine(card: Bitmap, color: Int): Boolean =
                (plain.height until card.height step 2).any { y ->
                    (0 until card.width step 2).any { x -> card.getPixel(x, y) == color }
                }
            assertTrue(containsLine(combined, weight))
            assertTrue(containsLine(combined, flow))
            assertTrue(containsLine(weightOnly, weight))
            assertTrue(!containsLine(weightOnly, flow))
        } finally {
            weightOnly.recycle()
            combined.recycle()
            plain.recycle()
            photo.recycle()
        }
    }

    @Test
    fun savedPhotoIsDrawnInFullWithCaptionsBelowInBothFormats() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val brew = BrewRecord(
            id = 2, brewedAt = 0, doseGrams = 18f, weightGrams = 42f, elapsedMs = 8_100,
            weightSeries = listOf(0f, 20f, 42f), flowSeries = listOf(0f, 6f, 1f),
            flowRateAvg = 3f, recipeId = null, recipeName = "V60",
            notes = BrewNotes(bean = "Guji", roaster = "Test roastery", brewer = "V60"), rating = 5,
        )
        // Raw camera panorama, a tall portrait limited by the card height, and an already-square capture.
        val sizes = listOf(
            PhotoSize(300, 100, 968, 323),
            PhotoSize(100, 300, 573, 1720),
            PhotoSize(100, 100, 968, 968),
        )
        for (size in sizes) {
            val photo = Bitmap.createBitmap(size.sourceWidth, size.sourceHeight, Bitmap.Config.ARGB_8888)
            val paint = Paint()
            val canvas = Canvas(photo)
            canvas.drawColor(Color.CYAN)
            paint.color = Color.RED
            canvas.drawRect(0f, 0f, photo.width / 4f, photo.height / 4f, paint)
            paint.color = Color.BLUE
            canvas.drawRect(photo.width * 0.75f, photo.height * 0.75f, photo.width.toFloat(), photo.height.toFloat(), paint)
            try {
                for (charts in listOf(false, true)) {
                    val theme = if (charts) BrewShareTheme.DARK else BrewShareTheme.LIGHT
                    val colors = theme.colors(context, AppPalette.FOUR_SIX, classic = true)
                    val card = BrewPhotoCard.render(context, photo, brew, colors, charts)
                    try {
                        val paper = colors.background.toArgb()
                        val top = 118
                        val left = (card.width - size.drawnWidth) / 2
                        val right = left + size.drawnWidth
                        val bottom = top + size.drawnHeight
                        assertEquals(1080, card.width)
                        assertTrue(card.height > bottom)
                        assertEquals(paper, card.getPixel(0, 0))
                        assertEquals(colors.ratingBackground.toArgb(), card.getPixel(0, card.height - 1))
                        assertEquals(Color.RED, card.getPixel(left + 2, top + 2))
                        assertEquals(Color.BLUE, card.getPixel(right - 3, bottom - 3))
                        assertEquals(Color.CYAN, card.getPixel(card.width / 2, top + size.drawnHeight / 2))
                        assertEquals(paper, card.getPixel(card.width / 2, bottom))
                        val row = IntArray(card.width)
                        for (y in top until bottom step 3) {
                            card.getPixels(row, 0, row.size, 0, y, row.size, 1)
                            assertTrue("No captions beside the photo",
                                (0 until left).all { row[it] == paper } && (right until card.width).all { row[it] == paper })
                        }
                        assertTrue("Title below the photo", card.containsColor(colors.onBackground.toArgb(), bottom, bottom + 150))
                        if (charts) {
                            assertTrue(card.containsColor(colors.flowLine.toArgb(), bottom, card.height))
                        }
                    } finally {
                        card.recycle()
                    }
                }
            } finally {
                photo.recycle()
            }
        }
    }

    private data class PhotoSize(val sourceWidth: Int, val sourceHeight: Int, val drawnWidth: Int, val drawnHeight: Int)

    private fun Bitmap.containsColor(color: Int, top: Int, bottom: Int): Boolean {
        val row = IntArray(width)
        for (y in top until bottom step 3) {
            getPixels(row, 0, width, 0, y, width, 1)
            if (color in row) return true
        }
        return false
    }

    @Test
    fun cardContainsPhotographAndShowsSavedRating() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val photo = Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.CYAN)
        val record = BrewRecord(
            id = 1, brewedAt = 0, doseGrams = 18f, weightGrams = 300f, elapsedMs = 145_000,
            weightSeries = emptyList(), flowSeries = emptyList(), flowRateAvg = 0f,
            recipeId = null, recipeName = "V60", notes = BrewNotes(bean = "Ethiopia Guji", waterTemp = "93"),
        )
        val colors = BrewShareTheme.DARK.colors(context, AppPalette.CALM, classic = false)
        val rated = BrewPhotoCard.render(context, photo, record.copy(rating = 4), colors)
        val oneStar = BrewPhotoCard.render(context, photo, record.copy(rating = 1), colors)
        try {
            assertEquals(1080, rated.width)
            assertEquals(oneStar.height, rated.height)
            assertEquals(Color.CYAN, rated.getPixel(rated.width / 2, 400))
            var changed = 0
            for (y in rated.height - 99 until rated.height step 2) {
                for (x in rated.width / 2 until rated.width step 2) {
                    if (rated.getPixel(x, y) != oneStar.getPixel(x, y)) changed++
                }
            }
            assertTrue("The saved rating must appear in the footer of the shared PNG", changed > 120)
        } finally {
            rated.recycle()
            oneStar.recycle()
            photo.recycle()
        }
    }
}
