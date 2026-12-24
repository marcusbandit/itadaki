package mihon.bandit.series

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Shape
import eu.kanade.tachiyomi.ui.manga.ChapterList
import eu.kanade.tachiyomi.ui.manga.MangaViewModel
import mihon.bandit.ui.SegmentGroupCorner
import mihon.bandit.ui.segmentShape

internal val NextChapterShape = RoundedCornerShape(SegmentGroupCorner)

internal val MangaViewModel.State.Success.nextChapterId: Long?
    get() = nextChapter?.id

/** Whether every chapter has been read, not just the ones a filter lets through. */
internal val MangaViewModel.State.Success.isCaughtUp: Boolean
    get() = unfilteredChapters.isNotEmpty() && unfilteredChapters.all { it.read }

/** The chapter list as [shown], and as it is with the read chapters [unfolded]. */
@Immutable
internal data class SeriesRows(
    val shown: List<ChapterList>,
    val unfolded: List<ChapterList>,
    val onToggleFold: () -> Unit,
    val onToggleVersions: (ChapterList.Item) -> Unit,
    private val expandedChapters: Set<Long>,
) {
    fun shapeAt(index: Int): Shape {
        return segmentShape(
            isFirst = !shown.getOrNull(index - 1).isRow(),
            isLast = !shown.getOrNull(index + 1).isRow(),
        )
    }

    fun isExpanded(item: ChapterList.Item): Boolean = item.chapterKey in expandedChapters

    private fun ChapterList?.isRow() =
        this is ChapterList.Item || this is ChapterList.ReadFold || this is ChapterList.Version
}

/** [chapters] with the read ones folded, unless a filter already picks what shows, and the versions asked for. */
@Composable
internal fun rememberSeriesRows(
    chapters: List<ChapterList>,
    descending: Boolean,
    filterActive: Boolean,
): SeriesRows {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var expandedChapters by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    return remember(chapters, descending, filterActive, expanded, expandedChapters) {
        SeriesRows(
            shown = (if (filterActive) chapters else chapters.foldRead(descending, expanded))
                .withVersions(expandedChapters),
            unfolded = (if (filterActive) chapters else chapters.foldRead(descending, expanded = true))
                .withVersions(expandedChapters),
            onToggleFold = { expanded = !expanded },
            onToggleVersions = { item ->
                val key = item.chapterKey
                expandedChapters = if (key in expandedChapters) expandedChapters - key else expandedChapters + key
            },
            expandedChapters = expandedChapters,
        )
    }
}

/** [this] with the other versions of the chapters in [expandedChapters] right below them. */
private fun List<ChapterList>.withVersions(expandedChapters: Set<Long>): List<ChapterList> {
    if (expandedChapters.isEmpty()) return this
    return flatMap { row ->
        if (row !is ChapterList.Item || row.chapterKey !in expandedChapters || row.otherVersions.isEmpty()) {
            return@flatMap listOf(row)
        }
        listOf(row) + row.otherVersions.map(ChapterList::Version)
    }
}
