package mihon.bandit.chapter

import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.toChapterNumber
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Instant

/** What tells whether two entries of a series are versions of one chapter, released by different scanlators. */
data class VersionKey(
    /** Negative when the number isn't known. */
    val number: Double,
    val volume: String?,
    val language: String?,
    val scanlators: List<String>,
    val sourceOrder: Long,
    val id: Long,
)

val Chapter.versionKey: VersionKey
    get() = VersionKey(
        number = chapterNumber,
        volume = volume,
        language = language,
        scanlators = scanlators,
        sourceOrder = sourceOrder,
        id = id,
    )

/**
 * Splits a series' entries into chapters, each a list of its versions.
 *
 * Entries are versions of one chapter when they have the same known number, the same volume and language where both
 * say, and no scanlator in common. Two by the same scanlator, or two without one, never are. Nor are two that the source
 * lists with chapters both before and after their number between them, as a new season starting its numbers again
 * does. Of the entries that may go together, the ones nearest each other in source order go together first.
 *
 * Which entries lie between others decides, so the list should be the series' whole list, or hold the others' places
 * in [between]. Which entries go together doesn't depend on the order of the list. The versions keep that order, and
 * each chapter stands where its first version does.
 */
fun <T> List<T>.groupVersions(between: List<ListedEntry> = emptyList(), key: (T) -> VersionKey): List<List<T>> {
    val keys = map(key)
    val listed = keys.map { it.number to it.sourceOrder } + between.map { it.number to it.sourceOrder }
    val sourceOrder = SourceOrder(listed)
    // Each entry's chapter, named after its entry that comes first in the list
    val chapterOf = IntArray(size) { it }
    keys.indices
        .filter { keys[it].number >= 0 }
        .groupBy { keys[it].number }
        .values
        .filter { it.size > 1 }
        .forEach { sameNumber ->
            sameNumber.pairUp(keys, sourceOrder).forEach { versions ->
                val first = versions.min()
                versions.forEach { chapterOf[it] = first }
            }
        }

    val chapters = LinkedHashMap<Int, MutableList<T>>()
    forEachIndexed { index, item -> chapters.getOrPut(chapterOf[index]) { mutableListOf() }.add(item) }
    return chapters.values.toList()
}

fun List<Chapter>.groupVersions(): List<List<Chapter>> = groupVersions { it.versionKey }

/** The entries at [this] indices, all with one number, put together into chapters. */
private fun List<Int>.pairUp(keys: List<VersionKey>, sourceOrder: SourceOrder): List<List<Int>> {
    val number = keys[first()].number
    val setOf = associateWith { index -> VersionSet(index, VersionEntry(keys[index])) }.toMutableMap()
    val pairs = flatMapIndexed { position, first -> drop(position + 1).map { second -> first to second } }
        .filter { (first, second) -> sourceOrder.isOneRun(keys[first], keys[second], number) }
    val oneRun = pairs.toHashSet()
    fun isOneRun(first: Int, second: Int) = (min(first, second) to max(first, second)) in oneRun

    pairs
        .sortedWith(
            compareBy<Pair<Int, Int>> { (first, second) -> abs(keys[first].sourceOrder - keys[second].sourceOrder) }
                .thenBy { (first, second) -> min(keys[first].sourceOrder, keys[second].sourceOrder) }
                .thenBy { (first, second) -> min(keys[first].id, keys[second].id) }
                .thenBy { (first, second) -> max(keys[first].id, keys[second].id) },
        )
        .forEach { (first, second) ->
            val firstSet = setOf.getValue(first)
            val secondSet = setOf.getValue(second)
            val canJoin = firstSet !== secondSet &&
                firstSet.accepts(secondSet) &&
                firstSet.members.all { member -> secondSet.members.all { other -> isOneRun(member, other) } }
            if (!canJoin) return@forEach
            firstSet.add(secondSet)
            secondSet.members.forEach { setOf[it] = firstSet }
        }
    return setOf.values.distinct().map { it.members }
}

/** Where an entry is in its series' list. */
data class ListedEntry(val mangaId: Long, val number: Double, val sourceOrder: Long)

/** The numbers and source orders of a series' entries, to tell what lies between two of them. */
private class SourceOrder(entries: List<Pair<Double, Long>>) {
    private val inOrder = entries.filter { (number) -> number >= 0 }.sortedBy { (_, sourceOrder) -> sourceOrder }

