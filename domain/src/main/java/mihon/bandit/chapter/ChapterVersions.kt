package mihon.bandit.chapter

import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.toChapterNumber
import tachiyomi.domain.library.model.LibraryManga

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
 * say, and no scanlator in common. Two by the same scanlator, or two without one, never are: some sources start the
 * numbers again every season, and taking those as one would hide chapters. When several scanlators have a number more
 * than once, their first ones in source order go together, then their second ones, and so on.
 *
 * Which entries go together doesn't depend on the order of the list. The versions keep that order, and each chapter
 * stands where its first version does.
 */
fun <T> List<T>.groupVersions(key: (T) -> VersionKey): List<List<T>> {
    val keys = map(key)
    // Each entry's chapter, named after the entry that started it
    val chapterOf = IntArray(size) { it }
    keys.indices
        .filter { keys[it].number >= 0 }
        .groupBy { keys[it].number }
        .values
        .filter { it.size > 1 }
        .forEach { sameNumber ->
            val chapters = mutableListOf<VersionSet>()
            sameNumber
                .sortedWith(compareBy({ keys[it].sourceOrder }, { keys[it].id }))
                .forEach { index ->
                    val entry = VersionEntry(keys[index])
                    val chapter = chapters.firstOrNull { it.accepts(entry) }
                        ?: VersionSet(firstIndex = index).also(chapters::add)
                    chapter.add(entry)
                    chapterOf[index] = chapter.firstIndex
                }
        }

    val chapters = LinkedHashMap<Int, MutableList<T>>()
    forEachIndexed { index, item -> chapters.getOrPut(chapterOf[index]) { mutableListOf() }.add(item) }
    return chapters.values.toList()
}

fun List<Chapter>.groupVersions(): List<List<Chapter>> = groupVersions { it.versionKey }

private class VersionEntry(key: VersionKey) {
    // Entries without a scanlator count as one scanlator, so two of them are never versions of each other
    val scanlators = key.scanlators
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
        .ifEmpty { listOf("") }
    val volume = key.volume.toChapterNumber().takeIf { it >= 0 }
    val language = key.language?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
}

private class VersionSet(val firstIndex: Int) {
    private val scanlators = HashSet<String>()
    private var volume: Double? = null
    private var language: String? = null

    fun accepts(entry: VersionEntry): Boolean {
        return entry.scanlators.none { it in scanlators } &&
            (volume == null || entry.volume == null || volume == entry.volume) &&
            (language == null || entry.language == null || language == entry.language)
    }

    fun add(entry: VersionEntry) {
        scanlators += entry.scanlators
        volume = volume ?: entry.volume
        language = language ?: entry.language
    }
}

/** A series' entry as far as telling and picking its versions goes. */
data class ChapterVersion(val mangaId: Long, val key: VersionKey, val read: Boolean, val lastPageRead: Long) {
    /** Opened in the reader and left before the end. */
    val isStarted: Boolean
        get() = !read && lastPageRead > 0

    internal val scanlatorKey: String
        get() = key.scanlators.joinToString()
}

fun Chapter.asVersion(): ChapterVersion {
    return ChapterVersion(mangaId = mangaId, key = versionKey, read = read, lastPageRead = lastPageRead.toLong())
}

/** A chapter is read when any of its versions is. */
val List<Chapter>.isAnyRead: Boolean
    get() = any { it.read }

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
 * The version of a chapter to show and open: one that [matches] first, then one that is half read, then a read one,
 * then a downloaded one, then the preferred scanlator's, then the first in source order.
 */
fun <T> List<T>.leadVersion(
    version: (T) -> ChapterVersion,
    preference: ScanlatorPreference,
    isDownloaded: (T) -> Boolean = { false },
    matches: (T) -> Boolean = { true },
): T {
    return map { it to version(it) }
        .minWith(
            compareBy<Pair<T, ChapterVersion>> { (item) -> !matches(item) }
                .thenBy { (_, version) -> !version.isStarted }
                .thenBy { (_, version) -> !version.read }
                .thenBy { (item) -> !isDownloaded(item) }
                .thenBy { (_, version) -> preference.rankOf(version) }
                .thenBy { (_, version) -> version.key.sourceOrder }
                .thenBy { (_, version) -> version.key.id },
        )
        .first
}

/**
 * One version of each chapter, in the order of the list. [current] stands for its own chapter, and the others are
 * taken from its scanlator where it has them, and from their lead otherwise. With [onlyUnread], chapters with a read
 * version are left out.
 */
fun List<Chapter>.oneVersionEach(
    current: Chapter? = null,
    onlyUnread: Boolean = false,
    isDownloaded: (Chapter) -> Boolean = { false },
): List<Chapter> {
    val chapters = groupVersions()
    val preference = ScanlatorPreference.of(chapters)
    return chapters
        .filter { !onlyUnread || !it.isAnyRead }
        .map { versions ->
            versions.firstOrNull { it.id == current?.id }
                ?: versions.firstOrNull { current != null && it.scanlator == current.scanlator }
                ?: versions.leadVersion({ it.asVersion() }, preference, isDownloaded)
        }
}

/**
 * The chapters of [added] that the series, whose whole list this is, had no version of before, one version each: a
 * new version of a chapter it already had is no new chapter.
 */
fun List<Chapter>.newChapters(added: List<Chapter>): List<Chapter> {
    val addedIds = added.mapTo(HashSet()) { it.id }
    val chapters = groupVersions()
    val preference = ScanlatorPreference.of(chapters)
    return chapters
        .filter { versions -> versions.all { it.id in addedIds } }
        .map { versions -> versions.leadVersion({ it.asVersion() }, preference) }
}

/** The versions of a series' chapters beyond the first of each, all of them and the read ones. */
data class ExtraVersions(val total: Long, val read: Long)

/**
 * How many entries more than chapters each series has, among [this], which must hold every entry of a series that
 * shares a number with another. Counting one chapter per entry overcounts by that much.
 */
fun List<ChapterVersion>.extraVersionsBySeries(): Map<Long, ExtraVersions> {
    return groupBy { it.mangaId }
        .mapValues { (_, seriesVersions) ->
            val shared = seriesVersions.groupVersions { it.key }.filter { it.size > 1 }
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

/** [this] with every chapter counted once, however many versions it has, going by the library's [versions]. */
fun List<LibraryManga>.countingVersionsOnce(versions: List<ChapterVersion>): List<LibraryManga> {
    val extras = versions.extraVersionsBySeries()
    if (extras.isEmpty()) return this
    return map { libraryManga ->
        val extra = extras[libraryManga.id] ?: return@map libraryManga
        libraryManga.copy(
            totalChapters = libraryManga.totalChapters - extra.total,
            readCount = libraryManga.readCount - extra.read,
        )
    }
}
