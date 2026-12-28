package mihon.bandit.library

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.Serializable
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaStatus
import kotlin.time.Instant

/**
 * What the library knows about an entry's hiatus.
 *
 * @property sinceMillis when the hiatus began: first seen from the source, or marked by the reader.
 * @property fromReading only false in records of earlier versions, for an entry that wasn't in Reading when its hiatus
 *  began, or that the reader took out of Hiatus. [ReadingSectionRules.reconcileHiatus] can't tell the two apart, so it
 *  takes one caught up in Reading for taken out. Always written, as earlier versions can't read a record without it.
 * @property manual whether the reader marked it, whatever the source says. The mark lasts until a chapter arrives.
 * @property keptOut whether the reader took it out of Hiatus, which holds until the source status changes.
 */
@Serializable
data class HiatusRecord(
    val sinceMillis: Long,
    @EncodeDefault val fromReading: Boolean = true,
    val manual: Boolean = false,
    val keptOut: Boolean = false,
) {
    val since: Instant get() = Instant.fromEpochMilliseconds(sinceMillis)
}

/** Pure rules that place library entries in [ReadingSection]s and keep the hiatus records current. */
object ReadingSectionRules {

    /** Source statuses after which no more chapters are expected. */
    private val finishedStatuses = setOf(MangaStatus.Completed, MangaStatus.Cancelled)

    /** Tracker statuses that a finished series read to the end has outgrown, unlike a deliberate on hold or drop. */
    private val outgrownTrackerStatuses = setOf(ReadingStatus.Reading, ReadingStatus.PlanToRead)

    fun progressStatus(manga: LibraryManga): ReadingStatus = when {
        !manga.hasStarted -> ReadingStatus.PlanToRead
        manga.unreadCount == 0L && manga.manga.status in finishedStatuses -> ReadingStatus.Completed
        else -> ReadingStatus.Reading
    }

    /**
     * The entry's status: [statedStatus], from a linked tracker or else the reader's own category, wins over read
     * progress, except that a finished series read to the end is completed even while it still says reading.
     */
    fun status(manga: LibraryManga, statedStatus: ReadingStatus?): ReadingStatus {
        return if (statedStatus == null || isAheadOfTracker(manga, statedStatus)) {
            progressStatus(manga)
        } else {
            statedStatus
        }
    }

    /**
     * The status the reader gave [manga] by putting it in a category named like one, with [categoryStatuses] by
     * category id. Starting a series outgrows Plan to read, as no tracker is there to move it on.
     */
    fun categoryStatus(manga: LibraryManga, categoryStatuses: Map<Long, ReadingStatus>): ReadingStatus? {
        return manga.categories
            .firstNotNullOfOrNull { categoryStatuses[it] }
            ?.takeUnless { it == ReadingStatus.PlanToRead && manga.hasStarted }
    }

    /**
     * The status the reader picked for an entry that now has [readCount] read chapters. Reading on outgrows any but
     * Completed, as it does on a tracker, which would move the entry to Reading.
     */
    fun pickedStatus(readCount: Long, pick: StatusPick?): ReadingStatus? {
        return pick?.status?.takeUnless { it != ReadingStatus.Completed && readCount > pick.readCount }
    }

    /** Whether [manga] is completed while its tracker, at [trackerStatus], still says it isn't. */
    fun isAheadOfTracker(manga: LibraryManga, trackerStatus: ReadingStatus?): Boolean {
        return progressStatus(manga) == ReadingStatus.Completed && trackerStatus in outgrownTrackerStatuses
    }

    /**
     * The section of [manga]. A series in Reading only goes to Hiatus once it's caught up, as until then there is
     * still something to read.
     *
     * @param statedStatus the status of a linked tracker or the reader's own category, used as [status] describes.
     * @param hiatus the entry's hiatus record, or null if none has been made yet.
     */
    fun resolve(manga: LibraryManga, statedStatus: ReadingStatus?, hiatus: HiatusRecord?): ReadingSection {
        val status = status(manga, statedStatus)
        val isBehind = status == ReadingStatus.Reading && !isCaughtUp(manga)
        if (isMarked(manga, hiatus) && !isBehind) return ReadingSection.Hiatus
        return when (status) {
            ReadingStatus.Reading -> when {
                isBehind -> ReadingSection.Behind
                isPausedForHiatus(manga, hiatus) -> ReadingSection.Hiatus
                else -> ReadingSection.CaughtUp
            }
            ReadingStatus.PlanToRead -> ReadingSection.PlanToRead
            ReadingStatus.Completed -> ReadingSection.Completed
            ReadingStatus.OnHold -> ReadingSection.OnHold
            ReadingStatus.Dropped -> ReadingSection.Dropped
        }
    }

