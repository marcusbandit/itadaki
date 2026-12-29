package mihon.bandit.chapter

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.time.Instant

class VersionCountsFileTest {

    private val counts = mapOf(
        7L to CountedSeries(
            SeriesFingerprint(
                chapters = 12,
                readMix = -5,
                listMix = 4_000_000_000,
                lastUpdate = 1_700_000_000_000,
                excluded = 99,
            ),
            ExtraVersions(total = 3, read = 2),
            UnreadArrivals(first = Instant.fromEpochMilliseconds(5), last = Instant.fromEpochMilliseconds(9)),
        ),
        8L to CountedSeries(
            SeriesFingerprint(chapters = 0, readMix = 0, listMix = 0, lastUpdate = 0, excluded = 0),
            ExtraVersions(total = 0, read = 0),
        ),
    )

    @Test
    fun `saved counts read back the same`() {
        decodeVersionCounts(encodeVersionCounts(counts)) shouldBe counts
    }

    @Test
    fun `a broken file reads as no counts`() {
        val saved = encodeVersionCounts(counts)

        decodeVersionCounts(ByteArray(0)) shouldBe emptyMap()
        decodeVersionCounts(saved.copyOf(saved.size - 3)) shouldBe emptyMap()
        decodeVersionCounts("not saved counts".toByteArray()) shouldBe emptyMap()
        decodeVersionCounts(Random(4).nextBytes(64)) shouldBe emptyMap()
    }

    @Test
    fun `a file from another format reads as no counts`() {
        val saved = encodeVersionCounts(counts)
        // The format comes first, as a big-endian int
        saved[3] shouldBe 2.toByte()
        saved[3] = 1

        decodeVersionCounts(saved) shouldBe emptyMap()
    }
}
