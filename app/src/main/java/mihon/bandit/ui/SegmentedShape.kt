package mihon.bandit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

internal val SegmentGap = 2.dp
internal val SegmentGroupCorner = 24.dp
private val SegmentCorner = 6.dp

/** The room between the screen's edge and a card of rows. */
internal val SegmentMargin = 16.dp

/** The shape of a row in a group of rows that read as one card. */
internal fun segmentShape(isFirst: Boolean, isLast: Boolean): Shape {
    val top = if (isFirst) SegmentGroupCorner else SegmentCorner
    val bottom = if (isLast) SegmentGroupCorner else SegmentCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** Makes a row one segment of a card of rows. Goes before the row's click handling, so its ripple keeps the shape. */
@Composable
internal fun Modifier.segment(
    isFirst: Boolean,
    isLast: Boolean,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
): Modifier {
    return padding(start = SegmentMargin, end = SegmentMargin, bottom = SegmentGap)
        .clip(segmentShape(isFirst, isLast))
        .background(color)
}
