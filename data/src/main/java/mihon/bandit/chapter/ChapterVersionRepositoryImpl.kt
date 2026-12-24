package mihon.bandit.chapter

import app.cash.sqldelight.async.coroutines.awaitAsList
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList
import tachiyomi.domain.chapter.model.toChapterNumber
import kotlin.time.Instant

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class ChapterVersionRepositoryImpl(
    private val database: Database,
) : ChapterVersionRepository {

    override suspend fun getLibraryVersions(mangaIds: Collection<Long>): VersionCandidates {
        val queries = database.chapterVersionsQueries
        val versions = queries.libraryVersions(mangaIds, ::mapVersion).awaitAsList()
        val seriesApart = versions.seriesWithEntriesApart()
        val between = if (seriesApart.isEmpty()) {
            emptyList()
        } else {
            queries.libraryBetween(seriesApart, ::mapListedEntry).awaitAsList()
        }
        return VersionCandidates(versions, between)
    }

    override suspend fun getLibraryFingerprints(): Map<Long, SeriesFingerprint> {
        return database.chapterVersionsQueries
            .libraryFingerprints { mangaId, lastUpdate, chapters, readMix, listMix, excluded ->
                mangaId to SeriesFingerprint(
                    chapters = chapters,
                    readMix = readMix,
                    listMix = listMix,
                    lastUpdate = lastUpdate?.toEpochMilliseconds() ?: 0,
                    excluded = excluded.hashCode(),
                )
            }
            .awaitAsList()
            .toMap()
    }

    override fun subscribeVersionsOfUpdates(after: Instant): Flow<VersionCandidates> {
        val queries = database.chapterVersionsQueries
        return queries.versionsOfUpdates(after, ::mapVersion).subscribeToList().map { versions ->
            VersionCandidates(versions, between = queries.updatesBetween(after, ::mapListedEntry).awaitAsList())
        }
    }

    private fun mapListedEntry(mangaId: Long, remoteNumber: String?, remoteOrder: Long): ListedEntry {
        return ListedEntry(mangaId = mangaId, number = remoteNumber.toChapterNumber(), sourceOrder = remoteOrder)
    }

    private fun mapVersion(
        id: Long,
        mangaId: Long,
        remoteNumber: String?,
        remoteVolume: String?,
        remoteLanguage: String?,
        remoteScanlators: List<String>,
        remoteOrder: Long,
        userRead: Boolean,
        userBookmark: Boolean,
        userLastPageRead: Int,
    ): ChapterVersion = ChapterVersion(
        mangaId = mangaId,
        key = VersionKey(
            number = remoteNumber.toChapterNumber(),
            volume = remoteVolume,
            language = remoteLanguage,
            scanlators = remoteScanlators,
            sourceOrder = remoteOrder,
            id = id,
        ),
        read = userRead,
        bookmark = userBookmark,
        lastPageRead = userLastPageRead.toLong(),
    )
}
