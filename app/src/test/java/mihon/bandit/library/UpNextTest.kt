package mihon.bandit.library

import io.kotest.matchers.shouldBe
import mihon.bandit.chapter.UnreadArrivals
import mihon.bandit.history.ChapterRead
import mihon.bandit.history.SeriesReads
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class UpNextTest {

    private val now = Instant.fromEpochSeconds(1_800_000_000)

    private val library = mutableListOf<LibraryManga>()
    private val reads = mutableMapOf<String, SeriesReads>()

    @Test
    fun `the series read last is first, however much is left of it`() {
        add("Backlog", left = 160, read = 10, lastReadDaysAgo = 1)
        add("New chapter", left = 1, read = 200, lastReadDaysAgo = 8, arrivedDaysAgo = 0)

        order() shouldBe listOf("Backlog", "New chapter")
    }

    @Test
    fun `nothing takes the first place while caught up on the series read last`() {
        add("Caught up", left = 0, read = 50, lastReadDaysAgo = 0)
        add("Backlog", left = 160, read = 10, lastReadDaysAgo = 1)
        add("New chapter", left = 1, read = 200, lastReadDaysAgo = 8, arrivedDaysAgo = 0)

        order() shouldBe listOf("New chapter", "Backlog", "Caught up")
    }

    @Test
    fun `more read and less left are both higher`() {
        add("Read last", left = 5, read = 5, lastReadDaysAgo = 0)
        add("Much left", left = 10, read = 100, lastReadDaysAgo = 9, arrivedDaysAgo = 2)
        add("Little read", left = 2, read = 4, lastReadDaysAgo = 9, arrivedDaysAgo = 2)
        add("Much read", left = 2, read = 100, lastReadDaysAgo = 9, arrivedDaysAgo = 2)

        order() shouldBe listOf("Read last", "Much read", "Much left", "Little read")
    }

    @Test
    fun `the time spent waiting for a chapter doesn't count`() {
        add("Read last", left = 5, read = 5, lastReadDaysAgo = 0)
        add("Left behind", left = 1, read = 100, lastReadDaysAgo = 20, arrivedDaysAgo = 30)
        add("Waited for", left = 1, read = 100, lastReadDaysAgo = 300, arrivedDaysAgo = 1)

        order() shouldBe listOf("Read last", "Waited for", "Left behind")
    }

    @Test
    fun `a hiatus stops the time, while it lasts and after`() {
        add("Read last", left = 5, read = 5, lastReadDaysAgo = 0)
        add("Never paused", left = 5, read = 100, lastReadDaysAgo = 50, arrivedDaysAgo = 60)
        add("Paused", left = 5, read = 100, lastReadDaysAgo = 100, arrivedDaysAgo = 110)
        add("Was paused", left = 5, read = 100, lastReadDaysAgo = 100, arrivedDaysAgo = 110)

        order(
            records = mapOf(key("Paused") to HiatusRecord(millisAgo(98))),
            periods = mapOf(key("Was paused") to listOf(HiatusPeriod(millisAgo(200), millisAgo(10)))),
        ) shouldBe listOf("Read last", "Paused", "Was paused", "Never paused")
    }

    @Test
    fun `chapters only marked as read count for less`() {
        add("Read last", left = 5, read = 5, lastReadDaysAgo = 0)
        add("Marked", left = 1, read = 50, lastReadDaysAgo = null, arrivedDaysAgo = 1)
        add("Read", left = 1, read = 50, lastReadDaysAgo = 9, arrivedDaysAgo = 1)

        order() shouldBe listOf("Read last", "Read", "Marked")
    }

    @Test
    fun `a series set aside or never started comes after the ones waiting`() {
        add("Dropped", left = 1, read = 100, lastReadDaysAgo = 0)
        add("Never started", left = 1, read = 0, lastReadDaysAgo = null, arrivedDaysAgo = 0)
        add("Waiting", left = 90, read = 2, lastReadDaysAgo = 200)

        order(setAside = setOf("Dropped")) shouldBe listOf("Waiting", "Dropped", "Never started")
    }

    @Test
    fun `a sitting counts as a read`() {
        add("Backlog", left = 160, read = 10, lastReadDaysAgo = 30)
        add("New chapter", left = 1, read = 200, lastReadDaysAgo = 8, arrivedDaysAgo = 0)

        order(sittings = mapOf(key("Backlog") to now)) shouldBe listOf("Backlog", "New chapter")
    }

    @Test
    fun `hiatuses that overlap stop the time once`() {
        add("Read last", left = 5, read = 5, lastReadDaysAgo = 0)
        add("Paused once", left = 5, read = 100, lastReadDaysAgo = 100, arrivedDaysAgo = 110)
        add("Same pause twice", left = 5, read = 100, lastReadDaysAgo = 101, arrivedDaysAgo = 110)

        // Without the overlap both were left for as long, but for a day
        order(
            records = mapOf(key("Same pause twice") to HiatusRecord(millisAgo(50))),
            periods = mapOf(
                key("Paused once") to listOf(HiatusPeriod(millisAgo(50), millisAgo(0))),
                key("Same pause twice") to listOf(HiatusPeriod(millisAgo(50), millisAgo(20))),
            ),
        ) shouldBe listOf("Read last", "Paused once", "Same pause twice")
    }

    @Test
    fun `a hidden series doesn't take the first place`() {
        add("Hidden", left = 5, read = 5, lastReadDaysAgo = 0)
        add("Backlog", left = 160, read = 10, lastReadDaysAgo = 1)
        add("New chapter", left = 1, read = 200, lastReadDaysAgo = 8, arrivedDaysAgo = 0)

        order(hidden = setOf("Hidden")).filterNot { it == "Hidden" } shouldBe listOf("Backlog", "New chapter")
    }

    @Test
    fun `history's date gives way to a sitting with the chapter, but not to an older one`() {
        fun read(chapter: Int, daysAgo: Int) = ChapterRead(
            title = "salt and ember",
            sourceId = 10,
            seriesUrl = "/series/1",
            chapterUrl = "/series/1/$chapter",
            number = "$chapter",
            openedAt = now - daysAgo.days,
        )
        fun sitting(chapter: Int, daysAgo: Int) =
            Sitting("20 /new", "/series/1/$chapter", millisAgo(daysAgo), 5, isRead = true, movedFrom = "10 /series/1")

        val reads = listOf(read(chapter = 1, daysAgo = 9), read(chapter = 2, daysAgo = 3))
        val copy = read(chapter = 1, daysAgo = 12).copy(sourceId = 30)
        fun readsWith(vararg sittings: Sitting) = readsByTitle(reads + copy, sittings.toList())["salt and ember"]

        readsWith() shouldBe SeriesReads(2, now - 3.days)
        readsWith(sitting(chapter = 2, daysAgo = 3)) shouldBe SeriesReads(2, now - 9.days)
        // Restored from another phone, where it was read after this one's sitting
        readsWith(sitting(chapter = 2, daysAgo = 5)) shouldBe SeriesReads(2, now - 3.days)
    }

    private fun add(title: String, left: Long, read: Long, lastReadDaysAgo: Int?, arrivedDaysAgo: Int = 400) {
        val arrived = now - arrivedDaysAgo.days
        library += LibraryManga(
            manga = Manga.create().copy(id = library.size + 1L, source = 10, url = title, title = title),
            categories = emptyList(),
            totalChapters = read + left,
            readCount = read,
            bookmarkCount = 0,
            latestUpload = null,
            chapterFetchedAt = null,
            lastRead = null,
            unreadArrivals = UnreadArrivals(arrived, arrived).takeIf { left > 0 },
        )
        if (lastReadDaysAgo != null) reads[title.lowercase()] = SeriesReads(read, now - lastReadDaysAgo.days)
    }

    private fun order(
        setAside: Set<String> = emptySet(),
        hidden: Set<String> = emptySet(),
        sittings: Map<String, Instant> = emptyMap(),
        records: Map<String, HiatusRecord> = emptyMap(),
        periods: Map<String, List<HiatusPeriod>> = emptyMap(),
    ): List<String> {
        val setAsideIds = library.filter { it.manga.title in setAside }.mapTo(HashSet()) { it.id }
        val hiddenIds = library.filter { it.manga.title in hidden }.mapTo(HashSet()) { it.id }
        val ranks = UpNext(reads, sittings, records, periods).ranks(library, setAsideIds, hiddenIds, now)
        return library.sortedByDescending { ranks.getValue(it.id) }.map { it.manga.title }
    }

    private fun key(title: String) = seriesKey(10, title)

    private fun millisAgo(days: Int) = (now - days.days).toEpochMilliseconds()
}
