package mihon.bandit.chapter

import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

interface ChapterVersionRepository {

    /** The entries of these library series that can be versions of another, minus the excluded scanlators' ones. */
    suspend fun getLibraryVersions(mangaIds: Collection<Long>): VersionCandidates

    /** The unread arrivals of these library series among the entries [getLibraryVersions] leaves out, by series. */
    suspend fun getLoneUnreadArrivals(mangaIds: Collection<Long>): Map</* Manga */ Long, UnreadArrivals>

    /** Each library series' [SeriesFingerprint] by its id. */
    suspend fun getLibraryFingerprints(): Map<Long, SeriesFingerprint>

    /**
     * The entries that can be versions of a chapter that Updates lists as uploaded after [after], minus the excluded
     * scanlators' ones.
     */
    fun subscribeVersionsOfUpdates(after: Instant): Flow<UpdateVersions>
}
