package tachiyomi.domain.history.interactor

import dev.zacsweers.metro.Inject
import mihon.bandit.chapter.oneVersionEach
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.service.getChapterSort
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.manga.interactor.GetManga
import kotlin.math.max

@Inject
class GetNextChapters(
    private val getChaptersByMangaId: GetChaptersByMangaId,
    private val getManga: GetManga,
    private val historyRepository: HistoryRepository,
) {

    suspend fun await(onlyUnread: Boolean = true): List<Chapter> {
        val history = historyRepository.getLastHistory() ?: return emptyList()
        return await(history.mangaId, history.chapterId, onlyUnread)
    }

    /** One version of each chapter, preferring the ones [isDownloaded] says are there already. */
    suspend fun await(
        mangaId: Long,
        onlyUnread: Boolean = true,
        isDownloaded: (Chapter) -> Boolean = { false },
    ): List<Chapter> {
        return getChaptersInReadingOrder(mangaId).oneVersionEach(onlyUnread = onlyUnread, isDownloaded = isDownloaded)
    }

    suspend fun await(
        mangaId: Long,
        fromChapterId: Long,
        onlyUnread: Boolean = true,
    ): List<Chapter> {
        val inReadingOrder = getChaptersInReadingOrder(mangaId)
        val fromVersion = inReadingOrder.find { it.id == fromChapterId }
        val chapters = inReadingOrder.oneVersionEach(current = fromVersion, onlyUnread = onlyUnread)
        val currChapterIndex = chapters.indexOfFirst { it.id == fromChapterId }
        val nextChapters = chapters.subList(max(0, currChapterIndex), chapters.size)

        if (onlyUnread) {
            return nextChapters
        }

        // The "next chapter" is either:
        // - The current chapter if it isn't completely read
        // - The chapters after the current chapter if the current one is completely read
        val fromChapter = chapters.getOrNull(currChapterIndex)
        return if (fromChapter != null && !fromChapter.read) {
            nextChapters
        } else {
            nextChapters.drop(1)
        }
    }

    private suspend fun getChaptersInReadingOrder(mangaId: Long): List<Chapter> {
        val manga = getManga.await(mangaId) ?: return emptyList()
        return getChaptersByMangaId.await(mangaId, applyScanlatorFilter = true)
            .sortedWith(getChapterSort(manga, sortDescending = false))
    }
}
