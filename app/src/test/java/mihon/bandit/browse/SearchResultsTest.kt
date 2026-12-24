package mihon.bandit.browse

import eu.kanade.tachiyomi.ui.browse.source.globalsearch.SearchItemResult
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.Manga

class SearchResultsTest {

    private val found = SearchItemResult.Success(listOf(Manga.create()))
    private val none = SearchItemResult.Success(emptyList())
    private val failed = SearchItemResult.Error(Exception())

    @Test
    fun `puts sources with titles first, then searching ones, then failed ones`() {
        val (shown, _) = arrangeSearchResults(
            linkedMapOf(
                "Alpha" to failed,
                "Bravo" to SearchItemResult.Loading,
                "Charlie" to found,
                "Delta" to SearchItemResult.Loading,
                "Echo" to found,
            ),
        )

        shown.map { it.first } shouldBe listOf("Charlie", "Echo", "Bravo", "Delta", "Alpha")
    }

    @Test
    fun `keeps sources without titles apart, in their order`() {
        val (shown, empty) = arrangeSearchResults(
            linkedMapOf("Alpha" to none, "Bravo" to found, "Charlie" to none),
        )

        shown.map { it.first } shouldBe listOf("Bravo")
        empty shouldBe listOf("Alpha", "Charlie")
    }
}
