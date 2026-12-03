package com.pourista.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pourista.ui.theme.AppTheme
import com.pourista.ui.theme.ClassicMetricValueStyle
import com.pourista.ui.theme.MetricValueStyle
import kotlin.math.sin

/**
 * The pour scale: the fill is the actual weight, the mark is where the weight should be now,
 * the notches are the pour targets of the recipe. One glance tells whether you are ahead or behind.
 */
@Composable
fun PourGauge(
    current: Float,
    targetNow: Float,
    total: Float,
    marks: List<Float>,
    accent: Color,
    modifier: Modifier = Modifier,
    height: Dp = 12.dp,
) {
    val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val markColor = MaterialTheme.colorScheme.outline
    val markerColor = MaterialTheme.colorScheme.onSurface
    val safeTotal = total.coerceAtLeast(1f)
    val fillFraction by animateFloatAsState(
        targetValue = (current / safeTotal).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180, easing = LinearEasing),
        label = "pourFill",
    )
    val fillColor by animateColorAsState(targetValue = accent, label = "pourColor")

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val corner = minOf(size.height / 2, 4.dp.toPx())
        val radius = CornerRadius(corner, corner)
        drawRoundRect(color = track, cornerRadius = radius)

        if (fillFraction > 0f) {
            drawRoundRect(
                color = fillColor,
                size = Size(size.width * fillFraction, size.height),
                cornerRadius = radius,
            )
        }

        marks.forEach { mark ->
            val x = (mark / safeTotal).coerceIn(0f, 1f) * size.width
            drawLine(
                color = markColor.copy(alpha = 0.55f),
                start = Offset(x, size.height * 0.25f),
                end = Offset(x, size.height * 0.75f),
                strokeWidth = 1.dp.toPx(),
            )
        }

        val markerX = (targetNow / safeTotal).coerceIn(0f, 1f) * size.width
        drawLine(
            color = markerColor,
            start = Offset(markerX, 0f),
            end = Offset(markerX, size.height),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** The step time ring: progress on the outside, how much is left on the inside. */
@Composable
fun StepRing(
    progress: Float,
    accent: Color,
    modifier: Modifier = Modifier,
    diameter: Dp = 116.dp,
    centerText: String,
    /** The mark the pour should end by, as a share of the step, 0..1. */
    markerFraction: Float? = null,
    /** How much of the pour is already done, 0..1: it fills the ring with water. */
    fillFraction: Float = 0f,
    waterColor: Color = AppTheme.accents.water,
) {
    val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val markerColor = MaterialTheme.colorScheme.onSurface
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        label = "stepProgress",
    )
    // The level catches up with the target smoothly: the weight arrives from the scale in
    // jerks, and without smoothing the water would twitch along with it.
    val level by animateFloatAsState(
        targetValue = fillFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 400, easing = LinearEasing),
        label = "waterLevel",
    )
    // The wave runs on its own — the water must not look frozen.
    val waves = rememberInfiniteTransition(label = "water")
    val phase by waves.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(WAVE_PERIOD_MS, easing = LinearEasing),
        ),
        label = "waterPhase",
    )

    Box(
        modifier = modifier.size(diameter),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(diameter)) {
            val stroke = (diameter.value * 0.055f).coerceIn(4f, 7f).dp.toPx()
            val inset = stroke / 2
            if (level > 0f) drawWater(level, phase, stroke, waterColor)
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )

            if (markerFraction != null && markerFraction > 0f) {
                val angle = Math.toRadians((-90f + 360f * markerFraction.coerceIn(0f, 1f)).toDouble())
                val radius = (size.minDimension - stroke) / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    color = markerColor,
                    radius = stroke * 0.28f,
                    center = Offset(
                        x = center.x + radius * kotlin.math.cos(angle).toFloat(),
                        y = center.y + radius * kotlin.math.sin(angle).toFloat(),
                    ),
                )
            }
        }
        // The figure alone, without a word under it: a countdown inside a running ring is not
        // taken for anything else, and the caption only bit into the circle.
        // Размер кольца фиксирован, поэтому подбираем только цифры внутри него.
        BasicText(
            text = centerText,
            style = MaterialTheme.typography.headlineMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                lineHeight = TextUnit.Unspecified,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.headlineMedium.fontSize),
            modifier = Modifier.width(diameter * 0.7f).heightIn(max = diameter * 0.7f),
        )
    }
}

/** The period of the running wave: noticeable, but not flickering. */
private const val WAVE_PERIOD_MS = 3600
private const val WAVE_AMPLITUDE_DP = 1.5f
private const val WAVE_COUNT = 2f
private const val WAVE_STEP_PX = 4f

/**
 * The water inside the ring. The surface is a sine of two waves: a straight line would read as
 * a progress bar fill rather than as a liquid.
 */
private fun DrawScope.drawWater(level: Float, phase: Float, stroke: Float, color: Color) {
    val inner = Path().apply {
        addOval(Rect(stroke, stroke, size.width - stroke, size.height - stroke))
    }
    clipPath(inner) {
        val surface = size.height * (1f - level)
        // A full ring has no use for a wave: the water has nowhere to splash.
        val amplitude = if (level >= 1f) 0f else WAVE_AMPLITUDE_DP.dp.toPx()
        val water = Path().apply {
            moveTo(0f, surface)
            var x = 0f
            while (x <= size.width) {
                val angle = x / size.width * 2f * Math.PI.toFloat() * WAVE_COUNT + phase
                lineTo(x, surface + amplitude * sin(angle))
                x += WAVE_STEP_PX
            }
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(water, color.copy(alpha = 0.13f))
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    /**
     * The tile is pressed: that is how the dose is entered. The press lives here rather than on
     * a button outside — a button clips its content to its own round shape, and the first letter
     * of the label was bitten off.
     */
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {}.then(
            if (onClick == null) {
                Modifier
            } else {
                // The pressable area is wider than the text, but the text itself stays put: the
                // offset back is exactly the frame that was added. Without the frame the rounded
                // edge of the backing would bite off the first letter.
                Modifier
                    .offset(x = -TileClickPadding, y = -TileClickInset)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClick = onClick)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = TileClickPadding, vertical = TileClickInset)
            }
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = value,
                style = if (AppTheme.isClassic) ClassicMetricValueStyle else MetricValueStyle,
                color = valueColor,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
            if (unit != null) {
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
    }
}

/** The frame of a pressable tile: this much backing stays left and right of the text. */
private val TileClickPadding = 8.dp
private val TileClickInset = 2.dp

/** The strip of recipe steps: where we are now and how much is left. */
@Composable
fun StepTimeline(
    stepCount: Int,
    currentIndex: Int,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    val inactive = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(stepCount) { index ->
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
            ) {
                drawRoundRect(
                    color = when {
                        index == currentIndex -> accent
                        index < currentIndex -> accent.copy(alpha = 0.45f)
                        else -> inactive
                    },
                    cornerRadius = CornerRadius(size.height / 2, size.height / 2),
                )
            }
        }
    }
}