    /**
     * Whether [first] and [second], both numbered [number], can be in one run of chapters: the source doesn't list
     * chapters both before and after that number between them.
     */
    fun isOneRun(first: VersionKey, second: VersionKey, number: Double): Boolean {
        val to = max(first.sourceOrder, second.sourceOrder)
        var isAnyBefore = false
        var isAnyAfter = false
        for (index in firstAfter(min(first.sourceOrder, second.sourceOrder)) until inOrder.size) {
            val (betweenNumber, betweenOrder) = inOrder[index]
            if (betweenOrder >= to) break
            if (betweenNumber < number) isAnyBefore = true
            if (betweenNumber > number) isAnyAfter = true
            if (isAnyBefore && isAnyAfter) return false
        }
        return true
    }

    private fun firstAfter(sourceOrder: Long): Int {
        var low = 0
        var high = inOrder.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (inOrder[middle].second > sourceOrder) high = middle else low = middle + 1
        }
        return low
    }
}

private class VersionEntry(key: VersionKey) {
    // Entries without a scanlator count as one scanlator, so two of them are never versions of each other
    val scanlators = key.scanlators
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
        .ifEmpty { listOf("") }
    val volume = key.volume.toChapterNumber().takeIf { it >= 0 }
    val language = key.language?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
}

private class VersionSet(index: Int, entry: VersionEntry) {
    val members = mutableListOf(index)
    private val scanlators = entry.scanlators.toHashSet()
    private var volume: Double? = entry.volume
    private var language: String? = entry.language

    fun accepts(other: VersionSet): Boolean {
        return other.scanlators.none { it in scanlators } &&
            (volume == null || other.volume == null || volume == other.volume) &&
            (language == null || other.language == null || language == other.language)
    }

    fun add(other: VersionSet) {
        members += other.members
        scanlators += other.scanlators
        volume = volume ?: other.volume
        language = language ?: other.language
    }
}

/** A series' entry as far as telling and picking its versions goes. */
data class ChapterVersion(
    val mangaId: Long,
    val key: VersionKey,
    val read: Boolean,
    val bookmark: Boolean,
    val lastPageRead: Long,
    val fetchedAt: Instant,
) {
    /** Opened in the reader and left before the end. */
    val isStarted: Boolean
        get() = !read && lastPageRead > 0

    internal val scanlatorKey: String
        get() = key.scanlators.joinToString()
}

fun Chapter.asVersion(): ChapterVersion {
    return ChapterVersion(
        mangaId = mangaId,
        key = versionKey,
        read = read,
        bookmark = bookmark,
        lastPageRead = lastPageRead.toLong(),
        fetchedAt = dateFetch,
    )
}

/** What a chapter is: each holds when it does for any of its versions. Started means opened but not read. */
data class ChapterState(
    val read: Boolean,
    val started: Boolean,
    val bookmark: Boolean,
    val downloaded: Boolean,
    val queued: Boolean,
)

/** The state of the chapter whose versions these are, given whether any version is [downloaded] or [queued]. */
fun List<ChapterVersion>.chapterState(downloaded: Boolean = false, queued: Boolean = false): ChapterState {
    val read = any { it.read }
    return ChapterState(
        read = read,
        started = !read && any { it.lastPageRead > 0 },
        bookmark = any { it.bookmark },
        downloaded = downloaded,
        queued = queued,
    )
}

/**
 * The order of a series' scanlators: the ones whose versions were opened when there was a choice, then the ones with
 * the most chapters, then the first in source order. Marking a chapter read marks all its versions, so only page
 * progress, or being read while another version isn't, shows which one was picked.
 */
class ScanlatorPreference(chapters: List<List<ChapterVersion>>) {

    private val rank: Map<String, Int>

    init {
        class Tally(var picked: Int = 0, var chapters: Int = 0, var firstOrder: Long = Long.MAX_VALUE)

        val tallies = HashMap<String, Tally>()
        chapters.forEach { versions ->
            val isChoice = versions.size > 1
            val isAllRead = versions.all { it.read }
            versions.forEach { version ->
                val tally = tallies.getOrPut(version.scanlatorKey) { Tally() }
                tally.chapters++
                tally.firstOrder = minOf(tally.firstOrder, version.key.sourceOrder)
                val isPicked = version.lastPageRead > 0 || (version.read && !isAllRead)
                if (isChoice && isPicked) tally.picked++
            }
        }
        rank = tallies.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Tally>> { it.value.picked }
                    .thenByDescending { it.value.chapters }
                    .thenBy { it.value.firstOrder }
                    .thenBy { it.key },
            )
            .withIndex()
            .associate { (index, entry) -> entry.key to index }
    }

    fun rankOf(version: ChapterVersion): Int = rank[version.scanlatorKey] ?: Int.MAX_VALUE

    companion object {
        fun of(chapters: List<List<Chapter>>): ScanlatorPreference {
            return ScanlatorPreference(chapters.map { versions -> versions.map { it.asVersion() } })
        }
    }
}

