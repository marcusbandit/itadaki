package mihon.bandit.chapter

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga

class NextChaptersTest {

    private val one = chapter(1, "1", "Harbor", order = 4)
    private val twoHarbor = chapter(2, "2", "Harbor", order = 3)
    private val twoVellum = chapter(3, "2", "Vellum", order = 2)
    private val three = chapter(4, "3", "Harbor", order = 1)
    private val four = chapter(5, "4", "Harbor", order = 0)

    @Test
    fun `downloads ahead from the chapter being read when another version of it is read`() = runTest {
        val readVellum = twoVellum.copy(read = true)

        nextChapters(one, twoHarbor, readVellum, three, four).await(1, twoHarbor.id) shouldBe listOf(three, four)
    }

    @Test
    fun `downloads no chapter that has a version downloaded or queued`() = runTest {
        val startedHarbor = twoHarbor.copy(lastPageRead = 4)

        nextChapters(one, startedHarbor, twoVellum, three, four)
            .awaitToDownload(1, isDownloaded = { it == twoVellum }, isQueued = { it == four }) shouldBe
            listOf(one, three)
    }

    private fun nextChapters(vararg chapters: Chapter): GetNextChapters {
        val getChaptersByMangaId = mockk<GetChaptersByMangaId>()
        coEvery { getChaptersByMangaId.await(1, applyScanlatorFilter = true) } returns chapters.toList()
        val getManga = mockk<GetManga>()
        coEvery { getManga.await(1) } returns Manga.create().copy(id = 1)
        return GetNextChapters(getChaptersByMangaId, getManga, mockk())
    }

    private fun chapter(id: Long, number: String, scanlator: String, order: Long): Chapter {
        return Chapter.create().copy(
            id = id,
            mangaId = 1,
            number = number,
            scanlators = listOf(scanlator),
            sourceOrder = order,
        )
    }
}
