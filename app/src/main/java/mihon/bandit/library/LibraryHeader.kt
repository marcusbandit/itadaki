package mihon.bandit.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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

/** Shows [card] on the right half, beside [toolbar], which has the whole width without one. */
@Composable
internal fun LibraryHeader(card: (@Composable () -> Unit)?, toolbar: @Composable () -> Unit) {
    var lastCard by remember { mutableStateOf(card) }
    if (card != null) lastCard = card
    val toolbarMargin by animateDpAsState(
        targetValue = if (card != null) (CompactCardHeight - TopAppBarDefaults.TopAppBarExpandedHeight) / 2 else 0.dp,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "toolbarMargin",
    )
    Row {
        Box(
            modifier = Modifier
                .weight(1f)
                // The bounce at the end of the animation goes below zero
                .padding(vertical = toolbarMargin.coerceAtLeast(0.dp)),
        ) {
            toolbar()
        }
        AnimatedVisibility(
            visible = card != null,
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + expandHorizontally(),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkHorizontally(),
        ) {
            Box(
                modifier = Modifier
                    .windowInsetsPadding(TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Top))
                    .padding(end = RightHalfMargin)
                    .width(rightHalfWidth()),
            ) {
                lastCard?.invoke()
            }
        }
    }
}
