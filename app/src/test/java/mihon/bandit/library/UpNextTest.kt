package mihon.bandit.library

import io.kotest.matchers.shouldBe
import mihon.bandit.chapter.UnreadArrivals
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class UpNextTest {

    private val today = Instant.fromEpochSeconds(1_700_000_000)
    private val lastWeek = today - 7.days

    @Test
    fun `a series caught up with goes by its newest chapter`() {
        val manga = series(lastRead = lastWeek, unread = UnreadArrivals(first = lastWeek + 1.days, last = today))

        manga.upNextDate(isSetAside = false) shouldBe today
    }

    @Test
    fun `a series left behind goes by when it was read, whatever arrives`() {
        val manga = series(lastRead = lastWeek, unread = UnreadArrivals(first = lastWeek - 1.days, last = today))

        manga.upNextDate(isSetAside = false) shouldBe lastWeek
    }

    @Test
    fun `a series with nothing unread goes by when it was read`() {
        series(lastRead = lastWeek, unread = null).upNextDate(isSetAside = false) shouldBe lastWeek
    }

    @Test
    fun `new chapters don't count for a series on hold or never started`() {
        val unread = UnreadArrivals(first = today, last = today)

        series(lastRead = lastWeek, unread = unread).upNextDate(isSetAside = true) shouldBe lastWeek
        series(lastRead = null, unread = unread, read = 0).upNextDate(isSetAside = false) shouldBe null
    }

    @Test
    fun `a series marked as read without reading goes by the chapters since it was added`() {
        val added = lastWeek
        val before = UnreadArrivals(first = added - 1.days, last = today)
        val after = UnreadArrivals(first = added + 1.days, last = today)

        series(lastRead = null, unread = after, added = added).upNextDate(isSetAside = false) shouldBe today
        series(lastRead = null, unread = before, added = added).upNextDate(isSetAside = false) shouldBe null
    }

    private fun series(
        lastRead: Instant?,
        unread: UnreadArrivals?,
        read: Long = 5,
        added: Instant? = null,
    ) = LibraryManga(
        manga = Manga.create().copy(id = 1, favoriteAt = added),
        categories = emptyList(),
        totalChapters = 10,
        readCount = read,
        bookmarkCount = 0,
        latestUpload = null,
        chapterFetchedAt = null,
        lastRead = lastRead,
        unreadArrivals = unread,
    )
}
