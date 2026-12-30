package mihon.bandit.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Between the window's edge and what stands on the right half of an unfolded phone. */
internal val RightHalfMargin = 12.dp

/** Keeps what stands on the right half off the hinge. */
private val HingeMargin = 8.dp

/** The width of what stands on the right half of an unfolded phone, whose hinge is in the middle of the window. */
@Composable
internal fun rightHalfWidth(): Dp {
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return windowWidth / 2 - HingeMargin - RightHalfMargin
}

/**
 * Shows [card] on the right half, beside [toolbar], which has the whole width without one. All of it moves with one
 * animation, so the header has its new height the moment the card is gone.
 */
@Composable
internal fun LibraryHeader(card: (@Composable () -> Unit)?, toolbar: @Composable () -> Unit) {
    var lastCard by remember { mutableStateOf(card) }
    if (card != null) lastCard = card
    val cardShare by animateFloatAsState(
        targetValue = if (card != null) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "cardShare",
    )
    val isCardThere by remember { derivedStateOf { cardShare > 0f } }
    Row {
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = (CompactCardHeight - TopAppBarDefaults.TopAppBarExpandedHeight) / 2 * cardShare),
        ) {
            toolbar()
        }
        if (isCardThere) {
            Box(
                modifier = Modifier
                    .shareOfWidth { cardShare }
                    .graphicsLayer { alpha = cardShare }
                    .windowInsetsPadding(TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Top))
                    .padding(end = RightHalfMargin)
                    .width(rightHalfWidth()),
            ) {
                lastCard?.invoke()
            }
        }
    }
}

/** Gives the content [share] of its width and no height, which the toolbar beside it decides. */
private fun Modifier.shareOfWidth(share: () -> Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    layout((placeable.width * share()).roundToInt(), 0) { placeable.placeRelative(0, 0) }
}
