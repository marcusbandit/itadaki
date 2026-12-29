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
import tachiyomi.domain.chapter.model.toScanlator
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

    override suspend fun getLoneUnreadArrivals(mangaIds: Collection<Long>): Map<Long, UnreadArrivals> {
        return database.chapterVersionsQueries
            .loneUnreadArrivals(mangaIds) { mangaId, first, last -> mangaId to UnreadArrivals(first, last) }
            .awaitAsList()
            .toMap()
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

    override fun subscribeVersionsOfUpdates(after: Instant): Flow<UpdateVersions> {
        val queries = database.chapterVersionsQueries
        return queries.versionsOfUpdates(after, ::mapVersionWithFiles).subscribeToList().map { rows ->
            UpdateVersions(
                candidates = VersionCandidates(
                    versions = rows.map { (version) -> version },
                    between = queries.updatesBetween(after, ::mapListedEntry).awaitAsList(),
                ),
                files = rows.associate { (version, files) -> version.key.id to files },
            )
        }
    }

    private fun mapListedEntry(mangaId: Long, remoteNumber: String?, remoteOrder: Long): ListedEntry {
        return ListedEntry(mangaId = mangaId, number = remoteNumber.toChapterNumber(), sourceOrder = remoteOrder)
    }

    private fun mapVersionWithFiles(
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
        stateDateFetch: Instant,
        remoteName: String,
        remoteUrl: String,
    ): Pair<ChapterVersion, VersionFiles> {
        val version = mapVersion(
            id = id,
            mangaId = mangaId,
            remoteNumber = remoteNumber,
            remoteVolume = remoteVolume,
            remoteLanguage = remoteLanguage,
            remoteScanlators = remoteScanlators,
            remoteOrder = remoteOrder,
            userRead = userRead,
            userBookmark = userBookmark,
            userLastPageRead = userLastPageRead,
            stateDateFetch = stateDateFetch,
        )
        return version to VersionFiles(name = remoteName, scanlator = remoteScanlators.toScanlator(), url = remoteUrl)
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
        stateDateFetch: Instant,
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
        fetchedAt = stateDateFetch,
    )
}
