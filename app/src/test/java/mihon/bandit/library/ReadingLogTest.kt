package mihon.bandit.library

import android.content.Context
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mihon.bandit.reader.PageSpan
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import java.io.File

class ReadingLogTest {

    @TempDir
    lateinit var folder: File

    private val series = Manga.create().copy(id = 1, source = 10, url = "/series/1")

    private val first = Sitting("10 /series/1", "/series/1/1", endedAtMillis = 10, durationMillis = 5, isRead = false)
    private val seen = PageSpan(count = 12, first = 0, last = 14, total = 15, wasRead = false)
    private val again = first.copy(endedAtMillis = 20, isRead = true, pages = seen)
    private val next = first.copy(chapter = "/series/1/2", endedAtMillis = 30)
    private val other = first.copy(series = "10 /series/2", chapter = "/series/2/1", endedAtMillis = 40)

    @Test
    fun `every sitting of a chapter is kept, also after a restart`() = runTest {
        launch().getAll() shouldBe emptyList()
        fill()

        launch().getAll() shouldBe listOf(first, again, next, other)
    }

    @Test
    fun `what goes from history goes from here`() = runTest {
        fill()
        val log = launch()

        log.remove(mangaId = 1, chapterId = 5)
        log.getAll() shouldBe listOf(next, other)

        log.remove(mangaId = 1)
        log.getAll() shouldBe listOf(other)

        log.clear()
        log.getAll() shouldBe emptyList()
    }

    @Test
    fun `a series moved to another source takes its sittings along`() = runTest {
        fill()
        val log = launch()

        log.onMigrate(from = series, to = series.copy(id = 2, source = 20))

        log.getAll().map { it.series } shouldBe
            listOf("20 /series/1", "20 /series/1", "20 /series/1", "10 /series/2")
    }

    @Test
    fun `a moved series still loses what goes from its old entry in history`() = runTest {
        fill()
        val log = launch()
        val moved = series.copy(id = 2, source = 20)
        log.onMigrate(from = series, to = moved)
        log.onMigrate(from = moved, to = series.copy(id = 3, source = 30))

        log.remove(mangaId = 1, chapterId = 5)
        log.getAll().map { it.series to it.chapter } shouldBe
            listOf("30 /series/1" to "/series/1/2", "10 /series/2" to "/series/2/1")

        log.remove(mangaId = 1)
        log.getAll() shouldBe listOf(other)
    }

    @Test
    fun `a sitting that was cut off loses only itself`() = runTest {
        launch().add(first)
        folder.listFiles()!!.single().appendText("\n{\"series\":\"10 /ser")

        launch().add(next)

        launch().getAll() shouldBe listOf(first, next)
    }

    @Test
    fun `a quick look isn't reading, but a quarter of a chapter is`() {
        first.isReading shouldBe false
        val firstPages = PageSpan(count = 3, first = 0, last = 2, total = 20, wasRead = false)
        first.copy(pages = firstPages).isReading shouldBe false
        // Going back to look something up in a chapter that was read before
        val lookedUp = PageSpan(count = 1, first = 9, last = 9, total = 20, wasRead = true)
        first.copy(isRead = true, pages = lookedUp).isReading shouldBe false
        val quarter = PageSpan(count = 5, first = 0, last = 4, total = 20, wasRead = false)
        first.copy(pages = quarter).isReading shouldBe true
    }

    @Test
    fun `the last few pages are reading when they finish the chapter`() {
        val lastPages = PageSpan(count = 3, first = 17, last = 19, total = 20, wasRead = false)

        first.copy(isRead = true, pages = lastPages).isReading shouldBe true
        first.copy(isRead = true, pages = lastPages.copy(wasRead = true)).isReading shouldBe false
    }

    @Test
    fun `whoever follows the log sees a sitting once it's added`() = runTest {
        val log = launch()
        log.changes().first() shouldBe emptyList()

        log.add(first)

        log.changes().first() shouldBe listOf(first)
    }

    private suspend fun fill() = launch().run { listOf(first, again, next, other).forEach { add(it) } }

    private fun launch() = ReadingLog(
        context = mockk<Context> { every { filesDir } returns folder },
        json = Json,
        getManga = mockk { coEvery { await(1L) } returns series },
        getChapter = mockk { coEvery { await(5L) } returns Chapter.create().copy(id = 5, url = "/series/1/1") },
    )
}
