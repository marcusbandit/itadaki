package mihon.bandit.library

import eu.kanade.tachiyomi.data.track.TrackerManager
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import mihon.bandit.hidden.HiddenManga
import org.junit.jupiter.api.Test
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaStatus
import tachiyomi.domain.track.interactor.GetTracksPerManga

class ReadingSectionsTest {

    @Test
    fun `an update checks marked series while they're behind too, but no hidden ones`() = runTest {
        val caughtUp = libraryManga(id = 1, read = 10, status = MangaStatus.OnHiatus)
        val behind = libraryManga(id = 2, read = 4, status = MangaStatus.OnHiatus)
        val markedBehind = libraryManga(id = 3, read = 4, status = MangaStatus.Completed)
        val hidden = libraryManga(id = 4, read = 10, status = MangaStatus.OnHiatus)
        val sections = readingSections(
            records = mapOf(seriesKey(markedBehind.manga) to HiatusRecord(sinceMillis = 1, manual = true)),
            hiddenIds = setOf(hidden.id),
        )

        sections.hiatusIds(listOf(caughtUp, behind, markedBehind, hidden)) shouldBe setOf(caughtUp.id, markedBehind.id)
    }

    private fun readingSections(records: Map<String, HiatusRecord>, hiddenIds: Set<Long>) = ReadingSections(
        context = mockk(relaxed = true),
        getLibraryManga = mockk(),
        getTracksPerManga = mockk<GetTracksPerManga> { coEvery { await() } returns emptyMap() },
        getCategories = mockk<GetCategories> { coEvery { await() } returns emptyList() },
        trackerManager = mockk<TrackerManager> { every { trackers } returns emptyList() },
        trackPreferences = mockk(),
        hiatusStore = mockk<HiatusStore> { coEvery { get() } returns records },
        hiatusHolds = mockk<HiatusHolds> { coEvery { getAll() } returns emptyMap() },
        hiddenManga = mockk<HiddenManga> { every { ids } returns MutableStateFlow(hiddenIds) },
        statusPicks = mockk<StatusPicks> { coEvery { getAll() } returns emptyMap() },
        layoutStore = mockk(),
        getChaptersByMangaId = mockk(),
        preferenceStore = mockk(relaxed = true),
        appScope = mockk(),
    )

    private fun libraryManga(id: Long, read: Long, status: MangaStatus) = LibraryManga(
        manga = Manga.create().copy(id = id, url = "/series/$id", status = status),
        categories = emptyList(),
        totalChapters = 10,
        readCount = read,
        bookmarkCount = 0,
        latestUpload = null,
        chapterFetchedAt = null,
        lastRead = null,
    )
}
