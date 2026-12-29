package mihon.bandit.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp

private val PanelGap = 8.dp

/**
 * Slides [panel] in over the right half while it's [isOpen]. The library's [content] gets padding that keeps it on the
 * left half from the start, so its covers glide there once rather than being laid out anew in every frame.
 */
@Composable
internal fun WithSettingsPanel(
    isOpen: Boolean,
    contentPadding: PaddingValues,
    panel: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val panelWidth = rightHalfWidth()
    val endPadding = contentPadding.calculateEndPadding(layoutDirection)
    Box(modifier = Modifier.fillMaxSize()) {
        content(
            if (isOpen) {
                PaddingValues(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    top = contentPadding.calculateTopPadding(),
                    end = endPadding + panelWidth + RightHalfMargin + PanelGap,
                    bottom = contentPadding.calculateBottomPadding(),
                )
            } else {
                contentPadding
            },
        )
        AnimatedVisibility(
            visible = isOpen,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(
                    top = contentPadding.calculateTopPadding() + 4.dp,
                    end = endPadding + RightHalfMargin,
                    bottom = contentPadding.calculateBottomPadding() + RightHalfMargin,
                ),
            enter = slideInHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) { it / 3 } +
                fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = slideOutHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 3 } +
                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            Surface(
                modifier = Modifier.width(panelWidth),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                panel()
            }
        }
    }
}
