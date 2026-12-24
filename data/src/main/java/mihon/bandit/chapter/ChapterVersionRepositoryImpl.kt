package mihon.bandit.chapter

import app.cash.sqldelight.async.coroutines.awaitAsList
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.data.Database
import tachiyomi.domain.chapter.model.toChapterNumber
import kotlin.time.Instant

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class ChapterVersionRepositoryImpl(
    private val database: Database,
) : ChapterVersionRepository {

    override suspend fun getLibraryVersions(): List<ChapterVersion> {
        return database.chapterVersionsQueries.libraryVersions(::mapVersion).awaitAsList()
    }

    override suspend fun getVersionsOfUpdates(after: Instant): List<ChapterVersion> {
        return database.chapterVersionsQueries.versionsOfUpdates(after, ::mapVersion).awaitAsList()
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
        lastPageRead = userLastPageRead.toLong(),
    )
}
