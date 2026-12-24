package mihon.bandit.chapter

interface ChapterVersionRepository {

    /** The entries of library series that can be versions of another, minus the excluded scanlators' ones. */
    suspend fun getLibraryVersions(): List<ChapterVersion>
}
