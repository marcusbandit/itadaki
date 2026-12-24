package mihon.bandit.series

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FadeHeight = 32.dp

/**
 * The app bar's background on a series' page, at [alpha]. Until it's solid it fades out below the bar, so the cover's
 * backdrop scrolling under it shows no hard edge.
 */
@Composable
internal fun Modifier.seriesBarBackground(alpha: () -> Float): Modifier {
    val color = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
    return drawBehind {
        val shown = alpha().coerceIn(0f, 1f)
        if (shown == 0f) return@drawBehind
        val fade = FadeHeight.toPx() * (1f - shown)
        val height = size.height + fade
        drawRect(
            brush = Brush.verticalGradient(
                0f to color,
                size.height / height to color,
                1f to Color.Transparent,
                endY = height,
            ),
            size = Size(size.width, height),
            alpha = shown,
        )
    }
}
