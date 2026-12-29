package mihon.bandit.updates

import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.updates.UpdatesItem
import io.kotest.matchers.shouldBe
import mihon.bandit.chapter.ChapterVersion
import mihon.bandit.chapter.VersionCandidates
import mihon.bandit.chapter.VersionKey
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.TriState.DISABLED
import tachiyomi.core.common.preference.TriState.ENABLED_IS
import tachiyomi.core.common.preference.TriState.ENABLED_NOT
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.updates.model.UpdatesWithRelations
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class UpdateVersionsTest {

    private val today = Instant.fromEpochSeconds(1_700_000_000)

    @Test
    fun `versions of one chapter are one update, from when the first came`() {
        val harbor = update(1, "Harbor", dateFetch = today)
        val vellum = update(2, "Vellum", dateFetch = today - 1.days)
        val versions = listOf(version(1, "60", "Harbor", order = 0), version(2, "60", "Vellum", order = 1))

        val merged = listOf(harbor, vellum).mergeVersions(VersionCandidates(versions)).single()

        merged.update.chapterId shouldBe 1
        merged.update.dateFetch shouldBe today - 1.days
        merged.chapterIds shouldBe listOf(1L, 2L)
    }

    @Test
    fun `a chapter read in an older version is read`() {
        val vellum = update(2, "Vellum")
        val versions = listOf(version(1, "60", "Harbor", read = true), version(2, "60", "Vellum"))

        val merged = listOf(vellum).mergeVersions(VersionCandidates(versions)).single()

        merged.update.read shouldBe true
        merged.otherVersionIds shouldBe listOf(1L)
    }

    @Test
    fun `a scanlator's chapters with one number stay apart`() {
        val first = update(1, "Harbor")
        val second = update(2, "Harbor")
        val versions = listOf(version(1, "5", "Harbor"), version(2, "5", "Harbor"))

        listOf(first, second).mergeVersions(VersionCandidates(versions)) shouldBe listOf(first, second)
    }

    @Test
    fun `a downloaded version leads`() {
        val harbor = update(1, "Harbor")
        val vellum = update(2, "Vellum", downloaded = true)
        val versions = listOf(version(1, "60", "Harbor", order = 0), version(2, "60", "Vellum", order = 1))

        listOf(harbor, vellum).mergeVersions(VersionCandidates(versions)).single().update.chapterId shouldBe 2
    }

    @Test
    fun `the list stays newest first`() {
        val newChapter = update(3, "Harbor", dateFetch = today)
        val lateVersion = update(1, "Vellum", dateFetch = today - 1.days)
        val firstVersion = update(2, "Harbor", dateFetch = today - 5.days)
        val other = update(4, "Harbor", dateFetch = today - 3.days)
        val versions = listOf(
            version(1, "60", "Vellum"),
            version(2, "60", "Harbor"),
            version(3, "61", "Harbor"),
            version(4, "59", "Harbor"),
        )

        listOf(newChapter, lateVersion, other, firstVersion).mergeVersions(VersionCandidates(versions))
            .map { it.update.chapterId } shouldBe listOf(3L, 4L, 2L)
    }

    @Test
    fun `a chapter shows as downloaded when another version is`() {
        val harbor = update(1, "Harbor", lastPageRead = 4)
        val vellum = update(2, "Vellum", downloaded = true)
        val versions = listOf(version(1, "60", "Harbor", lastPageRead = 4), version(2, "60", "Vellum"))
        val downloadedOnly = updatesFilter(DISABLED, DISABLED, DISABLED, downloaded = ENABLED_IS)

        val merged = listOf(harbor, vellum).mergeVersions(VersionCandidates(versions), downloadedOnly).single()

        // The half read version leads, and the download of the other is the one to delete
        merged.update.chapterId shouldBe 2
        merged.downloadStateProvider() shouldBe Download.State.DOWNLOADED
        merged.chapterIds shouldBe listOf(2L, 1L)

        val all = listOf(harbor, vellum).mergeVersions(VersionCandidates(versions)).single()
        all.update.chapterId shouldBe 1
        all.downloadStateProvider() shouldBe Download.State.DOWNLOADED
    }

    @Test
    fun `a chapter shows the download of a version that the filters left out`() {
        // Only the bookmarked version is listed, and the other one is downloaded
        val harbor = update(1, "Harbor")
        val versions = listOf(version(1, "60", "Harbor", bookmark = true), version(2, "60", "Vellum"))
        val bookmarkedOnly = updatesFilter(DISABLED, DISABLED, bookmarked = ENABLED_IS, DISABLED)
        val downloadedOnly = updatesFilter(DISABLED, DISABLED, DISABLED, downloaded = ENABLED_IS)
        val vellumDownloaded = { _: UpdatesWithRelations, versionId: Long ->
            if (versionId == 2L) Download.State.DOWNLOADED else Download.State.NOT_DOWNLOADED
        }

        val merged = listOf(harbor).mergeVersions(VersionCandidates(versions), bookmarkedOnly, vellumDownloaded)
        merged.single().downloadStateProvider() shouldBe Download.State.DOWNLOADED
        listOf(harbor).mergeVersions(VersionCandidates(versions), downloadedOnly, vellumDownloaded).size shouldBe 1
    }

    @Test
    fun `a chapter shows the download of another version in the queue`() {
        val harbor = update(1, "Harbor", downloadState = Download.State.DOWNLOADING)
        val vellum = update(2, "Vellum")
        val versions = listOf(version(1, "60", "Harbor"), version(2, "60", "Vellum", lastPageRead = 3))
        val unlistedQueued = { _: UpdatesWithRelations, _: Long -> Download.State.QUEUE }

        // The half read version leads, and the download to follow or cancel is the other one's
        val merged = listOf(harbor, vellum).mergeVersions(VersionCandidates(versions)).single()
        merged.update.chapterId shouldBe 2
        merged.downloadStateProvider() shouldBe Download.State.DOWNLOADING
        merged.downloadChapterId shouldBe 1

        val unlisted = listOf(vellum).mergeVersions(VersionCandidates(versions), downloadStateOf = unlistedQueued)
        unlisted.single().downloadStateProvider() shouldBe Download.State.QUEUE
        unlisted.single().downloadChapterId shouldBe 1
    }

    @Test
    fun `a chapter is unread again once every version is`() {
        val vellum = update(2, "Vellum")
        val read = listOf(version(1, "60", "Harbor", read = true), version(2, "60", "Vellum"))
        val unread = listOf(version(1, "60", "Harbor"), version(2, "60", "Vellum"))
        val unreadOnly = updatesFilter(unread = ENABLED_IS, DISABLED, DISABLED, DISABLED)

        listOf(vellum).mergeVersions(VersionCandidates(read), unreadOnly) shouldBe emptyList()
        listOf(vellum).mergeVersions(VersionCandidates(unread), unreadOnly).single().update.read shouldBe false
    }

    @Test
    fun `filters go by all versions of a chapter`() {
        val vellum = update(2, "Vellum")
        val started = listOf(version(1, "60", "Harbor", lastPageRead = 3), version(2, "60", "Vellum"))
        val bookmarked = listOf(version(1, "60", "Harbor", bookmark = true), version(2, "60", "Vellum"))
        val startedOnly = updatesFilter(DISABLED, started = ENABLED_IS, DISABLED, DISABLED)
        val notStarted = updatesFilter(DISABLED, started = ENABLED_NOT, DISABLED, DISABLED)
        val notBookmarked = updatesFilter(DISABLED, DISABLED, bookmarked = ENABLED_NOT, DISABLED)

        listOf(vellum).mergeVersions(VersionCandidates(started), startedOnly).size shouldBe 1
        listOf(vellum).mergeVersions(VersionCandidates(started), notStarted) shouldBe emptyList()
        listOf(vellum).mergeVersions(VersionCandidates(bookmarked), notBookmarked) shouldBe emptyList()
    }

    private fun version(
        id: Long,
        number: String,
        scanlator: String,
        order: Long = id,
        read: Boolean = false,
        bookmark: Boolean = false,
        lastPageRead: Long = 0,
    ) =
        ChapterVersion(
            mangaId = 1,
            key = VersionKey(
                number = number.toDouble(),
                volume = null,
                language = null,
                scanlators = listOf(scanlator),
                sourceOrder = order,
                id = id,
            ),
            read = read,
            bookmark = bookmark,
            lastPageRead = lastPageRead,
            fetchedAt = today,
        )

    private fun update(
        id: Long,
        scanlator: String,
        dateFetch: Instant = today,
        downloaded: Boolean = false,
        lastPageRead: Int = 0,
        downloadState: Download.State = if (downloaded) Download.State.DOWNLOADED else Download.State.NOT_DOWNLOADED,
    ) =
        UpdatesItem(
            update = UpdatesWithRelations(
                mangaId = 1,
                mangaTitle = "Winter Example",
                chapterId = id,
                chapterName = "Chapter $id",
                scanlator = scanlator,
                chapterUrl = "",
                read = false,
                bookmark = false,
                lastPageRead = lastPageRead,
                sourceId = 0,
                dateFetch = dateFetch,
                coverData = MangaCover(1, 0, true, null, null),
            ),
            downloadStateProvider = { downloadState },
            downloadProgressProvider = { 0 },
        )
}
