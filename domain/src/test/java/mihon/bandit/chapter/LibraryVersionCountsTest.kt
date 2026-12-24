package mihon.bandit.chapter

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga

class LibraryVersionCountsTest {

    private val repository = mockk<ChapterVersionRepository>()
    private val counts = LibraryVersionCounts(repository)

    private val harbor = version(1, 1, "Harbor", read = true)
    private val vellum = version(2, 1, "Vellum", read = true)

    @Test
    fun `counts each chapter once`() = runTest {
        coEvery { repository.getLibraryVersions(listOf(1L, 2L)) } returns VersionCandidates(listOf(harbor, vellum))

        counts.countOnce(listOf(series(1, total = 3, read = 2), series(2, total = 4, read = 0))) shouldBe
            listOf(series(1, total = 2, read = 1), series(2, total = 4, read = 0))
    }

    @Test
    fun `reads the versions again only for series whose counts changed`() = runTest {
        coEvery { repository.getLibraryVersions(listOf(1L, 2L)) } returns VersionCandidates(listOf(harbor, vellum))
        coEvery { repository.getLibraryVersions(listOf(1L)) } returns
            VersionCandidates(listOf(harbor, vellum.copy(read = false)))

        val _ = counts.countOnce(listOf(series(1, total = 3, read = 2), series(2, total = 4, read = 0)))
        val _ = counts.countOnce(listOf(series(1, total = 3, read = 2), series(2, total = 4, read = 0)))
        val afterChange = counts.countOnce(listOf(series(1, total = 3, read = 1), series(2, total = 4, read = 0)))

        afterChange.first() shouldBe series(1, total = 2, read = 1)
        coVerify(exactly = 1) { val _ = repository.getLibraryVersions(listOf(1L, 2L)) }
        coVerify(exactly = 1) { val _ = repository.getLibraryVersions(listOf(1L)) }
    }

    private fun series(id: Long, total: Long, read: Long) = LibraryManga(
        manga = Manga.create().copy(id = id),
        categories = emptyList(),
        totalChapters = total,
        readCount = read,
        bookmarkCount = 0,
        latestUpload = null,
        chapterFetchedAt = null,
        lastRead = null,
    )

    private fun version(id: Long, mangaId: Long, scanlator: String, read: Boolean): ChapterVersion {
        return Chapter.create()
            .copy(
                id = id,
                mangaId = mangaId,
                number = "5",
                scanlators = listOf(scanlator),
                sourceOrder = id,
                read = read,
            )
            .asVersion()
    }
}
