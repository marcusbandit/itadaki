package mihon.bandit.library

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mihon.bandit.chapter.readChapterCount
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.manga.model.Manga

/**
 * The [status] the reader picked for a series, when [readCount] of its chapters were read. Picks saved before each
 * chapter counted once, however many versions it has, counted entries and lack [countsChapters].
 */
@Serializable
data class StatusPick(val status: ReadingStatus, val readCount: Long, val countsChapters: Boolean = false) {

    /**
     * This pick counted by chapters. One that counted entries loses the read entries beyond the read chapters of
     * [chapters], the series' whole list, so it holds for exactly as long as it would have.
     */
    fun countedByChapters(chapters: List<Chapter>): StatusPick {
        if (countsChapters) return this
        val readBeyondChapters = chapters.count { it.read } - chapters.readChapterCount()
        return StatusPick(status, readCount - readBeyondChapters, countsChapters = true)
    }
}

/**
 * The statuses picked for series on no tracker, which have nowhere else to go. They're kept by source and url in a
 * preference that goes into backups, so they still hold after a restore gives series new ids.
 */
@Inject
@SingleIn(AppScope::class)
class StatusPicks(
    preferenceStore: PreferenceStore,
    private val json: Json,
    private val getMangaByUrlAndSourceId: GetMangaByUrlAndSourceId,
    private val getChaptersByMangaId: GetChaptersByMangaId,
) {

    private val preference: Preference<Map<String, StatusPick>> = preferenceStore.getObjectFromString(
        key = "bandit_status_picks",
        defaultValue = emptyMap(),
        serializer = { json.encodeToString(it) },
        deserializer = { runCatching { json.decodeFromString<Map<String, StatusPick>>(it) }.getOrDefault(emptyMap()) },
    )

    fun changes(): Flow<Map</* Key */ String, StatusPick>> = preference.changes().map(::countedByChapters)

    suspend fun getAll(): Map</* Key */ String, StatusPick> = countedByChapters(preference.get())

    /** Records [pick] for [manga], or forgets the one it has when null. */
    @Synchronized
    fun set(manga: Manga, pick: StatusPick?) {
        val current = preference.get()
        val updated = if (pick != null) current + (key(manga) to pick) else current - key(manga)
        if (updated != current) preference.set(updated)
    }

    /**
     * [picks] counted by chapters. Those that counted entries, from before the update or a restore, are saved so, but
     * ones whose series has no chapters yet, as in the middle of a restore, wait for a later read.
     */
    private suspend fun countedByChapters(picks: Map<String, StatusPick>): Map<String, StatusPick> {
        val converted = picks
            .filterValues { !it.countsChapters }
            .mapNotNull { (key, pick) ->
                val chapters = chaptersOf(key).ifEmpty { return@mapNotNull null }
                key to pick.countedByChapters(chapters)
            }
            .toMap()
        if (converted.isEmpty()) return picks
        replace(picks, converted)
        return picks + converted
    }

    private suspend fun chaptersOf(key: String): List<Chapter> {
        val (sourceId, url) = seriesOf(key) ?: return emptyList()
        val manga = getMangaByUrlAndSourceId.await(url, sourceId) ?: return emptyList()
        return getChaptersByMangaId.await(manga.id, applyScanlatorFilter = true)
    }

    /** Puts [replacements] in place of the picks in [old] that weren't changed meanwhile. */
    @Synchronized
    private fun replace(old: Map<String, StatusPick>, replacements: Map<String, StatusPick>) {
        val current = preference.get()
        val unchanged = replacements.filterKeys { current[it] == old[it] }
        if (unchanged.isNotEmpty()) preference.set(current + unchanged)
    }

    companion object {
        fun key(manga: Manga): String = seriesKey(manga)
    }
}
