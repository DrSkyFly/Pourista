package com.pourista.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import com.pourista.R
import com.pourista.data.model.BrewRecord
import com.pourista.data.prefs.BrewShareTheme
import com.pourista.ui.components.AXIS_GUTTER_DP
import com.pourista.ui.components.drawSeries
import com.pourista.ui.components.FLOW_AXIS_STEPS
import com.pourista.ui.components.WEIGHT_AXIS_STEPS
import com.pourista.ui.components.TIME_GUTTER_DP
import com.pourista.ui.components.axisLinesFor
import com.pourista.ui.components.chartAxis
import com.pourista.ui.history.chartDurationSec
import com.pourista.ui.theme.AppPalette
import com.pourista.ui.theme.resolveAppColors
import java.io.File
import java.io.IOException
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** The colours of the picture: the same as on screen, so the palette matches. */
data class BrewImageColors(
    val background: Color,
    val onBackground: Color,
    val muted: Color,
    val weightLine: Color,
    val flowLine: Color,
    val grid: Color,
    val ratingBackground: Color,
)

internal fun BrewShareTheme.colors(context: Context, palette: AppPalette, classic: Boolean): BrewImageColors {
    val (scheme, accents) = resolveAppColors(context, palette, classic, dark = this == BrewShareTheme.DARK)
    return BrewImageColors(
        background = scheme.surface,
        onBackground = scheme.onSurface,
        muted = scheme.onSurfaceVariant,
        weightLine = scheme.primary,
        flowLine = accents.water,
        grid = scheme.outlineVariant,
        ratingBackground = scheme.secondaryContainer,
    )
}

/** What to write on the picture. The texts arrive ready — the screen translates them. */
data class BrewImageContent(
    val title: String,
    val subtitle: String,
    val facts: String,
    val details: String?,
    val weightSeries: List<Float>,
    val flowSeries: List<Float>,
    val durationSec: Int,
    val weightTitle: String,
    val flowTitle: String,
    val footer: String,
)

/**
 * The picture of a brew for "share".
 *
 * It is drawn anew rather than from the screen: a screenshot would be cropped to the height of the
 * phone and would drag the fields and buttons along. The size is fixed, so in a chat the picture
 * looks the same for everyone.
 */
object BrewImage {

    fun render(context: Context, content: BrewImageContent, colors: BrewImageColors): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val density = Density(DENSITY)
        val measurer = TextMeasurer(
            defaultFontFamilyResolver = createFontFamilyResolver(context),
            defaultDensity = density,
            defaultLayoutDirection = LayoutDirection.Ltr,
        )

