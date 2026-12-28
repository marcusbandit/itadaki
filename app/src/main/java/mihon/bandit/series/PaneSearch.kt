package mihon.bandit.series

import androidx.navigation3.runtime.result.ResultEventBus
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSearchEvent
import eu.kanade.tachiyomi.ui.home.TabEvent
import mihon.core.navigation.BrowseSourceRoute
import mihon.core.navigation.HomeRoute
import mihon.core.navigation.Navigator
import mihon.core.navigation.SeriesPane

/** Searches the list beside the series page, which stays, or the library when that list isn't of the same [source]. */
internal fun SeriesPane.searchList(
    navigator: Navigator,
    resultEventBus: ResultEventBus,
    query: String,
    source: Source,
    isGenre: Boolean,
) {
    val list = listRoute
    if (list is BrowseSourceRoute && list.sourceId == source.id) {
        resultEventBus.sendResult(BrowseSearchEvent(query, genre = isGenre))
        return
    }
    if (list != HomeRoute) navigator.popToRoot()
    resultEventBus.sendResult<TabEvent>(TabEvent.Library(query = query))
}
