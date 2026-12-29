package mihon.bandit.library

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** How much of [page] shows while the pager is at [position], from 0 to 1. */
internal fun pageShare(page: Int, position: Float): Float = (1f - abs(position - page)).coerceAtLeast(0f)

/**
 * Where the library's tabs stand between its pages. They follow the finger while it swipes, so they never move on their
 * own under it. A tap goes straight to its tab, without opening the ones the pages pass on the way.
 */
@Stable
internal class TabStripState(
    private val pagerState: PagerState,
    private val scope: CoroutineScope,
    private val animationSpec: FiniteAnimationSpec<Float>,
) {
    private var tappedPage by mutableStateOf<Int?>(null)
    private var tapCount = 0

    // The shares when the tabs last stopped following one thing to follow another, and how far they've caught up
    private var startShares by mutableStateOf(FloatArray(0))
    private var progress by mutableFloatStateOf(1f)
    private var catchUp: Job? = null

    /** How far the reader moved the strip itself away from the current tab. */
    private var dragged by mutableFloatStateOf(0f)

    private var followedOffset by mutableFloatStateOf(0f)

    var maxOffset by mutableFloatStateOf(0f)
        private set

    /** The strip's scroll offset. */
    val offset: Float
        get() = (followedOffset + dragged).coerceIn(0f, maxOffset)

    val selectedPage: Int
        get() = tappedPage ?: pagerState.currentPage

    val isMoving: Boolean
        get() = tappedPage != null || pagerState.isScrollInProgress

    /** How much [page] is the current one, from 0 to 1. The shares of all pages add up to 1. */
    fun share(page: Int): Float {
        val tapped = tappedPage
        val share = when (tapped) {
            null -> pageShare(page, pagerState.currentPage + pagerState.currentPageOffsetFraction)
            page -> 1f
            else -> 0f
        }
        return if (progress == 1f) share else lerp(startShares.getOrElse(page) { 0f }, share, progress)
    }

    fun share(pages: List<Int>): Float = pages.fold(0f) { sum, page -> sum + share(page) }.coerceIn(0f, 1f)

    fun open(page: Int) {
        val tap = ++tapCount
        goAfter(page)
        scope.launch {
            try {
                pagerState.animateScrollToPage(page)
            } finally {
                // A finger on the pages stops the scroll halfway, and the tabs go on from there
                if (tap == tapCount) goAfter(null)
            }
        }
    }

    /** Leaves what the tabs followed for the tapped [page], or for the pager when it's null. */
    private fun goAfter(page: Int?) {
        startShares = FloatArray(pagerState.pageCount, ::share)
        tappedPage = page
        progress = 0f
        catchUp?.cancel()
        catchUp = scope.launch {
            animate(0f, 1f, animationSpec = animationSpec) { value, _ -> progress = value }
        }
    }

    /** Scrolls the strip to [offset], which shows the current tab, as far as [max] allows. */
    fun follow(offset: Float, max: Float) {
        followedOffset = offset.coerceIn(0f, max)
        maxOffset = max
    }

    /** Scrolls the strip and returns how much of [delta] it took. */
    fun dragBy(delta: Float): Float {
        val oldOffset = offset
        val newOffset = (oldOffset + delta).coerceIn(0f, maxOffset)
        dragged = newOffset - followedOffset
        return newOffset - oldOffset
    }

    suspend fun returnToCurrentTab() {
        animate(dragged, 0f, animationSpec = animationSpec) { value, _ -> dragged = value }
    }
}

@Composable
internal fun rememberTabStripState(pagerState: PagerState): TabStripState {
    val scope = rememberCoroutineScope()
    // A spatial spring would carry the tabs past their place
    val animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val state = remember(pagerState, animationSpec) { TabStripState(pagerState, scope, animationSpec) }
    LaunchedEffect(state) {
        snapshotFlow { state.isMoving }.collect { isMoving -> if (isMoving) state.returnToCurrentTab() }
    }
    return state
}