    /**
     * Returns the hiatus records for [library], by [seriesKey]. An entry whose source is ON_HIATUS gets a record the
     * first time it is seen, keeps it while the source says so, and loses it once the source status changes, which
     * moves it back. A record the reader made is kept until a chapter arrives, and then gives way to what the source
     * says. One of an earlier version that kept its entry out of Hiatus only goes on doing so for an entry caught up in
     * Reading, as any other one now stays out by itself until then.
     *
     * Records of series outside [library] are kept as they are. They place nothing, and the series may be on its way
     * in, as during a restore, which brings the records before the series.
     */
    fun reconcileHiatus(
        library: List<LibraryManga>,
        statedStatuses: Map</* Manga */ Long, ReadingStatus>,
        records: Map</* Key */ String, HiatusRecord>,
        now: Instant,
    ): Map<String, HiatusRecord> {
        val libraryRecords = library
            .mapNotNull { manga ->
                val key = seriesKey(manga.manga)
                val record = records[key]
                val sourceOnHiatus = manga.manga.status == MangaStatus.OnHiatus
                val reconciled = when {
                    isMarked(manga, record) -> record
                    !sourceOnHiatus -> null
                    record == null -> HiatusRecord(now.toEpochMilliseconds())
                    record.manual -> record.copy(manual = false)
                    !record.fromReading -> {
                        val isReading = status(manga, statedStatuses[manga.id]) == ReadingStatus.Reading
                        record.copy(fromReading = true, keptOut = isReading && isCaughtUp(manga))
                    }
                    else -> record
                }
                reconciled?.let { key to it }
            }
            .toMap()
        val libraryKeys = library.mapTo(HashSet()) { seriesKey(it.manga) }
        return records.filterKeys { it !in libraryKeys } + libraryRecords
    }

    /**
     * Returns [records] with [library] marked as on hiatus by the reader, or taken out of it. A caught up entry taken
     * out while its source still says ON_HIATUS keeps a record that holds it out, or it would go straight back.
     */
    fun markHiatus(
        library: List<LibraryManga>,
        records: Map</* Key */ String, HiatusRecord>,
        onHiatus: Boolean,
        now: Instant,
    ): Map<String, HiatusRecord> {
        val nowMillis = now.toEpochMilliseconds()
        return records.toMutableMap().apply {
            library.forEach { manga ->
                val key = seriesKey(manga.manga)
                when {
                    onHiatus -> put(key, HiatusRecord(nowMillis, manual = true))
                    manga.manga.status == MangaStatus.OnHiatus && isCaughtUp(manga) ->
                        put(key, HiatusRecord(nowMillis, keptOut = true))
                    else -> remove(key)
                }
            }
        }
    }

    /** Whether the reader marked [manga] as on hiatus and no chapter has arrived since. */
    fun isMarked(manga: LibraryManga, hiatus: HiatusRecord?): Boolean {
        return hiatus?.manual == true && !hasChapterSince(manga, hiatus)
    }

    /** One added from a list of its source isn't, as it has no chapters until it's first opened or updated. */
    private fun isCaughtUp(manga: LibraryManga): Boolean = manga.totalChapters > 0L && manga.unreadCount == 0L

    /** Whether [manga], caught up in Reading, waits for its source to end a hiatus. */
    private fun isPausedForHiatus(manga: LibraryManga, hiatus: HiatusRecord?): Boolean {
        val isHeldOut = hiatus != null && (hiatus.keptOut || !hiatus.fromReading)
        return manga.manga.status == MangaStatus.OnHiatus && !isHeldOut
    }

    private fun hasChapterSince(manga: LibraryManga, hiatus: HiatusRecord): Boolean {
        val lastFetch = manga.chapterFetchedAt
        return lastFetch != null && lastFetch > hiatus.since
    }
}
