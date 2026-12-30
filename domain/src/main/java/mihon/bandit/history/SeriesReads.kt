package mihon.bandit.history

import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

/** How many [chapters] of a series have a reading date, and the last such date, or null when it isn't known. */
data class SeriesReads(val chapters: Long, val lastReadAt: Instant?)

interface SeriesReadsRepository {

    /** The reads in history by [titleKey], with the last one before [before]. */
    fun subscribe(before: Instant): Flow<Map</* Title */ String, SeriesReads>>

    companion object {
        /** [title] as the keys have it. SQLite only knows the case of ASCII letters. */
        fun titleKey(title: String): String = buildString(title.length) {
            title.forEach { append(if (it in 'A'..'Z') it.lowercaseChar() else it) }
        }
    }
}
