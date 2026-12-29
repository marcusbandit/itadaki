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
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class LibraryVersionCountsTest {

    private val repository = mockk<ChapterVersionRepository> {
        coEvery { getLoneUnreadArrivals(any()) } returns emptyMap()
    }
    private val store = SavedInMemory()
    private val counts = LibraryVersionCounts(repository, store)

    private val harbor = version(1, 1, "Harbor", read = true)
    private val vellum = version(2, 1, "Vellum", read = true)
    private val readTwice = VersionCandidates(listOf(harbor, vellum))
    private val readOnce = VersionCandidates(listOf(harbor, vellum.copy(read = false)))

    private val first = fingerprint(readMix = 10)
    private val other = fingerprint(readMix = 20)
    private val library = listOf(series(1, total = 3, read = 2), series(2, total = 4, read = 0))

    @Test
    fun `counts each chapter once`() = runTest {
        coEvery { repository.getLibraryFingerprints() } returns mapOf(1L to first, 2L to first)
        coEvery { repository.getLibraryVersions(setOf(1L, 2L)) } returns readTwice

        counts.countOnce(library) shouldBe listOf(series(1, total = 2, read = 1), series(2, total = 4, read = 0))
    }

    @Test
    fun `reads the versions again only for series whose fingerprint changed`() = runTest {
        coEvery { repository.getLibraryFingerprints() } returnsMany listOf(
            mapOf(1L to first, 2L to first),
            mapOf(1L to first, 2L to first),
            mapOf(1L to other, 2L to first),
        )
        coEvery { repository.getLibraryVersions(setOf(1L, 2L)) } returns readTwice
        coEvery { repository.getLibraryVersions(setOf(1L)) } returns readOnce

        val _ = counts.countOnce(library)
        val _ = counts.countOnce(library)
        val afterChange = counts.countOnce(listOf(series(1, total = 3, read = 1), series(2, total = 4, read = 0)))

        afterChange.first() shouldBe series(1, total = 2, read = 1)
        coVerify(exactly = 1) { val _ = repository.getLibraryVersions(setOf(1L, 2L)) }
        coVerify(exactly = 1) { val _ = repository.getLibraryVersions(setOf(1L)) }
        store.saves shouldBe 2
    }

    @Test
    fun `a start reads the versions again only for series that changed since the saved counts`() = runTest {
        store.saved = mapOf(
            1L to CountedSeries(first, ExtraVersions(total = 1, read = 1)),
            2L to CountedSeries(first, ExtraVersions(total = 0, read = 0)),
        )
        coEvery { repository.getLibraryFingerprints() } returns mapOf(1L to first, 2L to other)
        coEvery { repository.getLibraryVersions(setOf(2L)) } returns VersionCandidates(emptyList())

        counts.countOnce(library) shouldBe listOf(series(1, total = 2, read = 1), series(2, total = 4, read = 0))
        coVerify(exactly = 1) { val _ = repository.getLibraryVersions(any()) }
    }

    @Test
    fun `tells when unread chapters arrived, with several versions or one`() = runTest {
        val day = Instant.fromEpochSeconds(1_700_000_000)
        val lone = UnreadArrivals(first = day, last = day + 2.days)
        val unread = listOf(harbor, vellum).map { it.copy(read = false, fetchedAt = day + 5.days) }
        coEvery { repository.getLibraryFingerprints() } returns mapOf(1L to first, 2L to first)
        coEvery { repository.getLibraryVersions(setOf(1L, 2L)) } returns VersionCandidates(unread)
        coEvery { repository.getLoneUnreadArrivals(setOf(1L, 2L)) } returns mapOf(1L to lone, 2L to lone)

        counts.countOnce(library).map { it.unreadArrivals } shouldBe
            listOf(UnreadArrivals(first = day, last = day + 5.days), lone)
    }

    @Test
    fun `counts the chapters of entry counts from elsewhere`() = runTest {
        coEvery { repository.getLibraryFingerprints() } returns mapOf(1L to first, 2L to first)
        coEvery { repository.getLibraryVersions(setOf(1L, 2L)) } returns readTwice

        counts.chapterCounts(mapOf(1L to 3L, 2L to 4L)) shouldBe mapOf(1L to 2L, 2L to 4L)
    }

    @Test
    fun `forgets series that left the library`() = runTest {
        store.saved = mapOf(
            1L to CountedSeries(first, ExtraVersions(total = 1, read = 1)),
            2L to CountedSeries(first, ExtraVersions(total = 0, read = 0)),
        )
        coEvery { repository.getLibraryFingerprints() } returns mapOf(1L to first)

        val _ = counts.countOnce(library.take(1))

        store.saved.keys shouldBe setOf(1L)
    }

    private class SavedInMemory : VersionCountsStore {
        var saved = emptyMap<Long, CountedSeries>()
        var saves = 0

        override suspend fun load() = saved

        override suspend fun save(counts: Map<Long, CountedSeries>) {
            saved = counts
            saves++
        }
    }

    private fun fingerprint(readMix: Long) = SeriesFingerprint(
        chapters = 3,
        readMix = readMix,
        listMix = 30,
        lastUpdate = 40,
        excluded = 0,
    )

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
