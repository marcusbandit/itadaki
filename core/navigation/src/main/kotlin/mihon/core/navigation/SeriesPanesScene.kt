package mihon.core.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import mihon.presentation.core.util.isTabletUi
import soup.compose.material.motion.animation.materialFadeThroughIn
import soup.compose.material.motion.animation.materialFadeThroughOut
import soup.compose.material.motion.animation.materialSharedAxisX
import soup.compose.material.motion.animation.rememberSlideDistance

/**
 * The list beside a series page. [isSplit] is false while there is none and the list has the whole width, and
 * [isSeriesOpen] while there's only the resting one, which going back doesn't close.
 */
@Immutable
data class ListPane(val shownMangaId: Long?, val isSeriesOpen: Boolean, val isSplit: Boolean)

/** Set for a list with its series pages beside it, null for a screen of its own. */
val LocalListPane = compositionLocalOf<ListPane?> { null }

/** The series page beside [listRoute]. [isResting] when nothing opened it, so there's nothing to go back to. */
@Immutable
data class SeriesPane(val listRoute: NavKey, val isResting: Boolean, val isNarrow: Boolean)

/** Set for a series page beside a list, null for a screen of its own. */
val LocalSeriesPane = compositionLocalOf<SeriesPane?> { null }

/** The most a list takes, so that on a tablet the rest goes to the series page. */
private val MaxListWidth = 450.dp

/** From here a series page has room for its chapters beside its details. */
private val WideSeriesWidth = 720.dp

private data class Pane(val entry: NavEntry<NavKey>, val depth: Int)

/** Shows a list and the page of a series side by side, one on each side of an unfolded phone's hinge. */
data class SeriesPanesScene(
    override val previousEntries: List<NavEntry<NavKey>>,
    private val listEntry: NavEntry<NavKey>,
    private val listDepth: Int,
    private val seriesEntry: NavEntry<NavKey>?,
    private val seriesDepth: Int,
    private val coveredMangaId: Long?,
    private val isSplit: Boolean,
    private val navigator: Navigator,
) : Scene<NavKey> {
    // One scene whatever the panes show, so each changes by itself
    override val key: Any = SeriesPanesScene::class
    override val entries: List<NavEntry<NavKey>> = listOfNotNull(listEntry, seriesEntry)

    override val content: @Composable () -> Unit = {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val splitListWidth = (maxWidth / 2).coerceAtMost(MaxListWidth)
            val seriesWidth = maxWidth - splitListWidth
            val listWidth by animateDpAsState(
                targetValue = if (isSplit) splitListWidth else maxWidth,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "listWidth",
            )
            Box(
                modifier = Modifier
                    .width(listWidth)
                    .fillMaxHeight()
                    .clipToBounds(),
            ) {
                ListPaneContent()
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(listWidth.roundToPx(), 0) }
                    .width(seriesWidth)
                    .fillMaxHeight()
                    .clipToBounds(),
            ) {
                SeriesPaneContent(isNarrow = seriesWidth < WideSeriesWidth)
            }
        }
    }

    @Composable
    private fun ListPaneContent() {
        val shownMangaId = seriesEntry?.metadata?.get(SeriesKey)?.mangaId
        val isSeriesOpen = seriesEntry != null && seriesEntry.metadata[RestingKey] != true
        val listPane = remember(shownMangaId, isSeriesOpen, isSplit) { ListPane(shownMangaId, isSeriesOpen, isSplit) }
        PaneContent(Pane(listEntry, listDepth)) { entry ->
            val listRoute = entry.metadata[ListKey]!!
            val listNavigator = remember(navigator, listRoute, shownMangaId, coveredMangaId) {
                ListPaneNavigator(navigator, listRoute, shownMangaId, coveredMangaId)
            }
            CompositionLocalProvider(
                LocalListPane provides listPane,
                LocalNavigator provides listNavigator,
            ) {
                entry.Content()
            }
        }
    }

    @Composable
    private fun SeriesPaneContent(isNarrow: Boolean) {
        val listRoute = listEntry.metadata[ListKey]!!
        PaneContent(seriesEntry?.let { Pane(it, seriesDepth) }) { entry ->
            val isResting = entry.metadata[RestingKey] == true
            val seriesPane = remember(listRoute, isResting, isNarrow) { SeriesPane(listRoute, isResting, isNarrow) }
            CompositionLocalProvider(LocalSeriesPane provides seriesPane) { entry.Content() }
        }
    }

    object ListKey : NavMetadataKey<NavKey>

    object SeriesKey : NavMetadataKey<MangaRoute>

    object RestingKey : NavMetadataKey<Boolean>

    companion object {
        /** Marks [route] as a list that series pages open beside. */
        fun list(route: NavKey) = metadata { put(ListKey, route) }

        fun series(route: MangaRoute) = metadata { put(SeriesKey, route) }

        fun resting() = metadata { put(RestingKey, true) }
    }
}

