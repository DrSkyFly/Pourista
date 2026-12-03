package com.pourista.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import com.pourista.R
import com.pourista.core.formatGrams
import com.pourista.core.formatRatio
import com.pourista.core.formatTimerWithTenths
import com.pourista.data.model.BrewRecord
import com.pourista.ui.history.formatDateTime
import com.pourista.ui.history.hasChartData
import com.pourista.ui.history.hasFlowChartData
import com.pourista.ui.photo.BrewPhotoStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** A photographic brew journal entry. The exported PNG contains only the finished artwork. */
object BrewPhotoCard {
    private const val WIDTH = 1080
    private const val MARGIN = 56
    private const val INNER = WIDTH - 2 * MARGIN
    private const val PHOTO_TOP = 118
    private const val MAX_ORIGINAL_HEIGHT = 1720
    private val serif = Typeface.create("serif", Typeface.NORMAL)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun render(
        context: Context, photo: Bitmap, record: BrewRecord, colors: BrewImageColors, includeCharts: Boolean = false,
    ): Bitmap {
        require(!includeCharts || record.hasChartData()) { "This brew has no chart data" }
        val ink = colors.onBackground.toArgb()
        val muted = colors.muted.toArgb()
        val copper = colors.weightLine.toArgb()
        val notes = record.notes
        val recipe = record.recipeName?.trim()?.takeIf { it.isNotEmpty() }
        val bean = notes.bean?.trim()?.takeIf { it.isNotEmpty() }
        val title = text(
            bean ?: recipe ?: context.getString(R.string.history_untitled),
            INNER, 56, ink, serif, lines = 2,
        )
        val subtitle = listOfNotNull(recipe?.takeIf { bean != null && it != bean }, notes.roaster)
            .filter { it.isNotBlank() }.joinToString("   ·   ").takeIf { it.isNotEmpty() }
            ?.let { text(it, INNER, 30, muted, lines = 2) }
        val grams = context.getString(R.string.unit_gram)
        val metrics = buildList {
            if (record.doseGrams > 0) add(R.string.readout_dose to "${formatGrams(record.doseGrams)} $grams")
            if (record.weightGrams > 0) {
                val waterLabel = if (record.recipeChart) R.string.brew_planned_water else R.string.readout_weight
                add(waterLabel to "${formatGrams(record.weightGrams)} $grams")
            }
            if (record.doseGrams > 0 && record.weightGrams > 0) {
                add(R.string.readout_ratio to formatRatio(record.doseGrams, record.weightGrams))
            }
            add(R.string.readout_time to formatTimerWithTenths(record.elapsedMs))
        }
        val metricsWidth = INNER / metrics.size
        val metricFields = metrics.map { (label, value) ->
            Field(text(context.getString(label), metricsWidth - 16, 25, muted, lines = 2),
                text(value, metricsWidth - 16, 38, ink, medium))
        }
        val detailWidth = INNER / 2 - 28
        val details = listOf(
            R.string.recipe_brewer to notes.brewer,
            R.string.recipe_temp to notes.waterTemp,
            R.string.recipe_grinder to notes.grinder,
            R.string.recipe_grind to notes.grindSetting,
            R.string.recipe_filter to notes.filterName,
        ).mapNotNull { (label, value) ->
            value?.takeIf { it.isNotBlank() }?.let {
                Field(text(context.getString(label), detailWidth, 24, muted, lines = 2),
                    text(it, detailWidth, 30, ink, lines = 2))
            }
        }.chunked(2)
        val detailsHeight = details.sumOf { row -> row.maxOf { it.label.height } + 4 + row.maxOf { it.value.height } + 23 }
        val captionHeight = title.height + (subtitle?.let { 9 + it.height } ?: 0)
        val rating = record.rating?.takeIf { it in 1..5 }
        val footerHeight = if (rating == null) 20 else 99
        val metricsLabelHeight = metricFields.maxOf { it.label.height }
        val metricsHeight = 27 + metricsLabelHeight + 4 + metricFields.maxOf { it.value.height } + 24
        val frame = photoFrame(photo)
        val titleTop = frame.bottom + 40
        val metricsTop = titleTop + captionHeight + 30
        val metricsBottom = metricsTop + metricsHeight
        val detailsBottom = metricsBottom + (if (details.isNotEmpty()) 25 + detailsHeight else 0) + 28
        val sourceLabel = if (includeCharts && record.recipeChart) {
            text(context.getString(R.string.brew_recipe_chart), INNER, 26, muted, medium)
        } else null
        val showFlow = includeCharts && record.hasFlowChartData()
        val chartBounds = if (includeCharts) {
            val chartTop = detailsBottom + (sourceLabel?.let { it.height + 16 } ?: 0)
            Rect(MARGIN, chartTop, WIDTH - MARGIN, chartTop + if (showFlow) 760 else 440)
        } else null
        val footerTop = chartBounds?.let { it.bottom + 32 } ?: detailsBottom
        val output = Bitmap.createBitmap(WIDTH, footerTop + footerHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(colors.background.toArgb())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        context.getDrawable(R.drawable.ic_launcher_monochrome)?.mutate()?.apply {
            setTint(copper)
            setBounds(33, 0, 145, 112)
            draw(canvas)
        }
        canvas.write(text(context.getString(R.string.app_name), 380, 42, ink, serif), 132, 30)
        val date = text(formatDateTime(record.brewedAt), 500, 26, muted, alignment = Layout.Alignment.ALIGN_OPPOSITE)
        canvas.write(date, WIDTH - MARGIN - 500, (PHOTO_TOP - date.height) / 2)
        canvas.drawBitmap(photo, null, frame, paint)
        canvas.write(title, MARGIN, titleTop)
        subtitle?.let { canvas.write(it, MARGIN, titleTop + title.height + 9) }
        paint.color = colors.grid.toArgb()
        canvas.drawRect(MARGIN.toFloat(), metricsTop.toFloat(), (WIDTH - MARGIN).toFloat(), metricsTop + 2f, paint)
        metricFields.forEachIndexed { index, field ->
            val x = MARGIN + index * metricsWidth
            canvas.write(field.label, x, metricsTop + 27)
            canvas.write(field.value, x, metricsTop + 31 + metricsLabelHeight)
        }
        canvas.drawRect(MARGIN.toFloat(), metricsBottom.toFloat(), (WIDTH - MARGIN).toFloat(), metricsBottom + 2f, paint)
        canvas.writeDetails(details, metricsBottom + 25)
        if (chartBounds != null) {
            sourceLabel?.let { canvas.write(it, MARGIN, detailsBottom) }
            BrewImage.drawPhotoCardCharts(context, output, chartBounds, record, showFlow, colors)
        }
        if (rating != null) {
            paint.color = colors.ratingBackground.toArgb()
            canvas.drawRect(0f, footerTop.toFloat(), WIDTH.toFloat(), output.height.toFloat(), paint)
            val footer = text(context.getString(R.string.brew_rating), INNER - 255, 26, ink, medium)
            canvas.write(footer, MARGIN, footerTop + (99 - footer.height) / 2)
            val stars = text("★".repeat(rating) + "☆".repeat(5 - rating), 250, 39, copper, alignment = Layout.Alignment.ALIGN_OPPOSITE)
            canvas.write(stars, WIDTH - MARGIN - 250, footerTop + (99 - stars.height) / 2)
        }
        return output
    }

    private fun photoFrame(photo: Bitmap): Rect {
        // Fit portrait and panoramic originals in a bounded canvas without discarding either edge.
        val scale = minOf(INNER.toFloat() / photo.width, MAX_ORIGINAL_HEIGHT.toFloat() / photo.height)
        val width = (photo.width * scale).roundToInt().coerceAtLeast(1)
        val height = (photo.height * scale).roundToInt().coerceAtLeast(1)
        val left = (WIDTH - width) / 2
        return Rect(left, PHOTO_TOP, left + width, PHOTO_TOP + height)
    }

    private fun Canvas.writeDetails(rows: List<List<Field>>, top: Int) {
        var y = top
        rows.forEach { row ->
            val valueY = y + row.maxOf { it.label.height } + 4
            row.forEachIndexed { index, field ->
                val x = MARGIN + index * INNER / 2
                write(field.label, x, y)
                write(field.value, x, valueY)
            }
            y = valueY + row.maxOf { it.value.height } + 23
        }
    }

    private data class Field(val label: StaticLayout, val value: StaticLayout)

    private fun text(
        value: String, width: Int, size: Int, color: Int, face: Typeface = Typeface.DEFAULT,
        lines: Int = 1, alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = size.toFloat()
            this.typeface = face
        }
        return StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setAlignment(alignment).setIncludePad(false).setMaxLines(lines)
            .setEllipsize(TextUtils.TruncateAt.END).build()
    }

    private fun Canvas.write(layout: StaticLayout, x: Int, y: Int) {
        save()
        translate(x.toFloat(), y.toFloat())
        layout.draw(this)
        restore()
    }
}

/** Invoke from the foreground screen. Decoding and rendering must not block the share menu. */
suspend fun shareBrewPhoto(
    context: Context, record: BrewRecord, colors: BrewImageColors, includeCharts: Boolean = false,
): Boolean {
    val reference = record.photoRef ?: return false
    return try {
        val file = withContext(Dispatchers.IO) {
            val photo = BrewPhotoStorage.load(context, reference) ?: return@withContext null
            val card = try { BrewPhotoCard.render(context, photo, record, colors, includeCharts) } finally { photo.recycle() }
            try { BrewImage.save(context, card) }
            finally { card.recycle() }
        } ?: return false
        sendBrewImage(context, file)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}
