package mihon.bandit.library

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mihon.bandit.chapter.readChapterCount
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga

class StatusPickTest {

    // Chapter 1 read in both versions, 2 read, 3 read in one of two versions, 4 not read
    private val chapters = listOf(
        chapter(id = 1, number = "1", scanlator = "Harbor", order = 6, read = true),
        chapter(id = 2, number = "1", scanlator = "Vellum", order = 5, read = true),
        chapter(id = 3, number = "2", scanlator = "Harbor", order = 4, read = true),
        chapter(id = 4, number = "3", scanlator = "Harbor", order = 3, read = true),
        chapter(id = 5, number = "3", scanlator = "Vellum", order = 2, read = false),
        chapter(id = 6, number = "4", scanlator = "Harbor", order = 1, read = false),
    )
    private val readEntries = chapters.count { it.read }.toLong()
    private val readChapters = chapters.readChapterCount()
    private val pickByEntries = StatusPick(ReadingStatus.OnHold, readCount = readEntries)

    @Test
    fun `a pick that counted entries holds for exactly as long once it counts chapters`() {
        (0L..6L).forEach { savedCount ->
            val byEntries = StatusPick(ReadingStatus.OnHold, readCount = savedCount)
            val byChapters = byEntries.countedByChapters(chapters)

            byChapters.countsChapters shouldBe true
            ReadingSectionRules.pickedStatus(readChapters, byChapters) shouldBe
                ReadingSectionRules.pickedStatus(readEntries, byEntries)
        }
    }

    @Test
    fun `once counting chapters only a new chapter read ends a pick`() {
        val pick = StatusPick(ReadingStatus.Dropped, readCount = readEntries).countedByChapters(chapters)
        val otherVersionRead = chapters.map { if (it.id == 5L) it.copy(read = true) else it }
        val newChapterRead = chapters.map { if (it.id == 6L) it.copy(read = true) else it }

        ReadingSectionRules.pickedStatus(otherVersionRead.readChapterCount(), pick) shouldBe ReadingStatus.Dropped
        ReadingSectionRules.pickedStatus(newChapterRead.readChapterCount(), pick) shouldBe null
    }

    @Test
    fun `a pick that counts chapters stays as it is`() {
        val pick = StatusPick(ReadingStatus.OnHold, readCount = 2, countsChapters = true)

        pick.countedByChapters(chapters) shouldBe pick
    }

    @Test
    fun `a pick saved before chapters counted once reads as counting entries`() {
        val json = Json { ignoreUnknownKeys = true }

        json.decodeFromString<StatusPick>("""{"status":"OnHold","readCount":3}""") shouldBe
            StatusPick(ReadingStatus.OnHold, readCount = 3, countsChapters = false)
        val saved = json.encodeToString(StatusPick(ReadingStatus.OnHold, readCount = 3, countsChapters = true))
        json.decodeFromString<StatusPick>(saved).countsChapters shouldBe true
    }

    @Test
    fun `a pick waits for its series' chapters before it's counted by them`() = runTest {
        val saved = InMemoryPreference("picks", null, mapOf("1 /paper-moons" to pickByEntries))
        val getChapters = mockk<GetChaptersByMangaId> { coEvery { await(1, any()) } returns emptyList() }
        val picks = StatusPicks(
            preferenceStore = mockk {
                every { getObjectFromString<Map<String, StatusPick>>(any(), any(), any(), any()) } returns saved
            },
            json = Json,
            getMangaByUrlAndSourceId = mockk {
                coEvery { await("/paper-moons", 1) } returns Manga.create().copy(id = 1)
            },
            getChaptersByMangaId = getChapters,
        )

        picks.getAll() shouldBe mapOf("1 /paper-moons" to pickByEntries)
        saved.get() shouldBe mapOf("1 /paper-moons" to pickByEntries)

        coEvery { getChapters.await(1, any()) } returns chapters
        val byChapters = mapOf("1 /paper-moons" to pickByEntries.countedByChapters(chapters))
        picks.getAll() shouldBe byChapters
        saved.get() shouldBe byChapters
    }

    private fun chapter(id: Long, number: String, scanlator: String, order: Long, read: Boolean): Chapter {
        return Chapter.create().copy(
            id = id,
            mangaId = 1,
            number = number,
            scanlators = listOf(scanlator),
            sourceOrder = order,
            read = read,
        )
    }
}
