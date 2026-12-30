package mihon.bandit.reader

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SeenPagesTest {

    private val seenPages = SeenPages()

    @Test
    fun `a page gone back to counts once`() {
        listOf(4, 5, 6, 5, 4).forEach { seenPages.add(chapterId = 1, index = it, total = 20, isRead = false) }

        seenPages.take(1) shouldBe PageSpan(count = 3, first = 4, last = 6, total = 20, wasRead = false)
    }

    @Test
    fun `the next chapter's first page stays with it`() {
        seenPages.add(chapterId = 1, index = 19, total = 20, isRead = false)
        seenPages.add(chapterId = 2, index = 0, total = 30, isRead = true)

        seenPages.take(1) shouldBe PageSpan(count = 1, first = 19, last = 19, total = 20, wasRead = false)
        seenPages.take(2) shouldBe PageSpan(count = 1, first = 0, last = 0, total = 30, wasRead = true)
    }

    @Test
    fun `finishing the chapter doesn't change that it was unread before`() {
        seenPages.add(chapterId = 1, index = 18, total = 20, isRead = false)
        seenPages.add(chapterId = 1, index = 19, total = 20, isRead = true)

        seenPages.take(1)?.wasRead shouldBe false
    }

    @Test
    fun `each sitting starts over`() {
        seenPages.add(chapterId = 1, index = 3, total = 20, isRead = false)
        val _ = seenPages.take(1)

        seenPages.take(1) shouldBe null
    }
}
