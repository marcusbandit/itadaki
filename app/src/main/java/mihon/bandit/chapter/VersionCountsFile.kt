package mihon.bandit.chapter

import android.content.Context
import android.util.AtomicFile
import androidx.core.util.writeBytes
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlin.time.Instant

/**
 * Keeps the library's version counts in the cache folder, which backups and the adb export leave out. They follow from
 * the database, so a missing or unreadable file only means counting again.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class VersionCountsFile(
    private val context: Context,
) : VersionCountsStore {

    private val file by lazy { AtomicFile(File(context.cacheDir, "bandit_version_counts")) }

    override suspend fun load(): Map<Long, CountedSeries> = withContext(Dispatchers.IO) {
        val bytes = try {
            file.readFully()
        } catch (_: IOException) {
            return@withContext emptyMap()
        }
        decodeVersionCounts(bytes)
    }

    override suspend fun save(counts: Map<Long, CountedSeries>) = withContext(Dispatchers.IO) {
        try {
            file.writeBytes(encodeVersionCounts(counts))
        } catch (e: IOException) {
            logcat(LogPriority.ERROR, e) { "Failed to save the version counts" }
        }
    }
}

/** Raised whenever the layout below changes, so a file from an older version is counted again rather than misread. */
private const val FORMAT = 2

private const val HEADER_BYTES = 2 * Int.SIZE_BYTES

/** A series' id, its fingerprint, extra versions and unread arrivals: all longs but the excluded scanlators' hash. */
private const val SERIES_BYTES = 9 * Long.SIZE_BYTES + Int.SIZE_BYTES

private const val NONE_UNREAD = Long.MIN_VALUE

// A plain layout, since the first use of kotlinx.serialization took about 100 ms of a cold start
internal fun encodeVersionCounts(counts: Map<Long, CountedSeries>): ByteArray {
    val bytes = ByteArrayOutputStream(HEADER_BYTES + counts.size * SERIES_BYTES)
    DataOutputStream(bytes).use { output ->
        output.writeInt(FORMAT)
        output.writeInt(counts.size)
        counts.forEach { (mangaId, counted) ->
            val fingerprint = counted.fingerprint
            output.writeLong(mangaId)
            output.writeLong(fingerprint.chapters)
            output.writeLong(fingerprint.readMix)
            output.writeLong(fingerprint.listMix)
            output.writeLong(fingerprint.lastUpdate)
            output.writeInt(fingerprint.excluded)
            output.writeLong(counted.extra.total)
            output.writeLong(counted.extra.read)
            output.writeLong(counted.unread?.first?.toEpochMilliseconds() ?: NONE_UNREAD)
            output.writeLong(counted.unread?.last?.toEpochMilliseconds() ?: NONE_UNREAD)
        }
    }
    return bytes.toByteArray()
}

/** The counts saved in [bytes], or none when they're broken or from another format. */
internal fun decodeVersionCounts(bytes: ByteArray): Map<Long, CountedSeries> {
    if (bytes.size < HEADER_BYTES) return emptyMap()
    val input = DataInputStream(ByteArrayInputStream(bytes))
    if (input.readInt() != FORMAT) return emptyMap()
    val size = input.readInt()
    if (size < 0 || bytes.size.toLong() != HEADER_BYTES + size.toLong() * SERIES_BYTES) return emptyMap()
    return buildMap(size) {
        repeat(size) {
            val mangaId = input.readLong()
            val fingerprint = SeriesFingerprint(
                chapters = input.readLong(),
                readMix = input.readLong(),
                listMix = input.readLong(),
                lastUpdate = input.readLong(),
                excluded = input.readInt(),
            )
            val extra = ExtraVersions(total = input.readLong(), read = input.readLong())
            val firstUnread = input.readLong()
            val lastUnread = input.readLong()
            val unread = if (firstUnread == NONE_UNREAD) {
                null
            } else {
                UnreadArrivals(
                    first = Instant.fromEpochMilliseconds(firstUnread),
                    last = Instant.fromEpochMilliseconds(lastUnread),
                )
            }
            put(mangaId, CountedSeries(fingerprint, extra, unread))
        }
    }
}
