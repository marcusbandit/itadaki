package mihon.bandit.library

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import mihon.core.navigation.LocalListPane
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.Navigator
import mihon.presentation.core.util.isTabletUi
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.model.HistoryWithRelations
import kotlin.time.Duration.Companion.seconds

private val CoverSpacing = 10.dp
private val CoverShape = RoundedCornerShape(14.dp)
private val RingShape = RoundedCornerShape(18.dp)
private val RingWidth = 2.dp
private val RingGap = 2.dp

/** Height for each width of a cover. */
private const val COVER_RATIO = 3f / 2f

private const val MAX_COVERS = 5

/** The covers of the series read last, as many as there is room for, with a ring around the one shown beside. */
@Composable
internal fun RecentSeriesCovers() {
    val viewModel = metroViewModel<RecentSeriesViewModel>()
    val recent by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val shownMangaId = LocalListPane.current?.shownMangaId
    BoxWithConstraints {
        val coverHeight = (maxWidth - (RingWidth + RingGap) * 2) * COVER_RATIO + (RingWidth + RingGap) * 2
        val room = ((maxHeight + CoverSpacing) / (coverHeight + CoverSpacing)).toInt()
        LazyColumn(
            userScrollEnabled = false,
            verticalArrangement = Arrangement.spacedBy(CoverSpacing),
        ) {
            items(recent.orEmpty().take(room.coerceIn(0, MAX_COVERS)), key = { it.mangaId }) { series ->
                val openCover = rememberCoverOpener(series.coverData, series.title)
                val ring = if (series.mangaId == shownMangaId) MaterialTheme.colorScheme.primary else Color.Transparent
                MangaCover.Book(
                    data = series.coverData,
                    modifier = Modifier
                        .animateItem()
                        .border(RingWidth, ring, RingShape)
                        .padding(RingWidth + RingGap)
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

/** What the right half of an unfolded phone starts on. [isKnown] is false until the history has loaded. */
internal data class RestingSeries(val route: MangaRoute?, val isKnown: Boolean)

/** The series read last, which stays the same while another one is open over it. */
@Composable
internal fun rememberRestingSeries(navigator: Navigator): RestingSeries {
    if (!isTabletUi()) return RestingSeries(route = null, isKnown = true)

    val viewModel = metroViewModel<RecentSeriesViewModel>()
    val recent by viewModel.state.collectAsStateWithLifecycle()
    var mangaId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isKnown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(recent) {
        val recentIds = recent?.map { it.mangaId } ?: return@LaunchedEffect
        // Going back from a series that was just read would otherwise lead to that same series
        val isCovered = navigator.routes.any { it is MangaRoute }
        // It may have been hidden since
        if (!isCovered || mangaId !in recentIds) mangaId = recentIds.firstOrNull()
        isKnown = true
    }
    return RestingSeries(route = mangaId?.let { MangaRoute(it) }, isKnown = isKnown)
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
