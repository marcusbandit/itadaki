package mihon.bandit.chapter

import kotlin.time.Instant

interface ChapterVersionRepository {

    /** The entries of library series that can be versions of another, minus the excluded scanlators' ones. */
    suspend fun getLibraryVersions(): List<ChapterVersion>

    /**
     * The entries that can be versions of a chapter that Updates lists as uploaded after [after], minus the excluded
     * scanlators' ones.
     */
    suspend fun getVersionsOfUpdates(after: Instant): List<ChapterVersion>
}
