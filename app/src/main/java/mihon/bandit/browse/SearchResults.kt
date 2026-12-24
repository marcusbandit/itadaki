package mihon.bandit.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.components.GlobalSearchCardRow
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.SearchItemResult
import eu.kanade.tachiyomi.util.system.LocaleHelper
import kotlinx.coroutines.flow.first
import mihon.bandit.ui.GroupHeader
import mihon.bandit.ui.segment
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowForward
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.model.legacyLang
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Global search results, one card row per source. Sources with titles come first, then the ones still searching and
 * the ones that failed, in the order [items] has them. Sources without titles go last, one line each.
 */
internal fun LazyListScope.searchResults(
    items: Map<Source, SearchItemResult>,
    fromSourceId: Long?,
    getManga: @Composable (Manga) -> State<Manga>,
    onClickSource: (Source) -> Unit,
    onClickItem: (Manga) -> Unit,
    onLongClickItem: (Manga) -> Unit,
    onRetry: (Source) -> Unit,
) {
    val (ordered, empty) = arrangeSearchResults(items)

    itemsIndexed(ordered, key = { _, (source, _) -> source.id }) { index, (source, result) ->
        Column(
            modifier = Modifier
                .animateItem()
                .segment(isFirst = index == 0, isLast = index == ordered.lastIndex),
        ) {
            SourceHeader(
                title = sourceTitle(source, fromSourceId),
                language = sourceLanguage(source),
                isLoading = result == SearchItemResult.Loading,
                onClick = { onClickSource(source) },
            )
            when (result) {
                SearchItemResult.Loading -> LoadingCovers()
                is SearchItemResult.Success -> GlobalSearchCardRow(
                    titles = result.result,
                    getManga = getManga,
                    onClick = onClickItem,
                    onLongClick = onLongClickItem,
                )
                is SearchItemResult.Error -> SearchError(
                    message = result.throwable.message,
                    onRetry = { onRetry(source) },
                )
            }
        }
    }

    if (empty.isEmpty()) return
    item(key = "no-results") {
        GroupHeader(text = stringResource(MR.strings.no_results_found), modifier = Modifier.animateItem())
    }
    itemsIndexed(empty, key = { _, source -> source.id }) { index, source ->
        Row(
            modifier = Modifier
                .animateItem()
                .segment(isFirst = index == 0, isLast = index == empty.lastIndex)
                .clickable { onClickSource(source) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = sourceTitle(source, fromSourceId),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sourceLanguage(source),
                modifier = Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/**
 * The state for a list of [searchResults] of [items]. It holds the list at its top until the reader scrolls it, since
 * the list would otherwise follow the first card down when that card moves to a later group, and again for each new
 * search.
 */
@Composable
internal fun rememberSearchResultsListState(items: Map<*, SearchItemResult>): LazyListState {
    val state = rememberLazyListState()
    var scrolled by rememberSaveable { mutableStateOf(false) }
    // A new search starts with no results, as every source searches or none is shown until it has titles
    val hasNoResults = items.values.all { it == SearchItemResult.Loading }
    LaunchedEffect(hasNoResults) {
        if (hasNoResults) scrolled = false
    }
    LaunchedEffect(state, scrolled) {
        if (scrolled) return@LaunchedEffect
        snapshotFlow { state.isScrollInProgress }.first { it }
        scrolled = true
    }
    val holdTop = !scrolled && !state.isScrollInProgress
    SideEffect {
        if (holdTop) state.requestScrollToItem(0)
    }
    return state
}

/**
 * Splits [items] into the cards shown, sources with titles first, then the ones searching and the ones that failed,
 * each in the order [items] has them, and the sources without titles.
 */
internal fun <S> arrangeSearchResults(
    items: Map<S, SearchItemResult>,
): Pair<List<Pair<S, SearchItemResult>>, List<S>> {
    val (empty, shown) = items.toList().partition { (_, result) ->
        result is SearchItemResult.Success && result.isEmpty
    }
    val ordered = shown.sortedBy { (_, result) ->
        when (result) {
            is SearchItemResult.Success -> 0
            SearchItemResult.Loading -> 1
            is SearchItemResult.Error -> 2
        }
    }
    return ordered to empty.map { it.first }
}

private fun sourceTitle(source: Source, fromSourceId: Long?): String {
    return if (source.id == fromSourceId) "▶ ${source.name}" else source.name
}

private fun sourceLanguage(source: Source): String = LocaleHelper.getLocalizedDisplayName(source.legacyLang)

@Composable
private fun SourceHeader(title: String, language: String, isLoading: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = language,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(16.dp),
                strokeWidth = 2.dp,
            )
        }
        Icon(
            imageVector = MaterialSymbols.AutoMirroredRounded.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val PlaceholderShape = RoundedCornerShape(20.dp)
private const val PLACEHOLDER_COUNT = 10

/** Stands in for the covers while a source searches, at their size, so the list doesn't jump when they arrive. */
@Composable
private fun LoadingCovers() {
    val color = MaterialTheme.colorScheme.surfaceContainerHighest
    LazyRow(
        contentPadding = PaddingValues(8.dp),
        userScrollEnabled = false,
    ) {
        items(PLACEHOLDER_COUNT) {
            Column(
                modifier = Modifier
                    .width(96.dp)
                    .padding(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(PlaceholderShape)
                        .background(color),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                ) {
                    // An empty title, so the bars get the real title's height at any font scale.
                    Text(
                        text = "",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        minLines = 2,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Column(
                        modifier = Modifier.matchParentSize(),
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        TitleBar(fraction = 0.8f, color = color)
                        TitleBar(fraction = 0.5f, color = color)
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleBar(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth(fraction)
            .height(10.dp)
            .clip(PlaceholderShape)
            .background(color),
    )
}

@Composable
private fun SearchError(message: String?, onRetry: () -> Unit) {
    Row(
        modifier = Modifier.padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message ?: stringResource(MR.strings.unknown_error),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = onRetry) {
            Text(text = stringResource(MR.strings.action_retry))
        }
    }
}
