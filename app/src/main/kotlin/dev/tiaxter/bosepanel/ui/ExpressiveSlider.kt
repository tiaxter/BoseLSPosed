package dev.tiaxter.bosepanel.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Slider a passi interi. [onChange] segue il dito, [onCommit] arriva al rilascio:
 * alle cuffie si invia un solo comando per gesto.
 */
@Composable
fun ExpressiveSlider(
    value: Int,
    range: IntRange,
    label: String,
    onCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
    centered: Boolean = false,
    trackHeight: Dp = 40.dp,
    handleHeight: Dp = 52.dp,
    onChange: (Int) -> Unit = {},
) {
    var live by remember(value, resetKey) { mutableIntStateOf(value) }
    val commit by rememberUpdatedState(onCommit)
    val change by rememberUpdatedState(onChange)
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.secondaryContainer
    val span = max(1, range.last - range.first)

    fun valueAt(x: Float, width: Int): Int =
        (range.first + x / max(1, width) * span).roundToInt().coerceIn(range.first, range.last)

    fun move(to: Int) {
        if (to == live) return
        live = to
        change(to)
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(handleHeight)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = live.toFloat(),
                    range = range.first.toFloat()..range.last.toFloat(),
                    steps = span - 1,
                )
                setProgress { target ->
                    move(target.roundToInt().coerceIn(range.first, range.last))
                    commit(live)
                    true
                }
            }
            .pointerInput(value, resetKey, range) {
                detectTapGestures { offset ->
                    move(valueAt(offset.x, size.width))
                    commit(live)
                }
            }
            .pointerInput(value, resetKey, range) {
                detectHorizontalDragGestures(
                    onDragEnd = { commit(live) },
                    onDragCancel = { commit(live) },
                ) { pointer, _ ->
                    pointer.consume()
                    move(valueAt(pointer.position.x, size.width))
                }
            },
    ) {
        val handle = 4.dp.toPx()
        val gap = (if (centered) 5.dp else 6.dp).toPx()
        val outer = min(14.dp.toPx(), trackHeight.toPx() / 2)
        val inner = if (centered) 3.dp.toPx() else 4.dp.toPx()
        val x = handle / 2 + (live - range.first).toFloat() / span * (size.width - handle)
        val left = x - handle / 2 - gap
        val right = x + handle / 2 + gap

        if (centered) {
            val zero = size.width / 2
            segment(0f, min(left, zero), trackHeight.toPx(), outer, inner, inactive)
            segment(max(right, zero), size.width, trackHeight.toPx(), inner, outer, inactive)
            if (abs(x - zero) > gap) {
                if (x > zero) segment(zero, left, trackHeight.toPx(), inner, inner, active)
                else segment(right, zero, trackHeight.toPx(), inner, inner, active)
            }
        } else {
            segment(0f, left, trackHeight.toPx(), outer, inner, active)
            segment(right, size.width, trackHeight.toPx(), inner, outer, inactive)
        }
        drawRoundRect(
            color = active,
            topLeft = Offset(x - handle / 2, 0f),
            size = Size(handle, size.height),
            cornerRadius = CornerRadius(handle / 2),
        )
    }
}

/** Tratto con raggi diversi ai due estremi. */
private fun DrawScope.segment(from: Float, to: Float, height: Float, startRadius: Float, endRadius: Float, color: Color) {
    val width = to - from
    if (width <= 0f) return
    val top = (size.height - height) / 2
    val path = Path().apply {
        addRoundRect(
            RoundRect(
                left = from,
                top = top,
                right = to,
                bottom = top + height,
                topLeftCornerRadius = CornerRadius(min(startRadius, width / 2)),
                topRightCornerRadius = CornerRadius(min(endRadius, width / 2)),
                bottomRightCornerRadius = CornerRadius(min(endRadius, width / 2)),
                bottomLeftCornerRadius = CornerRadius(min(startRadius, width / 2)),
            ),
        )
    }
    drawPath(path, color)
}
