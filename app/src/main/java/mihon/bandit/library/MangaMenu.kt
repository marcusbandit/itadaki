package mihon.bandit.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import mihon.bandit.downloads.DeleteDownloads
import mihon.bandit.hidden.hideSelectionAction
import mihon.bandit.progress.ProvideTrackerProgress
import mihon.bandit.series.SeriesTheme
import mihon.bandit.ui.coverPreview
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import kotlin.time.Duration.Companion.seconds

/** Entries the fork adds to the end of the manga screen's overflow menu. */
val LocalMangaMenuActions = compositionLocalOf { emptyList<AppBar.AppBarAction>() }

/** Whether the manga on the manga screen is in Hiatus, which its status line then shows over the source's status. */
val LocalMangaOnHiatus = compositionLocalOf { false }

/** What the manga screen can show of its series while it loads. */
val LocalMangaPreview = compositionLocalOf<Manga?> { null }

/**
 * Gives the manga screen in [content] the fork's entries in its overflow and download menus, and tells it whether the
 * manga is in Hiatus and how far its tracker is, and what it can show while it loads. Its colours come from the cover.
 * The overflow entries only show while the manga is in the library.
 */
@Composable
fun MangaMenu(mangaId: Long, content: @Composable () -> Unit) {
    val viewModel = metroViewModel<MangaMenuViewModel>()
    val hiatusIds by viewModel.hiatusIds.collectAsStateWithLifecycle()
    val manga by remember(mangaId) { viewModel.manga(mangaId) }.collectAsStateWithLifecycle(initialValue = null)
    // Only for a page a cover just opened. One back from a killed process waits for its series like upstream, or the
    // short preview would cut off the scroll position it brings back.
    val preview = coverPreview(mangaId)?.let { tapped -> manga ?: tapped }
    val hideAction = hideSelectionAction(setOf(mangaId))
    val hiatusAction = hiatusSelectionAction(setOf(mangaId), hiatusIds) { onHiatus ->
        viewModel.markHiatus(mangaId, onHiatus)
    }
    val actions = if (manga?.favorite == true) listOfNotNull(hiatusAction, hideAction) else emptyList()
    CompositionLocalProvider(
        LocalMangaMenuActions provides actions,
        LocalMangaOnHiatus provides (mangaId in hiatusIds),
        LocalMangaPreview provides preview,
    ) {
        DeleteDownloads(mangaId) {
            ProvideTrackerProgress(mangaId) {
                SeriesTheme(mangaId, (preview ?: manga)?.asMangaCover(), content)
            }
        }
    }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class MangaMenuViewModel(
    private val getManga: GetManga,
    private val readingSections: ReadingSections,
) : ViewModel() {

    val hiatusIds: StateFlow<Set</* Manga */ Long>> = readingSections.subscribeHiatusIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds), emptySet())

    fun manga(mangaId: Long): Flow<Manga> = getManga.subscribe(mangaId)

    fun markHiatus(mangaId: Long, onHiatus: Boolean) {
        readingSections.markHiatus(listOf(mangaId), onHiatus)
    }
}
