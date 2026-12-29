package mihon.bandit.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt

/** Scrolls the card above the library's covers away with them, and back once they're at their top again. */
@Composable
internal fun rememberCollapsingCardBehavior(hasCard: Boolean): TopAppBarScrollBehavior {
    // Without a card there is no height to stop at, and the covers would never get to scroll
    val canScroll by rememberUpdatedState(hasCard)
    return TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState(), canScroll = { canScroll })
}

/** Shows [card] as far as it isn't scrolled away. It folds up when it goes, and back open when it returns. */
@Composable
internal fun CollapsingCard(
    scrollBehavior: TopAppBarScrollBehavior,
    card: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var lastCard by remember { mutableStateOf(card) }
    if (card != null) lastCard = card
    val shownShare by animateFloatAsState(
        targetValue = if (card != null) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "cardShare",
        finishedListener = {
            if (it == 0f) {
                lastCard = null
                // It comes back open, whatever the scroll position it left at
                scrollBehavior.state.heightOffset = 0f
            }
        },
    )
    val content = lastCard ?: return
    Box(
        modifier = modifier
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                scrollBehavior.state.heightOffsetLimit = -placeable.height.toFloat()
                val offset = scrollBehavior.state.heightOffset.roundToInt()
                val height = ((placeable.height + offset).coerceAtLeast(0) * shownShare).roundToInt()
                layout(placeable.width, height) {
                    placeable.placeWithLayer(0, height - placeable.height) { alpha = shownShare }
                }
            },
    ) {
        content()
    }
}
