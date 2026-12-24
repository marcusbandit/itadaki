package eu.kanade.tachiyomi.ui.browse.source.globalsearch

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import java.io.IOException

class SearchRetryTest {

    /** The answers the source gives, one per request, in order. */
    private val answers = mutableListOf<CompletableDeferred<MangasPage>>()

    private val source = mockk<Source> {
        every { id } returns 1L
        every { name } returns "Example Source"
        every { getFilterList() } returns FilterList()
        coEvery { getSearchManga(any(), any(), any()) } coAnswers {
            val answer = synchronized(answers) { CompletableDeferred<MangasPage>().also(answers::add) }
            answer.await()
        }
    }

    private val preferences = SourcePreferences(InMemoryPreferenceStore())

    private val networkToLocalManga = mockk<NetworkToLocalManga>().also { interactor ->
        coEvery { interactor(any<List<Manga>>()) } answers { firstArg() }
    }

    private val viewModel by lazy {
        object : SearchViewModel(
            initialState = SearchViewModel.State(searchQuery = "moon"),
            sourcePreferences = preferences,
            sourceManager = mockk(),
            extensionManager = mockk(),
            networkToLocalManga = networkToLocalManga,
            getManga = mockk(),
            preferences = preferences,
        ) {
            override suspend fun getEnabledSources(): List<Source> = listOf(source)
        }
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a retry that fails late doesn't replace titles a newer search found`() = runTest {
        withContext(Dispatchers.Default) {
            viewModel.search()
            awaitRequests(1)
            answer(0).completeExceptionally(IOException())
            awaitResult<SearchItemResult.Error>()

            viewModel.retry(source)
            awaitRequests(2)
            viewModel.setSourceFilter(SourceFilter.All)
            awaitRequests(3)

            answer(2).complete(foundPage())
            awaitResult<SearchItemResult.Success>()
            answer(1).completeExceptionally(IOException())
            delay(200)

            viewModel.state.value.items.values.single().shouldBeInstanceOf<SearchItemResult.Success>()
        }
    }

    @Test
    fun `a retry shows the titles it finds`() = runTest {
        withContext(Dispatchers.Default) {
            viewModel.search()
            awaitRequests(1)
            answer(0).completeExceptionally(IOException())
            awaitResult<SearchItemResult.Error>()

            viewModel.retry(source)
            viewModel.state.value.items.values.single() shouldBe SearchItemResult.Loading
            awaitRequests(2)
            answer(1).complete(foundPage())

            awaitResult<SearchItemResult.Success>()
        }
    }

    private fun foundPage(): MangasPage {
        val manga = SManga.create().apply {
            url = "/example"
            title = "Example Title"
        }
        return MangasPage(listOf(manga), hasNextPage = false)
    }

    private fun answer(index: Int) = synchronized(answers) { answers[index] }

    private suspend fun awaitRequests(count: Int) {
        withTimeout(5_000) {
            while (synchronized(answers) { answers.size } < count) delay(10)
        }
    }

    private suspend inline fun <reified T : SearchItemResult> awaitResult() {
        withTimeout(5_000) {
            viewModel.state.first { it.items.values.singleOrNull() is T }
        }
    }
}
