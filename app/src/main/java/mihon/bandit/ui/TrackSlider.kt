package mihon.bandit.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Remove
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A thick slider with [valueText] in its middle and minus and plus inside its ends. A drag moves the value from where
 * the finger lands, across [valueRange] over the whole width, and the ends step by one and repeat while held. Grey
 * while not [isActive]. [minFill] keeps a sliver of fill at the lowest value.
 */
@Composable
fun TrackSlider(
    value: Int,
    valueRange: IntRange,
    label: String,
    valueText: String,
    lessLabel: String,
    moreLabel: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    minFill: Float = 0f,
) {
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val change: (Int) -> Unit = { target ->
        val coerced = target.coerceIn(valueRange)
        if (coerced != currentValue) currentOnValueChange(coerced)
    }
    val span = (valueRange.last - valueRange.first).coerceAtLeast(1)
    val fraction = ((value - valueRange.first) / span.toFloat()).coerceIn(0f, 1f).coerceAtLeast(minFill)
    val fillColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val onFillColor = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.surface

    // Less stays on the left in every language
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .height(TrackHeight)
                .clip(TrackShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .semantics {
                    contentDescription = label
                    stateDescription = valueText
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = value.toFloat(),
                        range = valueRange.first.toFloat()..valueRange.last.toFloat(),
                        steps = (span - 1).coerceAtLeast(0),
                    )
                    setProgress { target ->
                        change(target.roundToInt())
                        true
                    }
                }
                .pointerInput(valueRange) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val endWidth = EndWidth.toPx()
                        val step = when {
                            down.position.x < endWidth -> -1
                            down.position.x > size.width - endWidth -> 1
                            else -> 0
                        }
                        var hasStepped = false
                        var repeatAt = SystemClock.uptimeMillis() + REPEAT_DELAY_MS
                        var dragStartX = Float.NaN
                        var dragStartValue = 0

                        while (true) {
                            val holding = step != 0 && dragStartX.isNaN()
                            val event = if (holding) {
                                val wait = (repeatAt - SystemClock.uptimeMillis()).coerceAtLeast(1)
                                withTimeoutOrNull(wait) { awaitPointerEvent() }
                            } else {
                                awaitPointerEvent()
                            }
                            if (event == null) {
                                change(currentValue + step)
                                hasStepped = true
                                repeatAt += REPEAT_INTERVAL_MS
                                continue
                            }
                            val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (pointer.isConsumed) break
                            if (!pointer.pressed) {
                                if (holding && !hasStepped) change(currentValue + step)
                                break
                            }
                            val moved = pointer.position - down.position
                            // Moving up or down first is a scroll of the page around the slider
                            val isScroll = abs(moved.y) > viewConfiguration.touchSlop && abs(moved.y) > abs(moved.x)
                            if (dragStartX.isNaN() && isScroll) break
                            if (dragStartX.isNaN() && abs(moved.x) > viewConfiguration.touchSlop) {
                                dragStartX = pointer.position.x
                                dragStartValue = currentValue
                            }
                            if (!dragStartX.isNaN()) {
                                val dragged = (pointer.position.x - dragStartX) / size.width * span
                                change(dragStartValue + dragged.roundToInt())
                                pointer.consume()
                            }
                        }
                    }
                },
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .background(fillColor, FillShape),
                )
            }
            TrackLabels(
                text = valueText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lessLabel = lessLabel,
                moreLabel = moreLabel,
                onStep = { change(currentValue + it) },
            )
            // The same labels again in the fill's own colour, cut to the fill
            TrackLabels(
                text = valueText,
                color = onFillColor,
                lessLabel = lessLabel,
                moreLabel = moreLabel,
                onStep = null,
                modifier = Modifier.drawWithContent {
                    clipRect(right = size.width * fraction) { this@drawWithContent.drawContent() }
                },
            )
        }
    }
}

@Composable
private fun BoxScope.TrackLabels(
    text: String,
    color: Color,
    lessLabel: String,
    moreLabel: String,
    onStep: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.matchParentSize()) {
        Text(
            text = text,
            modifier = Modifier
                .align(Alignment.Center)
                .clearAndSetSemantics {},
            color = color,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
        )
        StepLabel(MaterialSymbols.Rounded.Remove, lessLabel, color, Alignment.CenterStart, onStep?.let { { it(-1) } })
        StepLabel(MaterialSymbols.Rounded.Add, moreLabel, color, Alignment.CenterEnd, onStep?.let { { it(1) } })
    }
}

/**
 * A step button drawn inside the track. The track handles its touches; [onStep] only serves accessibility, and the
 * copy without it is left out of it.
 */
@Composable
private fun BoxScope.StepLabel(
    icon: ImageVector,
    name: String,
    color: Color,
    alignment: Alignment,
    onStep: (() -> Unit)?,
) {
    Box(
        modifier = Modifier
            .align(alignment)
            .size(width = EndWidth, height = TrackHeight)
            .then(
                if (onStep != null) {
                    Modifier.semantics {
                        contentDescription = name
                        role = Role.Button
                        onClick {
                            onStep()
                            true
                        }
                    }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
    }
}

private val TrackHeight = 48.dp
private val EndWidth = 44.dp
private val TrackShape = RoundedCornerShape(16.dp)
private val FillShape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp, topEnd = 6.dp, bottomEnd = 6.dp)

private const val REPEAT_DELAY_MS = 350L
private const val REPEAT_INTERVAL_MS = 60L
