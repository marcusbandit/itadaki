package mihon.bandit.library

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Moves a cover straight to its new spot when the covers around it come, go or change order. */
@Composable
internal fun Modifier.glide(scope: LazyGridItemScope): Modifier {
    val motion = MaterialTheme.motionScheme
    return with(scope) {
        animateItem(
            fadeInSpec = motion.fastEffectsSpec(),
            placementSpec = motion.defaultSpatialSpec(),
            fadeOutSpec = motion.fastEffectsSpec(),
        )
    }
}

/** The same as the grid's [glide] for the library's list. */
@Composable
internal fun Modifier.glide(scope: LazyItemScope): Modifier {
    val motion = MaterialTheme.motionScheme
    return with(scope) {
        animateItem(
            fadeInSpec = motion.fastEffectsSpec(),
            placementSpec = motion.defaultSpatialSpec(),
            fadeOutSpec = motion.fastEffectsSpec(),
        )
    }
}

@Composable
internal fun LazyGridState.KeepTopInView(items: List<Any>, searchQuery: String?) {
    KeepTopInView(
        items = items,
        searchQuery = searchQuery,
        isAtTop = { firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0 },
        scrollToTop = { requestScrollToItem(0) },
    )
}

@Composable
internal fun LazyListState.KeepTopInView(items: List<Any>, searchQuery: String?) {
    KeepTopInView(
        items = items,
        searchQuery = searchQuery,
        isAtTop = { firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0 },
        scrollToTop = { requestScrollToItem(0) },
    )
}

/**
 * Lazy layouts hold on to the first item in view when [items] change, which would scroll the ones that come before it
 * out of sight. At the top the new first item shows instead, and a changed [searchQuery] starts from the top.
 */
@Composable
private fun KeepTopInView(
    items: List<Any>,
    searchQuery: String?,
    isAtTop: () -> Boolean,
    scrollToTop: () -> Unit,
) {
    val query = searchQuery.orEmpty()
    var shownQuery by rememberSaveable { mutableStateOf(query) }
    DisposableEffect(items, query) {
        if (query != shownQuery || isAtTop()) scrollToTop()
        shownQuery = query
        onDispose {}
    }
}
