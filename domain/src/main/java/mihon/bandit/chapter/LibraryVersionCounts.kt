package mihon.bandit.chapter

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tachiyomi.domain.library.model.LibraryManga
import kotlin.time.Instant

/**
 * Counts each chapter of the library's series once, however many versions it has. Reading every version of a large
 * library takes seconds, and the library is read again on every change, so each series' extra versions are kept and
 * read again only once its counts change.
 */
@Inject
@SingleIn(AppScope::class)
class LibraryVersionCounts(
    private val repository: ChapterVersionRepository,
) {

    private val mutex = Mutex()
    private val known = HashMap<Long, Known>()

    suspend fun countOnce(library: List<LibraryManga>): List<LibraryManga> = mutex.withLock {
        val changed = library.filter { known[it.id]?.counts != it.counts }
        if (changed.isNotEmpty()) {
            val extras = repository.getLibraryVersions(changed.map { it.id }).extraVersionsBySeries()
            changed.forEach { known[it.id] = Known(it.counts, extras[it.id]) }
        }
        known.keys.retainAll(library.mapTo(HashSet()) { it.id })

        library.map { libraryManga ->
            val extra = known[libraryManga.id]?.extra ?: return@map libraryManga
            libraryManga.copy(
                totalChapters = libraryManga.totalChapters - extra.total,
                readCount = libraryManga.readCount - extra.read,
            )
        }
    }

    private class Known(val counts: SeriesCounts, val extra: ExtraVersions?)
}

/** What changes in a series' library row whenever its chapters, their numbers or their read state do. */
private data class SeriesCounts(val totalChapters: Long, val readCount: Long, val lastUpdate: Instant?)

private val LibraryManga.counts: SeriesCounts
    get() = SeriesCounts(totalChapters, readCount, manga.lastUpdate)
