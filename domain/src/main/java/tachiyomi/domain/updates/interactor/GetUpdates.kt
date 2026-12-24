package tachiyomi.domain.updates.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import mihon.bandit.chapter.GetChapterVersions
import mihon.bandit.chapter.idsOfReadChapters
import mihon.bandit.hidden.HiddenManga
import tachiyomi.domain.updates.model.UpdatesWithRelations
import tachiyomi.domain.updates.repository.UpdatesRepository
import kotlin.time.Instant

@Inject
class GetUpdates(
    private val repository: UpdatesRepository,
    private val hiddenManga: HiddenManga,
    private val getChapterVersions: GetChapterVersions,
) {

    suspend fun await(read: Boolean, after: Instant): List<UpdatesWithRelations> {
        return repository.awaitWithRead(read, after, limit = 500)
    }

    fun subscribe(
        instant: Instant,
        unread: Boolean?,
        started: Boolean?,
        bookmarked: Boolean?,
        hideExcludedScanlators: Boolean,
        includedCategories: List<Long>,
        excludedCategories: List<Long>,
    ): Flow<List<UpdatesWithRelations>> {
        val updates = repository.subscribeAll(
            instant,
            limit = 500,
            unread = unread,
            started = started,
            bookmarked = bookmarked,
            hideExcludedScanlators = hideExcludedScanlators,
            includedCategories = includedCategories,
            excludedCategories = excludedCategories,
        )
        return hiddenManga.conceal(updates) { it.mangaId }
    }

    fun subscribe(read: Boolean, after: Instant): Flow<List<UpdatesWithRelations>> {
        val updates = repository.subscribeWithRead(read, after, limit = 500)
        // A chapter read in another version is read
        val chapterUpdates = if (read) {
            updates
        } else {
            updates.combine(getChapterVersions.subscribeForUpdates(after)) { unread, versions ->
                val readChapters = versions.candidates.idsOfReadChapters()
                unread.filterNot { it.chapterId in readChapters }
            }
        }
        // Only the widgets read these, and a home screen is in sight whatever mode the app is in
        return hiddenManga.conceal(chapterUpdates, evenInIncognito = true) { it.mangaId }
    }
}
