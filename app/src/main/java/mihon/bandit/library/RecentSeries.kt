package mihon.bandit.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.manga.components.MangaCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import mihon.bandit.hidden.HiddenExtensions
import mihon.bandit.ui.rememberCoverOpener
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.model.HistoryWithRelations
import kotlin.time.Duration.Companion.seconds

private val CoverSpacing = 10.dp
private val CoverShape = RoundedCornerShape(14.dp)

/** Height for each width of a cover. */
private const val COVER_RATIO = 3f / 2f

private const val MAX_COVERS = 5

/** The covers of the series read last, as many as there is room for. */
@Composable
internal fun RecentSeriesCovers() {
    val viewModel = metroViewModel<RecentSeriesViewModel>()
    val recent by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    BoxWithConstraints {
        val coverHeight = maxWidth * COVER_RATIO
        val room = ((maxHeight + CoverSpacing) / (coverHeight + CoverSpacing)).toInt()
        LazyColumn(
            userScrollEnabled = false,
            verticalArrangement = Arrangement.spacedBy(CoverSpacing),
        ) {
            items(recent.orEmpty().take(room.coerceIn(0, MAX_COVERS)), key = { it.mangaId }) { series ->
                val openCover = rememberCoverOpener(series.coverData, series.title)
                MangaCover.Book(
                    data = series.coverData,
                    modifier = Modifier
                        .animateItem()
                        .fillMaxWidth(),
                    contentDescription = series.title,
                    shape = CoverShape,
                    onClick = {
                        openCover()
                        navigator.push(MangaRoute(series.mangaId))
                    },
                )
            }
        }
    }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class RecentSeriesViewModel(
    getHistory: GetHistory,
    hiddenExtensions: HiddenExtensions,
) : ViewModel() {

    /** Null until loaded. */
    val state: StateFlow<List<HistoryWithRelations>?> = hiddenExtensions
        .concealHistory(getHistory.subscribe(query = ""))
        .map { history -> history.distinctBy { it.mangaId } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds), null)
}
