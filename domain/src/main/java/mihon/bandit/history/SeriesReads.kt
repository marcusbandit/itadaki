package mihon.bandit.history

import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

/**
 * A chapter that was read and is in history.
 *
 * @property title the [titleKey][SeriesReadsRepository.titleKey] of its series.
 * @property number the same for the chapter's copies from other sources.
 * @property openedAt when it was last open, which may have been for a quick look.
 */
data class ChapterRead(
    val title: String,
    val sourceId: Long,
    val seriesUrl: String,
    val chapterUrl: String,
    val number: String,
    val openedAt: Instant,
)

/** How many [chapters] of a series have a reading date, and the last such date, or null when it isn't known. */
data class SeriesReads(val chapters: Long, val lastReadAt: Instant?)

interface SeriesReadsRepository {

    fun subscribe(): Flow<List<ChapterRead>>

    companion object {
        /** [title] as the keys have it. SQLite only knows the case of ASCII letters. */
        fun titleKey(title: String): String = buildString(title.length) {
            title.forEach { append(if (it in 'A'..'Z') it.lowercaseChar() else it) }
        }
    }
}
