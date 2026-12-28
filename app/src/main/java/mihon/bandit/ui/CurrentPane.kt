package mihon.bandit.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import mihon.core.navigation.LocalListPane
import mihon.core.navigation.LocalSeriesPane

/** The half of an unfolded phone this is on, or null on a page that has the whole screen. */
@Composable
@ReadOnlyComposable
internal fun currentPane(): Alignment.Horizontal? = when {
    LocalListPane.current?.isSplit == true -> Alignment.Start
    LocalSeriesPane.current != null -> Alignment.End
    else -> null
}
