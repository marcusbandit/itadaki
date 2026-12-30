package mihon.bandit.library

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import mihon.bandit.reader.PageSpan
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * One time a chapter was open in the reader.
 *
 * @property series the [seriesKey] of its series, as it is now.
 * @property chapter the chapter's url.
 * @property isRead whether the chapter was read to the end by then, in this sitting or before.
 * @property pages the pages seen, which tell reading from a quick look. Null when it was only left open.
 * @property movedFrom the [seriesKey] it was read under, where history still has it, if the series moved since.
 */
@Serializable
data class Sitting(
    val series: String,
    val chapter: String,
    val endedAtMillis: Long,
    val durationMillis: Long,
    val isRead: Boolean,
    val pages: PageSpan? = null,
    val movedFrom: String? = null,
) {
    /** The [seriesKey] of the series that has this chapter in history. */
    val historySeries: String get() = movedFrom ?: series

    /**
     * Whether enough of the chapter was seen to call it reading, rather than opening it to look something up. The last
     * few pages are enough when they finish it.
     */
    val isReading: Boolean
        get() = pages != null && (pages.count >= pages.total * READING_SHARE || (isRead && !pages.wasRead))
}

private const val READING_SHARE = 0.25

/**
 * Every [Sitting], where history only keeps the last one of each chapter. What the reader deletes from history goes
 * from here too. It's a file of its own, one line each, so that adding one doesn't write the others again and the fork
 * adds no migration that could clash with upstream's. Backups leave it out.
 */
@Inject
@SingleIn(AppScope::class)
class ReadingLog(
    private val context: Context,
    private val json: Json,
    private val getManga: GetManga,
    private val getChapter: GetChapter,
) {

    private val file by lazy { File(context.filesDir, "bandit_reading_log") }

    private val mutex = Mutex()

    /** What the file holds, or null until it has been read. */
    private val sittings = MutableStateFlow<List<Sitting>?>(null)

    suspend fun add(sitting: Sitting) = access { current ->
        file.appendText(encode(sitting))
        current + sitting
    }

    suspend fun getAll(): List<Sitting> = changes().first()

    fun changes(): Flow<List<Sitting>> = sittings.onStart { access { it } }.filterNotNull()

    suspend fun remove(mangaId: Long) {
        val series = getManga.await(mangaId)?.let(::seriesKey) ?: return
        rewrite { sittings -> sittings.filterNot { it.historySeries == series } }
    }

    suspend fun remove(mangaId: Long, chapterId: Long) {
        val series = getManga.await(mangaId)?.let(::seriesKey) ?: return
        val chapter = getChapter.await(chapterId)?.url ?: return
        rewrite { sittings -> sittings.filterNot { it.historySeries == series && it.chapter == chapter } }
    }

    suspend fun clear() = rewrite { emptyList() }

    /** Counts the sittings of [from] for [to] when a series moves to another source. */
    suspend fun onMigrate(from: Manga, to: Manga) {
        val fromKey = seriesKey(from)
        val toKey = seriesKey(to)
        rewrite { sittings ->
            sittings.map { sitting ->
                if (sitting.series == fromKey) {
                    sitting.copy(series = toKey, movedFrom = sitting.historySeries)
                } else {
                    sitting
                }
            }
        }
    }

    private suspend fun rewrite(transform: (List<Sitting>) -> List<Sitting>) = access { current ->
        val updated = transform(current)
        if (updated != current) {
            // Moved into place, so that dying halfway leaves the old file whole
            val newFile = File(file.path + ".new")
            newFile.writeText(updated.joinToString(separator = "", transform = ::encode))
            Files.move(newFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        updated
    }

    /** Runs [change] with the sittings so far, one caller at a time, and takes over what it returns. */
    private suspend fun access(change: (List<Sitting>) -> List<Sitting>) = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val current = sittings.value ?: read()
                sittings.value = current
                sittings.value = change(current)
            } catch (e: IOException) {
                logcat(LogPriority.ERROR, e) { "Failed to change the reading log" }
                if (sittings.value == null) sittings.value = emptyList()
            }
        }
    }

    private fun read(): List<Sitting> {
        if (!file.exists()) return emptyList()
        // A line that was cut off is lost, but not the others
        return file.readLines().mapNotNull { line ->
            runCatching { json.decodeFromString<Sitting>(line) }.getOrNull()
        }
    }

    // Starts with the line break, so that a sitting after one that was cut off still gets its own line
    private fun encode(sitting: Sitting): String = "\n" + json.encodeToString(sitting)
}
