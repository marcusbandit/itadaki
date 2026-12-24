package tachiyomi.presentation.core.components.material

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** How far below the top of the content the indicator settles while refreshing. */
private val IndicatorRestingOffset = 16.dp

/**
 * @param refreshing Whether the layout is currently refreshing
 * @param onRefresh Lambda which is invoked when a swipe to refresh gesture is completed.
 * @param enabled Whether the the layout should react to swipe gestures or not.
 * @param indicatorPadding Content padding for the indicator, to inset the indicator in if required.
 * @param content The content containing a vertically scrollable composable.
 */
@Composable
fun PullRefresh(
    refreshing: Boolean,
    enabled: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    val state = rememberPullToRefreshState()
    Box(
        modifier = modifier
            .pullToRefresh(
                isRefreshing = refreshing,
                state = state,
                enabled = enabled,
                onRefresh = onRefresh,
            ),
    ) {
        content()

        PullRefreshIndicator(
            state = state,
            refreshing = refreshing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(indicatorPadding),
        )
    }
}

/**
 * Grows whole out of nothing below [Modifier.padding], instead of sliding out from behind an edge that cuts it off,
 * which over a transparent app bar looked clipped by nothing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PullRefreshIndicator(state: PullToRefreshState, refreshing: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.graphicsLayer {
            val pulled = state.distanceFraction
            val grown = pulled.coerceIn(0f, 1f)
            // Keeps the shrunk indicator's top edge at its resting offset times how far it's pulled
            translationY = size.height / 2 * (grown - 1f) + IndicatorRestingOffset.toPx() * pulled
            scaleX = grown
            scaleY = grown
            alpha = grown
        },
    ) {
        Crossfade(targetState = refreshing, label = "PullRefreshIndicator") { isRefreshing ->
            val containerColor = MaterialTheme.colorScheme.primaryContainer
            val color = MaterialTheme.colorScheme.onPrimaryContainer
            if (isRefreshing) {
                ContainedLoadingIndicator(containerColor = containerColor, indicatorColor = color)
            } else {
                ContainedLoadingIndicator(
                    progress = { state.distanceFraction },
                    containerColor = containerColor,
                    indicatorColor = color,
                )
            }
        }
    }
}
