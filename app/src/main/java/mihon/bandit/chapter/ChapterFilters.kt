package mihon.bandit.chapter

import eu.kanade.domain.manga.model.downloadedFilter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.applyFilter
import tachiyomi.source.local.isLocal

/** Whether a chapter passes the series' chapter filters, judged on all its versions. */
fun Manga.chapterFilter(downloadedOnly: Boolean): (ChapterState) -> Boolean {
    val unreadFilter = unreadFilter
    val bookmarkedFilter = bookmarkedFilter
    val downloadedFilter = downloadedFilter(downloadedOnly)
    val isLocalManga = isLocal()
    return { state ->
        applyFilter(unreadFilter) { !state.read } &&
            applyFilter(bookmarkedFilter) { state.bookmark } &&
            applyFilter(downloadedFilter) { state.downloaded || isLocalManga }
    }
}
