package mihon.bandit.updates

import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.updates.UpdatesItem
import io.kotest.matchers.shouldBe
import mihon.bandit.chapter.ChapterVersion
import mihon.bandit.chapter.VersionCandidates
import mihon.bandit.chapter.VersionKey
import org.junit.jupiter.api.Test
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

    private fun version(id: Long, number: String, scanlator: String, order: Long = id, read: Boolean = false) =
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
            bookmark = false,
            lastPageRead = 0,
        )

    private fun update(id: Long, scanlator: String, dateFetch: Instant = today, downloaded: Boolean = false) =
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
                lastPageRead = 0,
                sourceId = 0,
                dateFetch = dateFetch,
                coverData = MangaCover(1, 0, true, null, null),
            ),
            downloadStateProvider = {
                if (downloaded) Download.State.DOWNLOADED else Download.State.NOT_DOWNLOADED
            },
            downloadProgressProvider = { 0 },
        )
}
