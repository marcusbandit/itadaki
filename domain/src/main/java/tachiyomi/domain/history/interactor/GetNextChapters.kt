package tachiyomi.domain.history.interactor

import dev.zacsweers.metro.Inject
import mihon.bandit.chapter.pickedChapters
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

    /**
     * The chapters still to download, one version each: unread, and with no version [downloaded][isDownloaded] or
     * [queued][isQueued].
     */
    suspend fun awaitToDownload(
        mangaId: Long,
        isDownloaded: (Chapter) -> Boolean,
        isQueued: (Chapter) -> Boolean,
    ): List<Chapter> {
        return getChaptersInReadingOrder(mangaId)
            .pickedChapters(isDownloaded = isDownloaded, isQueued = isQueued) {
                !it.read && !it.downloaded && !it.queued
            }
            .map { it.lead }
    }

    suspend fun await(
        mangaId: Long,
        fromChapterId: Long,
        onlyUnread: Boolean = true,
    ): List<Chapter> {
        val inReadingOrder = getChaptersInReadingOrder(mangaId)
        val chapters = inReadingOrder.pickedChapters(current = inReadingOrder.find { it.id == fromChapterId })
        val currChapterIndex = chapters.indexOfFirst { chapter -> chapter.versions.any { it.id == fromChapterId } }
        val nextChapters = chapters.subList(max(0, currChapterIndex), chapters.size)

        if (onlyUnread) {
            return nextChapters.filterNot { it.state.read }.map { it.lead }
        }

        // The "next chapter" is either:
        // - The current chapter if it isn't completely read
        // - The chapters after the current chapter if the current one is completely read
        val fromChapter = chapters.getOrNull(currChapterIndex)
        return if (fromChapter != null && !fromChapter.state.read) {
            nextChapters.map { it.lead }
        } else {
            nextChapters.drop(1).map { it.lead }
        }
    }

    private suspend fun getChaptersInReadingOrder(mangaId: Long): List<Chapter> {
        val manga = getManga.await(mangaId) ?: return emptyList()
        return getChaptersByMangaId.await(mangaId, applyScanlatorFilter = true)
            .sortedWith(getChapterSort(manga, sortDescending = false))
    }
}
