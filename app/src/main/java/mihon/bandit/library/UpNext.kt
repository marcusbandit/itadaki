package mihon.bandit.library

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import mihon.bandit.history.SeriesReads
import mihon.bandit.history.SeriesReadsRepository
import mihon.bandit.history.SeriesReadsRepository.Companion.titleKey
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.category.interactor.SetSortModeForCategory
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.service.LibraryPreferences
import kotlin.math.log2
import kotlin.math.pow
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.DurationUnit
import kotlin.time.Instant

/** What Up next knows about the reader's past with each series. */
@Inject
class UpNextHistory(
    private val seriesReadsRepository: SeriesReadsRepository,
    private val readingLog: ReadingLog,
    private val hiatusStore: HiatusStore,
) {

    fun subscribe(): Flow<UpNext> {
        val sittings = readingLog.changes()
        // History takes a quick look at a read chapter for reading it, so it's only asked about the time before the log
        val reads = sittings
            .map { all -> all.minOfOrNull { it.endedAtMillis } ?: Long.MAX_VALUE }
            .distinctUntilChanged()
            .flatMapLatest { seriesReadsRepository.subscribe(before = Instant.fromEpochMilliseconds(it)) }
        return combine(
            reads,
            sittings,
            hiatusStore.changes(),
            hiatusStore.periodChanges(),
        ) { readsByTitle, allSittings, hiatusRecords, hiatusPeriods ->
            UpNext(
                readsByTitle = readsByTitle,
                lastSittings = allSittings
                    .filter { it.isReading }
                    .groupBy({ it.series }, { it.endedAtMillis })
                    .mapValues { (_, endings) -> Instant.fromEpochMilliseconds(endings.max()) },
                hiatusRecords = hiatusRecords.filterValues { !it.keptOut },
                hiatusPeriods = hiatusPeriods,
            )
        }
            .distinctUntilChanged()
    }
}

/**
 * Orders series by how much the reader will want to go on with them. The one read last is first. The others with
 * something to read follow by how much of them was read, for how long the reader has left them, and how much is left.
 * The rest comes after, by when it was read.
 */
data class UpNext(
    private val readsByTitle: Map</* titleKey */ String, SeriesReads> = emptyMap(),
    private val lastSittings: Map</* seriesKey */ String, Instant> = emptyMap(),
    private val hiatusRecords: Map</* seriesKey */ String, HiatusRecord> = emptyMap(),
    private val hiatusPeriods: Map</* seriesKey */ String, List<HiatusPeriod>> = emptyMap(),
) {

    /** The place of each series of [library] at [now], higher ones first. Those in [setAsideIds] aren't waited for. */
    fun ranks(
        library: List<LibraryManga>,
        setAsideIds: Set</* Manga */ Long>,
        now: Instant = Clock.System.now(),
    ): Map</* Manga */ Long, UpNextRank> {
        val lastReads = library.associate { it.id to lastRead(it) }
        val readLast = library.maxByOrNull { lastReads[it.id] ?: Instant.DISTANT_PAST }
        return library.associate { manga ->
            val lastRead = lastReads[manga.id]
            val rank = when {
                manga.unreadArrivals == null || !manga.hasStarted || manga.id in setAsideIds ->
                    UpNextRank(UpNextGroup.Rest, lastRead?.toEpochMilliseconds()?.toDouble() ?: 0.0)
                manga == readLast && lastRead != null -> UpNextRank(UpNextGroup.ReadLast, 0.0)
                else -> UpNextRank(UpNextGroup.Waiting, score(manga, lastRead, now))
            }
            manga.id to rank
        }
    }

    private fun lastRead(manga: LibraryManga): Instant? {
        return listOfNotNull(
            readsByTitle[titleKey(manga.manga.title)]?.lastReadAt,
            lastSittings[seriesKey(manga.manga)],
        ).maxOrNull()
    }

    private fun score(manga: LibraryManga, lastRead: Instant?, now: Instant): Double {
        // Chapters marked as read, such as on a tracker, may have been read long ago or not at all
        val dated = minOf(readsByTitle[titleKey(manga.manga.title)]?.chapters ?: 0, manga.readCount)
        val investment = log2(1 + dated + (manga.readCount - dated) * UNDATED_WEIGHT)
        val leftAlone = leftAlone(manga, lastRead, now).toDouble(DurationUnit.DAYS)
        val fading = (1 + leftAlone / FADING_DAYS).pow(2)
        return investment / manga.unreadCount.coerceAtLeast(1).toDouble().pow(BACKLOG_WEIGHT) / fading
    }

    /** For how long the reader could have read on, so neither while caught up nor during a hiatus. */
    private fun leftAlone(manga: LibraryManga, lastRead: Instant?, now: Instant): Duration {
        val firstUnread = manga.unreadArrivals?.first ?: return Duration.ZERO
        val from = maxOf(firstUnread, lastRead ?: firstUnread)
        val key = seriesKey(manga.manga)
        val past = hiatusPeriods[key].orEmpty().map { period ->
            val began = maxOf(from, Instant.fromEpochMilliseconds(period.fromMillis))
            Instant.fromEpochMilliseconds(period.untilMillis) - began
        }
        val current = hiatusRecords[key]?.let { now - maxOf(from, it.since) }
        val paused = (past + listOfNotNull(current)).fold(Duration.ZERO) { sum, pause ->
            sum + pause.coerceAtLeast(Duration.ZERO)
        }
        return (now - from - paused).coerceAtLeast(Duration.ZERO)
    }

    private companion object {
        const val UNDATED_WEIGHT = 0.3
        const val BACKLOG_WEIGHT = 0.4
        const val FADING_DAYS = 7
    }
}

/** From last to first. */
enum class UpNextGroup { Rest, Waiting, ReadLast }

data class UpNextRank(val group: UpNextGroup, val score: Double) : Comparable<UpNextRank> {
    override fun compareTo(other: UpNextRank): Int = compareValuesBy(this, other, { it.group }, { it.score })
}

/** Makes Up next the library's sort once, also for a library from before it existed. */
@Inject
class UpNextDefault(
    private val setSortModeForCategory: SetSortModeForCategory,
    private val libraryPreferences: LibraryPreferences,
    preferenceStore: PreferenceStore,
) {

    private val isSet = preferenceStore.getBoolean(Preference.appStateKey("bandit_up_next_default_set"), false)

    suspend fun setOnce() {
        if (isSet.get()) return
        val sort = LibrarySort(LibrarySort.Type.UpNext, LibrarySort.Direction.Descending)
        libraryPreferences.sortingMode.set(sort)
        // Where every category has a sort of its own, only the one the sections share changes
        setSortModeForCategory.await(Category.UNCATEGORIZED_ID, sort.type, sort.direction)
        isSet.set(true)
    }
}