/**
 * The version of a chapter to show and open when nothing else decides: one that is half read, then a read one, then a
 * downloaded one, then the preferred scanlator's, then the first in source order.
 */
fun <T> List<T>.leadVersion(
    toVersion: (T) -> ChapterVersion,
    preference: ScanlatorPreference,
    isDownloaded: (T) -> Boolean = { false },
): T {
    return map { it to toVersion(it) }
        .minWith(
            compareBy<Pair<T, ChapterVersion>> { (_, version) -> !version.isStarted }
                .thenBy { (_, version) -> !version.read }
                .thenBy { (item) -> !isDownloaded(item) }
                .thenBy { (_, version) -> preference.rankOf(version) }
                .thenBy { (_, version) -> version.key.sourceOrder }
                .thenBy { (_, version) -> version.key.id },
        )
        .first
}

/** A chapter with all its [versions], in list order, the [lead] among them and its [state]. */
data class PickedChapter<T>(val lead: T, val versions: List<T>, val state: ChapterState)

/**
 * Splits lists of entries of type [T] into chapters and picks the version that stands for each, the same way wherever
 * chapters are listed, opened or downloaded. [version] describes an entry, [isDownloaded] and [isQueued] say whether it
 * is downloaded or waiting to be.
 */
class VersionPicker<T>(
    private val version: (T) -> ChapterVersion,
    private val isDownloaded: (T) -> Boolean = { false },
    private val isQueued: (T) -> Boolean = { false },
) {

    fun stateOf(versions: List<T>): ChapterState {
        return versions.map(version).chapterState(versions.any(isDownloaded), versions.any(isQueued))
    }

    /**
     * The chapters of a series' whole list [inReadingOrder], in reading order. Only the chapters whose state [keep]
     * holds for stay, and the one with [current]. Each is led by the version [pickLead] picks.
     */
    fun chapters(
        inReadingOrder: List<T>,
        current: T? = null,
        keep: (ChapterState) -> Boolean = { true },
    ): List<PickedChapter<T>> {
        val chapters = inReadingOrder.groupVersions { version(it).key }
        val preference = ScanlatorPreference(chapters.map { versions -> versions.map(version) })
        val currentVersion = current?.let(version)
        return chapters.mapNotNull { versions ->
            val state = stateOf(versions)
            val isCurrent = currentVersion != null && versions.any { version(it).key.id == currentVersion.key.id }
            if (!isCurrent && !keep(state)) return@mapNotNull null
            PickedChapter(pickLead(versions, preference, currentVersion, keep), versions, state)
        }
    }

    /**
     * The version of a chapter's [versions] that stands for it. [current] stands for its own chapter. Otherwise it's one
     * of the versions that [keep] holds for on their own, where there are some: the one by [current]'s scanlator, or
     * else the [leadVersion].
     */
    fun pickLead(
        versions: List<T>,
        preference: ScanlatorPreference,
        current: ChapterVersion? = null,
        keep: (ChapterState) -> Boolean = { true },
    ): T {
        versions.firstOrNull { version(it).key.id == current?.key?.id }?.let { return it }
        val kept = versions.filter { keep(stateOf(listOf(it))) }.ifEmpty { versions }
        return kept.firstOrNull { current != null && version(it).scanlatorKey == current.scanlatorKey }
            ?: kept.leadVersion(version, preference, isDownloaded)
    }
}

/** Splits a series' whole list into chapters, one [PickedChapter] each, in the order of the list. */
fun List<Chapter>.pickedChapters(
    current: Chapter? = null,
    isDownloaded: (Chapter) -> Boolean = { false },
    isQueued: (Chapter) -> Boolean = { false },
    keep: (ChapterState) -> Boolean = { true },
): List<PickedChapter<Chapter>> {
    return VersionPicker<Chapter>({ it.asVersion() }, isDownloaded, isQueued).chapters(this, current, keep)
}

/** How many chapters of a series' whole list are read, in any version. */
fun List<Chapter>.readChapterCount(): Long = groupVersions().count { versions -> versions.any { it.read } }.toLong()

/**
 * The chapters of [added] that the series, whose whole list this is, had no version of before, one version each: a
 * new version of a chapter it already had is no new chapter.
 */
fun List<Chapter>.newChapters(added: List<Chapter>): List<Chapter> {
    val addedIds = added.mapTo(HashSet()) { it.id }
    return pickedChapters()
        .filter { chapter -> chapter.versions.all { it.id in addedIds } }
        .map { it.lead }
}

/**
 * The first fetch date of the chapter that each new entry, by url in [addedUrls], is a new version of, for the ones
 * that are: a version of a chapter the series had brings nothing new. [this] is the series' whole list, with the new
 * entries in it.
 */
