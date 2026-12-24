package mihon.core.navigation

import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope

// In widths of the window
private const val AWAY = 2

/**
 * Keeps pointer input from entries animating out, so a repeated tap can't act on a screen that already left. New
 * touches go to the screen below instead, which can be used before the leaving one is gone. That includes its back arrow:
 * two taps go back twice, like two back gestures.
 */
@Composable
internal fun <T : Any> rememberLeavingEntryInputNavEntryDecorator(): NavEntryDecorator<T> {
    return remember {
        NavEntryDecorator { entry ->
            val leaving = LocalNavAnimatedContentScope.current.transition.targetState == EnterExitState.PostExit
            // The window's width, as an entry can be one narrow pane of it
            val away = LocalWindowInfo.current.containerSize.width.toFloat() * AWAY
            Box(
                modifier = Modifier
                    // Drawn where it was but laid out off the screen, as a screen in reach would take the touch
                    // even if it didn't use it
                    .drawWithContent {
                        translate(left = if (leaving) -away else 0f) { this@drawWithContent.drawContent() }
                    }
                    .graphicsLayer { translationX = if (leaving) away else 0f }
                    // Touches that began before it left still reach it
                    .pointerInput(leaving) {
                        if (!leaving) return@pointerInput
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        }
                    },
                propagateMinConstraints = true,
            ) {
                entry.Content()
            }
        }
    }
}
