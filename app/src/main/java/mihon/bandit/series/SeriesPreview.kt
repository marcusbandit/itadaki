package mihon.bandit.series

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import eu.kanade.tachiyomi.source.getNameForMangaInfo
import eu.kanade.tachiyomi.ui.manga.MangaViewModel
import mihon.app.di.appGraph
import mihon.bandit.library.LocalMangaPreview

/** A series page's state with only what's known of the series before it has loaded, or null while nothing is. */
@Composable
internal fun seriesPreviewState(isFromSource: Boolean): MangaViewModel.State.Success? {
    val manga = LocalMangaPreview.current
    val context = LocalContext.current
    return produceState<MangaViewModel.State.Success?>(initialValue = null, manga, isFromSource) {
        if (manga == null) return@produceState
        val source = context.appGraph.sourceManager.getOrStub(manga.source)
        value = MangaViewModel.State.Success(
            manga = manga,
            source = source,
            sourceName = source.getNameForMangaInfo(context.appGraph.sourcePreferences),
            isFromSource = isFromSource,
            chapters = emptyList(),
            availableScanlators = emptySet(),
            excludedScanlators = emptySet(),
        )
    }.value
}
