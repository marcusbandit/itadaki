package mihon.bandit.series

import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.manga.ChapterList
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

class ChapterGroupsTest {

    @Test
    fun `a chapter downloaded in one version shows that version under the downloaded filter`() {
        val harbor = item(1, "Harbor", Download.State.NOT_DOWNLOADED, lastPageRead = 3)
        val vellum = item(2, "Vellum", Download.State.DOWNLOADED)

        listOf(harbor, vellum).groupedByChapter().single().id shouldBe 1L
        listOf(harbor, vellum).groupedByChapter { it.downloaded }.single().id shouldBe 2L
        listOf(harbor, vellum).groupedByChapter { !it.downloaded } shouldBe emptyList()
    }

    private fun item(id: Long, scanlator: String, state: Download.State, lastPageRead: Int = 0) = ChapterList.Item(
        chapter = Chapter.create().copy(
            id = id,
            number = "5",
            scanlators = listOf(scanlator),
            sourceOrder = id,
            lastPageRead = lastPageRead,
        ),
        downloadState = state,
    )
}