fun List<Chapter>.firstFetchesOfNewVersions(addedUrls: Set<String>): Map<String, Instant> {
    // New entries have no id yet, so their place in the list stands in for one
    return withIndex()
        .toList()
        .groupVersions { (index, chapter) -> chapter.versionKey.copy(id = index.toLong()) }
        .flatMap { versions ->
            val (added, had) = versions.map { it.value }.partition { it.url in addedUrls }
            val firstFetch = had.minOfOrNull { it.dateFetch } ?: return@flatMap emptyList()
            added.map { it.url to firstFetch }
        }
        .toMap()
}

/** Each chapter once, dated by the version that came first, which is when the chapter came out. */
fun List<Chapter>.firstReleases(): List<Chapter> {
    return groupVersions().map { versions ->
        versions.first().copy(
            dateUpload = versions.mapNotNull { it.dateUpload }.minOrNull(),
            dateFetch = versions.minOf { it.dateFetch },
        )
    }
}

/** Every version of the chapters Updates lists, and what finds each one's download, by its id. */
data class UpdateVersions(val candidates: VersionCandidates, val files: Map</* Chapter */ Long, VersionFiles>)

/** What finds a version's download in its series' folder. */
data class VersionFiles(val name: String, val scanlator: String?, val url: String)

/**
 * Entries of several series that can be versions of others, and where the entries lie that their sources list
 * between them, without the rest of the series' lists.
 */
data class VersionCandidates(val versions: List<ChapterVersion>, val between: List<ListedEntry> = emptyList()) {
    /** Each series' entries split into chapters, each a list of its versions. */
    val chaptersBySeries: Map<Long, List<List<ChapterVersion>>> by lazy {
        val betweenBySeries = between.groupBy { it.mangaId }
        versions.groupBy { it.mangaId }.mapValues { (mangaId, seriesVersions) ->
            seriesVersions.groupVersions(betweenBySeries[mangaId].orEmpty()) { it.key }
        }
    }
}

/** The ids of the entries among [VersionCandidates.versions] whose chapter is read in some version. */
fun VersionCandidates.idsOfReadChapters(): Set<Long> {
    return chaptersBySeries.values
        .flatten()
        .filter { versions -> versions.any { it.read } }
        .flatMapTo(HashSet()) { versions -> versions.map { it.key.id } }
}

/**
 * The series among these entries with two of one whole number that the source doesn't list next to each other, the
 * only ones whose chapters depend on what it lists between them. An entry whose number can't be read counts as apart.
 */
fun List<ChapterVersion>.seriesWithEntriesApart(): Set<Long> {
    return groupBy { it.mangaId to floor(it.key.number) }
        .filter { (seriesNumber, entries) ->
            val (_, wholeNumber) = seriesNumber
            val sourceOrders = entries.map { it.key.sourceOrder }
            wholeNumber < 0 || sourceOrders.max() - sourceOrders.min() >= sourceOrders.distinct().size
        }
        .mapTo(HashSet()) { (seriesNumber) -> seriesNumber.first }
}

/** The versions of a series' chapters beyond the first of each, all of them and the read ones. */
data class ExtraVersions(val total: Long, val read: Long)

/**
 * How many entries more than chapters each series has, among [VersionCandidates.versions], which must hold every entry
 * of a series that shares a number with another. Counting one chapter per entry overcounts by that much.
 */
fun VersionCandidates.extraVersionsBySeries(): Map<Long, ExtraVersions> {
    return chaptersBySeries
        .mapValues { (_, chapters) ->
            val shared = chapters.filter { it.size > 1 }
            ExtraVersions(
                total = shared.sumOf { it.size - 1L },
                read = shared.sumOf { versions ->
                    val readCount = versions.count { it.read }.toLong()
                    if (readCount > 0) readCount - 1 else 0
                },
            )
        }
        .filterValues { it.total > 0 }
}

/** When the first and the last of a series' unread chapters arrived. */
data class UnreadArrivals(val first: Instant, val last: Instant) {
    operator fun plus(other: UnreadArrivals?): UnreadArrivals {
        if (other == null) return this
        return UnreadArrivals(first = minOf(first, other.first), last = maxOf(last, other.last))
    }
}

/** The arrivals of the chapters among [VersionCandidates.versions] that no version is read of, by series. */
fun VersionCandidates.unreadArrivalsBySeries(): Map</* Manga */ Long, UnreadArrivals> {
    return buildMap {
        chaptersBySeries.forEach { (mangaId, chapters) ->
            chapters
                .filter { versions -> versions.none { it.read } }
                .map { versions -> versions.minOf { it.fetchedAt } }
                .map { UnreadArrivals(first = it, last = it) }
                .reduceOrNull(UnreadArrivals::plus)
                ?.let { put(mangaId, it) }
        }
    }
}
