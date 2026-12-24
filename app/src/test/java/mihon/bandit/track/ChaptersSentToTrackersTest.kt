package mihon.bandit.track

import eu.kanade.domain.track.interactor.AddTracks
import eu.kanade.domain.track.interactor.SyncChapterProgressWithTrack
import eu.kanade.tachiyomi.data.track.EnhancedTracker
import eu.kanade.tachiyomi.data.track.Tracker
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.track.model.Track
import eu.kanade.tachiyomi.data.database.models.Track as DbTrack

class ChaptersSentToTrackersTest {

    // Chapter 2 is read in Harbor's version only, so the reader has read on to chapter 3
    private val chapters = listOf(
        chapter(id = 1, number = "1", scanlator = "Harbor", order = 5, read = true),
        chapter(id = 2, number = "2", scanlator = "Vellum", order = 4, read = false),
        chapter(id = 3, number = "2", scanlator = "Harbor", order = 3, read = true),
        chapter(id = 4, number = "3", scanlator = "Harbor", order = 2, read = true),
        chapter(id = 5, number = "4", scanlator = "Harbor", order = 1, read = false),
    )

    @Test
    fun `linking a tracker sends the last chapter read in a row, in any version`() = runTest {
        val tracker = mockk<Tracker>(relaxed = true) {
            coEvery { bind(any(), any()) } answers { firstArg() }
        }
        val addTracks = AddTracks(
            upsertTrack = mockk(relaxed = true),
            syncChapterProgressWithTrack = mockk(relaxed = true),
            getChaptersByMangaId = mockk { coEvery { await(1, any()) } returns chapters },
            trackerManager = mockk(),
            getHistory = mockk { coEvery { await(1) } returns emptyList() },
        )
        val item = DbTrack.create(serviceId = 1).apply {
            manga_id = 1
            title = "Example series"
        }

        addTracks.bind(tracker, item, mangaId = 1)

        coVerify { tracker.setRemoteLastChapterRead(any(), 3) }
    }

    @Test
    fun `syncing counts a chapter read in any version and marks every version up to the tracker read`() = runTest {
        val tracker = mockk<Tracker>(moreInterfaces = arrayOf(EnhancedTracker::class)) {
            coEvery { update(any(), any()) } answers { firstArg() }
        }
        val updates = slot<List<ChapterUpdate>>()
        val updateChapter = mockk<UpdateChapter> { coEvery { awaitAll(capture(updates)) } returns Unit }
        val sync = SyncChapterProgressWithTrack(
            updateChapter = updateChapter,
            upsertTrack = mockk(relaxed = true),
            getChaptersByMangaId = mockk { coEvery { await(1, any()) } returns chapters },
        )

        sync.await(mangaId = 1, remoteTrack = track(lastChapterRead = 2.0), tracker = tracker)

        coVerify { val _ = tracker.update(match { it.last_chapter_read == 3.0 }, any()) }
        updates.captured.map { it.id } shouldBe listOf(2L)
    }

    private fun track(lastChapterRead: Double) = Track(
        id = 1,
        mangaId = 1,
        trackerId = 1,
        remoteId = 1,
        libraryId = null,
        title = "Example series",
        lastChapterRead = lastChapterRead,
        totalChapters = 0,
        status = 0,
        score = 0.0,
        remoteUrl = "",
        startDate = null,
        finishDate = null,
        private = false,
    )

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