@Composable
private fun PaneContent(pane: Pane?, content: @Composable (NavEntry<NavKey>) -> Unit) {
    val slideDistance = rememberSlideDistance()
    AnimatedContent(
        targetState = pane,
        modifier = Modifier.fillMaxSize(),
        contentKey = { it?.entry?.contentKey },
        transitionSpec = { paneTransition(slideDistance) },
        label = "pane",
    ) { shown ->
        // Lets the entries know when they leave the pane, as the scene around it stays
        val scope: AnimatedContentScope = this
        CompositionLocalProvider(LocalNavAnimatedContentScope provides scope) {
            if (shown != null) content(shown.entry)
        }
    }
}

private fun AnimatedContentTransitionScope<Pane?>.paneTransition(slideDistance: Int): ContentTransform {
    val from = initialState?.depth
    val to = targetState?.depth
    val transform = if (from == null || to == null || from == to) {
        materialFadeThroughIn() togetherWith materialFadeThroughOut()
    } else {
        materialSharedAxisX(forward = to > from, slideDistance = slideDistance)
    }
    return transform using null
}

/** [isRestingKnown] is false until it's known which series, if any, the right half starts on. */
@Composable
fun rememberSeriesPanesSceneStrategy(navigator: Navigator, isRestingKnown: Boolean): SeriesPanesSceneStrategy {
    val isTabletUi = isTabletUi()
    return remember(isTabletUi, navigator, isRestingKnown) {
        SeriesPanesSceneStrategy(isTabletUi, navigator, isRestingKnown)
    }
}

class SeriesPanesSceneStrategy(
    private val isTabletUi: Boolean,
    private val navigator: Navigator,
    private val isRestingKnown: Boolean,
) : SceneStrategy<NavKey> {

    override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey>? {
        if (!isTabletUi) return null

        // A page over anything else, such as the migration list, has the screen to itself
        val listIndex = entries.indexOfLast { it.metadata[SeriesPanesScene.SeriesKey] == null }
        val listEntry = entries.getOrNull(listIndex)
            ?.takeIf { it.metadata[SeriesPanesScene.ListKey] != null }
            ?: return null

        // A list opened from another one keeps the series that was beside that
        val seriesIndex = entries.indexOfLast { it.metadata[SeriesPanesScene.SeriesKey] != null }
        val seriesEntry = entries.getOrNull(seriesIndex)
        // What going back from every series opened from this list leads to
        val coveredEntry = entries.filterIndexed { index, entry ->
            entry.metadata[SeriesPanesScene.SeriesKey] != null &&
                (index < listIndex || entry.metadata[SeriesPanesScene.RestingKey] == true)
        }.lastOrNull()
        val isRestingOnTop = entries.last().metadata[SeriesPanesScene.RestingKey] == true

        return SeriesPanesScene(
            // The resting series isn't a step to go back from
            previousEntries = entries.dropLast(if (isRestingOnTop) 2 else 1),
            listEntry = listEntry,
            listDepth = listIndex,
            seriesEntry = seriesEntry,
            seriesDepth = seriesIndex,
            coveredMangaId = coveredEntry?.metadata?.get(SeriesPanesScene.SeriesKey)?.mangaId,
            isSplit = seriesEntry != null || !isRestingKnown,
            navigator = navigator,
        )
    }
}

/** Opens a series in place of the one beside [listRoute], rather than on top of it. */
private class ListPaneNavigator(
    navigator: Navigator,
    private val listRoute: NavKey,
    private val shownMangaId: Long?,
    private val coveredMangaId: Long?,
) : Navigator(navigator.backStack) {

    override fun push(route: NavKey) {
        if (route is MangaRoute) {
            if (route.mangaId == shownMangaId) return
            popTo { it == listRoute }
            // It's beside the list again by now, and on top of itself going back would seem to do nothing
            if (route.mangaId == coveredMangaId) return
        }
        super.push(route)
    }
}
