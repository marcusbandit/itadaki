package mihon.bandit.chapter

import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

/**
 * The terms each entry adds to libraryFingerprints' sums in chapterVersions.sq, written out again since the repository
 * has no database to run it on in tests. Long arithmetic truncates as SQLite's does.
 */
class FingerprintMixTest {

    @Test
    fun `reading other chapters changes the read mix where hashes linear in the ids would not`() {
        readMix(1000, 1003) shouldNotBe readMix(1001, 1002)
        // Equal sums and equal sums of squares, which a square of a linear hash alone would miss
        readMix(1, 5, 6) shouldNotBe readMix(2, 3, 7)
    }

    @Test
    fun `no chapter's read state is left out of the read mix`() {
        (1L..1_000_000L).count { readTerm(it) == 0L } shouldBe 0
    }

    @Test
    fun `swapping two entries' places or changing a number changes the list mix`() {
        val entries = (1L..20L).map { Entry(id = 990 + it, order = it, numberMillis = it * 1000) }
        val swapped = entries.map {
            when (it.id) {
                993L -> it.copy(order = 9)
                999L -> it.copy(order = 3)
                else -> it
            }
        }
        val renumbered = entries.map { if (it.id == 995L) it.copy(numberMillis = 5500) else it }

        listMix(swapped) shouldNotBe listMix(entries)
        listMix(renumbered) shouldNotBe listMix(entries)
    }

    private data class Entry(val id: Long, val order: Long, val numberMillis: Long)

    private fun readTerm(id: Long): Long = id * 1103515245 % 2147483647 * (id * 69069 % 65521 + 1)

    private fun readMix(vararg readIds: Long): Long = readIds.sumOf(::readTerm)

    private fun listMix(entries: List<Entry>): Long = entries.sumOf { entry ->
        val wideHash = (
            entry.id % 2147483647 * 1664525 +
                entry.order % 2147483647 * 22695477 +
                entry.numberMillis % 2147483647 * 134775813
            ) % 2147483647 + 2147483647
        val narrowHash = (entry.id % 65521 * 40503 + entry.order % 65521 * 52711) % 65521 + 65521
        wideHash * narrowHash
    }
}
