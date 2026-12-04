package com.pourista.ui.share

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pourista.data.prefs.BrewShareTheme
import com.pourista.ui.theme.AppPalette
import com.pourista.ui.theme.CalmDarkColors
import com.pourista.ui.theme.CalmLightColors
import com.pourista.ui.theme.ClassicDarkColors
import com.pourista.ui.theme.ClassicLightColors
import com.pourista.ui.theme.DarkColors
import com.pourista.ui.theme.FourSixDarkAccents
import com.pourista.ui.theme.FourSixDarkColors
import com.pourista.ui.theme.FourSixLightAccents
import com.pourista.ui.theme.FourSixLightColors
import com.pourista.ui.theme.LightColors
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * The picture is drawn off screen, so it cannot be seen by eye in an ordinary test: we look at the
 * pixels themselves. An empty canvas is the most likely breakage.
 */
@RunWith(AndroidJUnit4::class)
class BrewImageTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val colors = BrewImageColors(
        background = Color(0xFF161310),
        onBackground = Color(0xFFE7E1DA),
        muted = Color(0xFFCFC5B9),
        weightLine = Color(0xFFE0BE9C),
        flowLine = Color(0xFFA6BCCE),
        grid = Color(0xFF4B443B),
        ratingBackground = Color(0xFF303B31),
    )

    private fun content() = BrewImageContent(
        title = "V60 Uganda Ferment Washed Long",
        subtitle = "23 Aug 2026, 09:40",
        facts = "18.8 g to 299 g · 1:15.9 · 2:58.7",
        details = "Colombia Huila · Tasty coffee · Comandante · grind: 5.8",
        weightSeries = List(180) { index -> index * 1.7f },
        flowSeries = List(180) { index -> if (index % 30 < 10) 4.5f else 0.2f },
        durationSec = 178,
        weightTitle = "Weight",
        flowTitle = "Flow rate",
        footer = "Brewed with Pourista",
    )

    @Test
    fun bothExportedTimeAxesUseTheBrewDurationForSparseReadings() {
        val sparse = content().copy(
            weightSeries = listOf(0f, 20f, 100f, 200f, 250f),
            flowSeries = listOf(0f, 2f, 3f, 2f, 0f),
            durationSec = 180,
        )
        val full = BrewImage.render(context, sparse, colors)
        val short = BrewImage.render(context, sparse.copy(durationSec = 4), colors)
        try {
            // Only the two time axes should change. Collect the rows of each run of changed pixels.
            val a = IntArray(full.width)
            val b = IntArray(short.width)
            val changedRows = mutableListOf<Int>()
            for (y in 0 until full.height) {
                full.getPixels(a, 0, a.size, 0, y, full.width, 1)
                short.getPixels(b, 0, b.size, 0, y, short.width, 1)
                if (!a.contentEquals(b)) changedRows.add(y)
            }
            assertTrue("The weight time axis must change", changedRows.any { it in 550..1100 })
            assertTrue("The flow time axis must change", changedRows.any { it in 1200..1500 })
        } finally {
            full.recycle()
            short.recycle()
        }
    }

    @Test
    fun renderedImageIsNotBlank() {
        val bitmap = BrewImage.render(context, content(), colors)

        assertEquals(1080, bitmap.width)
        assertEquals(1600, bitmap.height)

        val background = colors.background.toArgb()
        var painted = 0
        for (y in 0 until bitmap.height step 3) {
            for (x in 0 until bitmap.width step 3) {
                if (bitmap.getPixel(x, y) != background) painted++
            }
        }
        assertTrue("something should be drawn on the picture, it was $painted", painted > 1_000)

        // We save it next to the cache: the file is fetched with adb and looked at by eye.
        val preview = File(context.cacheDir, "${BrewImage.SHARE_DIRECTORY}/preview.png")
        preview.parentFile!!.mkdirs()
        preview.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }

    @Test
    fun chartUsesSelectedExportTheme() {
        for (theme in BrewShareTheme.entries) {
            val exportColors = theme.colors(context, AppPalette.FOUR_SIX, classic = false)
            val bitmap = BrewImage.render(context, content(), exportColors)
            try {
                val dark = theme == BrewShareTheme.DARK
                val paper = if (dark) FourSixDarkColors.surface else FourSixLightColors.surface
                val flow = (if (dark) FourSixDarkAccents.water else FourSixLightAccents.water).toArgb()
                assertEquals(paper.toArgb(), bitmap.getPixel(0, 0))
                val row = IntArray(bitmap.width)
                val hasFlowLine = (bitmap.height * 2 / 3 until bitmap.height step 3).any { y ->
                    bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
                    flow in row
                }
                assertTrue("The chart must use the ${theme.name} flow color", hasFlowLine)
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun exportThemeUsesTheSelectedPaletteInBothAppearanceModes() {
        for (theme in BrewShareTheme.entries) {
            val dark = theme == BrewShareTheme.DARK
            for (classic in listOf(false, true)) {
                val copper = when {
                    classic -> if (dark) ClassicDarkColors else ClassicLightColors
                    dark -> DarkColors
                    else -> LightColors
                }
                val dynamic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                } else copper
                val schemes = mapOf(
                    AppPalette.COPPER to copper,
                    AppPalette.DYNAMIC to dynamic,
                    AppPalette.CALM to if (dark) CalmDarkColors else CalmLightColors,
                    AppPalette.FOUR_SIX to if (dark) FourSixDarkColors else FourSixLightColors,
                )
                for ((palette, scheme) in schemes) {
                    val output = theme.colors(context, palette, classic)
                    assertEquals(scheme.surface, output.background)
                    assertEquals(scheme.primary, output.weightLine)
                    assertEquals(scheme.secondaryContainer, output.ratingBackground)
                }
            }
        }
    }

    /**
     * The layout must not run off the canvas: a long name wraps, the bottom chart stays visible, and
     * the caption at the bottom is covered by nothing.
     */
    @Test
    fun layoutFitsTheCanvas() {
        val bitmap = BrewImage.render(context, content(), colors)
        val background = colors.background.toArgb()
        val flowLine = colors.flowLine.toArgb()

        // The bottom chart is drawn and visible: its colour turns up in the bottom third.
        var flowPixels = 0
        for (y in bitmap.height * 2 / 3 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y) == flowLine) flowPixels++
            }
        }
        assertTrue("the flow chart should be visible whole, points $flowPixels", flowPixels > 100)

        // The caption strip holds text alone: there must be no curves there.
        val footerTop = bitmap.height - FOOTER_STRIP
        var linesOverFooter = 0
        for (y in footerTop until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (pixel == flowLine || pixel == colors.weightLine.toArgb()) linesOverFooter++
            }
        }
        assertEquals("the caption must not be covered by the chart", 0, linesOverFooter)

        // The bottom edge of the canvas is background: the content ends higher.
        for (x in 0 until bitmap.width step 7) {
            assertEquals(background, bitmap.getPixel(x, bitmap.height - 1))
        }
    }

    @Test
    fun identicalExportsReuseTheUriAndDifferentContentKeepsPreviouslySharedBytes() {
        val root = File(context.cacheDir, BrewImage.SHARE_DIRECTORY).apply { mkdirs() }
        val cache = Files.createTempDirectory(root.toPath(), "export-test").toFile()
        val isolated = object : ContextWrapper(context) {
            override fun getCacheDir(): File = cache
        }
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        try {
            val first = requireNotNull(BrewImage.save(isolated, bitmap))
            val firstUri = FileProvider.getUriForFile(context, "${context.packageName}.files", first)
            val bytes = first.readBytes()
            val oldTime = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(8)
            assertTrue(first.setLastModified(oldTime))
            val directory = requireNotNull(first.parentFile)
            val legacy = File(directory, "pourista-photo-42-previous.png").apply { writeBytes(bytes) }
            val recent = File(directory, "pourista-42.png").apply { writeBytes(bytes) }
            assertTrue(legacy.setLastModified(oldTime))

            val repeat = requireNotNull(BrewImage.save(isolated, bitmap))
            assertEquals(first, repeat)
            assertEquals(firstUri, FileProvider.getUriForFile(context, "${context.packageName}.files", repeat))
            assertTrue(first.lastModified() > oldTime)
            assertFalse(legacy.exists())
            assertEquals(setOf(first, recent), requireNotNull(directory.listFiles()).toSet())

            bitmap.setPixel(0, 0, android.graphics.Color.RED)
            val changed = requireNotNull(BrewImage.save(isolated, bitmap))
            assertNotEquals(firstUri, FileProvider.getUriForFile(context, "${context.packageName}.files", changed))
            val priorBytes = requireNotNull(context.contentResolver.openInputStream(firstUri)).use { it.readBytes() }
            assertArrayEquals(bytes, priorBytes)

            assertTrue(first.setLastModified(oldTime))
            BrewImage.prune(isolated)
            assertEquals(setOf(changed, recent), requireNotNull(directory.listFiles()).toSet())
        } finally {
            bitmap.recycle()
            cache.deleteRecursively()
        }
    }

    private companion object {
        /** The height of the caption strip in pixels: 12sp at density 3 plus the padding. */
        const val FOOTER_STRIP = 60
    }
}