        CanvasDrawScope().draw(
            density = density,
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap.asImageBitmap()),
            size = Size(WIDTH_PX.toFloat(), HEIGHT_PX.toFloat()),
        ) {
            drawRect(color = colors.background)

            val margin = MARGIN.toPx()
            val width = size.width - margin * 2
            var y = margin

            val title = TextStyle(
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
            )
            val body = TextStyle(fontSize = 15.sp, color = colors.onBackground)
            val muted = TextStyle(fontSize = 12.sp, color = colors.muted)

            // A long name wraps and is cut with an ellipsis: it must not run off the edge of the
            // canvas.
            fun line(value: String, style: TextStyle, lines: Int, gap: Float) {
                val layout = measurer.measure(
                    text = AnnotatedString(value),
                    style = style,
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = width.toInt()),
                )
                drawText(textLayoutResult = layout, topLeft = Offset(margin, y))
                y += layout.size.height + gap
            }

            line(content.title, title, lines = 2, gap = 4.dp.toPx())
            line(content.subtitle, muted, lines = 1, gap = 10.dp.toPx())
            line(content.facts, body, lines = 1, gap = 4.dp.toPx())
            content.details?.let { line(it, muted, lines = 2, gap = 0f) }

            // The caption with the icon is at the bottom, and the room for it is taken in advance:
            // the charts share what is left and do not climb onto it.
            val footer = measurer.measure(
                text = AnnotatedString(content.footer),
                style = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = width.toInt()),
            )
            val icon = appIcon(context, ICON.toPx().toInt())
            val footerHeight = maxOf(footer.size.height, icon?.height ?: 0).toFloat()
            val footerTop = size.height - margin - footerHeight
            if (icon != null) {
                drawImage(
                    image = icon.asImageBitmap(),
                    dstOffset = IntOffset(
                        x = margin.toInt(),
                        y = (footerTop + (footerHeight - icon.height) / 2f).toInt(),
                    ),
                    dstSize = IntSize(icon.width, icon.height),
                )
            }
            drawText(
                textLayoutResult = footer,
                topLeft = Offset(
                    x = margin + (icon?.width?.plus(ICON_GAP.toPx()) ?: 0f),
                    y = footerTop + (footerHeight - footer.size.height) / 2f,
                ),
            )

            val bottom = footerTop - GAP.toPx()
            val free = (bottom - y - GAP.toPx() * 2).coerceAtLeast(0f)

            // The weight is larger than the flow rate: the brew is read by it.
            val weightBlock = free * WEIGHT_SHARE
            y += GAP.toPx()
            y += drawChart(
                title = content.weightTitle,
                values = content.weightSeries,
                lineColor = colors.weightLine,
                colors = colors,
                measurer = measurer,
                titleStyle = body,
                labelStyle = muted,
                left = margin,
                top = y,
                width = width,
                height = (weightBlock - body.fontSize.toPx() * TITLE_LINE - 8.dp.toPx())
                    .coerceAtLeast(MIN_CHART.toPx()),
                durationSec = content.durationSec,
            )

            y += GAP.toPx()
            y += drawChart(
                title = content.flowTitle,
                values = content.flowSeries,
                lineColor = colors.flowLine,
                colors = colors,
                measurer = measurer,
                titleStyle = body,
                labelStyle = muted,
                left = margin,
                top = y,
                width = width,
                height = (free - weightBlock - body.fontSize.toPx() * TITLE_LINE - 8.dp.toPx())
                    .coerceAtLeast(MIN_CHART.toPx()),
                axisSteps = FLOW_AXIS_STEPS,
                durationSec = content.durationSec,
            )
        }
        return bitmap
    }

    /** Paint directly into the photographic card, using its margins and the same axes as the chart export. */
    internal fun drawPhotoCardCharts(
        context: Context, bitmap: Bitmap, bounds: Rect, record: BrewRecord, showFlow: Boolean, colors: BrewImageColors,
    ) {
        val density = Density(DENSITY)
        val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
        CanvasDrawScope().draw(
            density, LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()),
            Size(bitmap.width.toFloat(), bitmap.height.toFloat()),
        ) {
            val heading = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.onBackground)
            val labels = TextStyle(fontSize = 9.sp, color = colors.muted)
            val gap = 10.dp.toPx()
            val weightHeight = if (showFlow) (bounds.height() - gap) * WEIGHT_SHARE else bounds.height().toFloat()
            fun plot(title: String, values: List<Float>, line: Color, steps: List<Float>, top: Float, height: Float) {
                val headingHeight = measurer.measure(AnnotatedString(title), heading).size.height
                drawChart(
                    title, values, line, colors, measurer, heading, labels, bounds.left.toFloat(),
                    top, bounds.width().toFloat(), height - headingHeight - 8.dp.toPx(), steps,
                    durationSec = record.chartDurationSec,
                )
            }
            val weightTitle = "${context.getString(R.string.chart_weight)} · ${context.getString(R.string.unit_gram)}"
            plot(weightTitle, record.weightSeries, colors.weightLine, WEIGHT_AXIS_STEPS, bounds.top.toFloat(), weightHeight)
            if (showFlow) {
                val flowTitle = "${context.getString(R.string.chart_flow)} · ${context.getString(R.string.unit_gram_per_second)}"
                plot(flowTitle, record.flowSeries, colors.flowLine, FLOW_AXIS_STEPS,
                    bounds.top + weightHeight + gap, bounds.height() - weightHeight - gap)
            }
        }
    }

    /** The app icon for the caption. Not found — we make do with the text alone. */
    private fun appIcon(context: Context, size: Int): android.graphics.Bitmap? = runCatching {
        ContextCompat.getDrawable(context, R.mipmap.ic_launcher)?.toBitmap(size, size)
    }.getOrNull()

    /** One immutable URI per distinct image, including images from previous app sessions. */
    @Synchronized
    fun save(context: Context, bitmap: Bitmap): File? {
        val directory = File(context.cacheDir, SHARE_DIRECTORY)
        return try {
            directory.mkdirs()
            val temp = File.createTempFile("pourista-", ".tmp", directory)
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                DigestOutputStream(temp.outputStream(), digest).use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) return null
                }
                val file = File(directory, "pourista-${digest.digest().toHexString()}.png")
                if (file.exists()) {
                    if (!file.setLastModified(System.currentTimeMillis())) return null
                } else if (!temp.renameTo(file)) {
                    return null
                }
                prune(context)
                file
            } finally {
                temp.delete()
            }
        } catch (_: IOException) {
            null
        }
    }

    /** Give receiving apps seven days from the last share to open the granted URI. */
    @Synchronized
    fun prune(context: Context) {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
        File(context.cacheDir, SHARE_DIRECTORY).listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("pourista-") && file.extension in setOf("png", "tmp") &&
                file.lastModified() < cutoff
            ) {
                file.delete()
            }
        }
    }

    /**
     * The title and the chart itself. Returns the height taken — the next block is shifted by it.
     */
    private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChart(
        title: String,
        values: List<Float>,
        lineColor: Color,
        colors: BrewImageColors,
        measurer: TextMeasurer,
        titleStyle: TextStyle,
        labelStyle: TextStyle,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        axisSteps: List<Float> = WEIGHT_AXIS_STEPS,
        durationSec: Int,
    ): Float {
        val heading = measurer.measure(AnnotatedString(title), titleStyle)
        drawText(textLayoutResult = heading, topLeft = Offset(left, top))
        val plotTop = top + heading.size.height + 8.dp.toPx()

        val plotHeight = (height - TIME_GUTTER_DP.dp.toPx()).coerceAtLeast(1f)
        val (axisMax, ticks) = chartAxis(
            rawMax = values.maxOrNull() ?: 0f,
            steps = axisSteps,
            maxLines = axisLinesFor((plotHeight / density).dp),
        )
        // We move the origin to the place of the chart and squeeze the field to its size: drawSeries
        // draws over the whole area it is given.
        translate(left = left, top = plotTop) {
            inset(
                left = 0f,
                top = 0f,
                right = size.width - width,
                bottom = size.height - height,
            ) {
                drawSeries(
                        values = values,
                        axisMax = axisMax,
                        ticks = ticks,
                        showAxis = true,
                        lineColor = lineColor,
                        fillColor = lineColor.copy(alpha = 0.18f),
                        guides = emptyList(),
                        guideColor = lineColor,
                        gridColor = colors.grid,
                        labelColor = colors.muted,
                        measurer = measurer,
                        labelStyle = labelStyle,
                    guideStyle = labelStyle,
                    durationSec = durationSec,
                )
            }
        }
        return heading.size.height + 8.dp.toPx() + height
    }

    const val SHARE_DIRECTORY = "share"

    private const val WIDTH_PX = 1080
    private const val HEIGHT_PX = 1600

    /** The density is fixed: the picture must not depend on the phone. */
    private const val DENSITY = 3f

    private val MARGIN = 32.dp
    private val GAP = 12.dp
    private val ICON = 28.dp
    private val ICON_GAP = 10.dp
    private val MIN_CHART = 76.dp

    /** The share of the free height for the weight chart, the rest goes to the flow rate. */
    private const val WEIGHT_SHARE = 0.58f

    /** The chart title takes a line: we count it from the type size with the leading. */
    private const val TITLE_LINE = 1.4f
}

internal fun sendBrewImage(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.history_share)))
}
