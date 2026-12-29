package mihon.bandit.chapter

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tachiyomi.domain.library.model.LibraryManga

/**
 * Counts each chapter of the library's series once, however many versions it has. Reading every version of a large
 * library takes seconds and the library is read again on every change, so each series' extra versions are kept, also
 * between starts, and read again only once its [SeriesFingerprint] changes.
 */
@Inject
@SingleIn(AppScope::class)
class LibraryVersionCounts(
    private val repository: ChapterVersionRepository,
    private val store: VersionCountsStore,
) {

    private val mutex = Mutex()
    private var counted: Map<Long, CountedSeries>? = null

    suspend fun countOnce(library: List<LibraryManga>): List<LibraryManga> {
        val counts = currentCounts()
        return library.map { libraryManga ->
            val counted = counts[libraryManga.id] ?: return@map libraryManga
            libraryManga.copy(
                totalChapters = libraryManga.totalChapters - counted.extra.total,
                readCount = libraryManga.readCount - counted.extra.read,
                unreadArrivals = counted.unread,
            )
        }
    }

    /** [entryCounts] of library series, by their ids, as counts of chapters. */
    suspend fun chapterCounts(entryCounts: Map</* Manga */ Long, Long>): Map</* Manga */ Long, Long> {
        val counts = currentCounts()
        return entryCounts.mapValues { (mangaId, entries) -> entries - (counts[mangaId]?.extra?.total ?: 0) }
    }

    private suspend fun currentCounts(): Map<Long, CountedSeries> {
        val fingerprints = repository.getLibraryFingerprints()
        return mutex.withLock { countsFor(fingerprints) }
    }

    /** The counts of the series with these fingerprints, read again for those whose fingerprint isn't known. */
    private suspend fun countsFor(fingerprints: Map<Long, SeriesFingerprint>): Map<Long, CountedSeries> {
        val known = counted ?: store.load()
        val changed = fingerprints.filter { (mangaId, fingerprint) -> known[mangaId]?.fingerprint != fingerprint }.keys
        val recounted = if (changed.isEmpty()) emptyMap() else recount(fingerprints.filterKeys { it in changed })
        val counts = fingerprints.mapValues { (mangaId) -> recounted[mangaId] ?: known.getValue(mangaId) }
        counted = counts
        if (counts != known) store.save(counts)
        return counts
    }

    private suspend fun recount(fingerprints: Map<Long, SeriesFingerprint>): Map<Long, CountedSeries> {
        val candidates = repository.getLibraryVersions(fingerprints.keys)
        val extra = candidates.extraVersionsBySeries()
        val unread = candidates.unreadArrivalsBySeries()
        val loneUnread = repository.getLoneUnreadArrivals(fingerprints.keys)
        return fingerprints.mapValues { (mangaId, fingerprint) ->
            CountedSeries(
                fingerprint = fingerprint,
                extra = extra[mangaId] ?: ExtraVersions(total = 0, read = 0),
                unread = unread[mangaId]?.plus(loneUnread[mangaId]) ?: loneUnread[mangaId],
            )
        }
    }
}

/**
 * What a library series' version counts depend on, from one cheap pass over its chapters. While it stays the same, so
 * do they.
 */
data class SeriesFingerprint(
    val chapters: Long,
    /** Changes with which chapters are read. */
    val readMix: Long,
    /** Changes with the chapters' ids, numbers and order. */
    val listMix: Long,
    /** Moves whenever the source changes the chapter list, scanlators, volumes and languages included. */
    val lastUpdate: Long,
    /** Changes with the excluded scanlators. */
    val excluded: Int,
)

/** @property unread null when no chapter is unread. */
data class CountedSeries(
    val fingerprint: SeriesFingerprint,
    val extra: ExtraVersions,
    val unread: UnreadArrivals? = null,
)

/** Keeps [LibraryVersionCounts]' counts between starts. */
interface VersionCountsStore {
    /** The saved counts by series id, none when nothing could be read. */
    suspend fun load(): Map<Long, CountedSeries>

    suspend fun save(counts: Map<Long, CountedSeries>)
}
