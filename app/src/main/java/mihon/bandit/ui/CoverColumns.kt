package mihon.bandit.ui

import android.content.res.Configuration
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import mihon.core.navigation.LocalListPane

/** The orientation whose number of columns fits, which beside a series page is a phone's upright one. */
@Composable
@ReadOnlyComposable
internal fun columnsOrientation(): Int {
    val isSplit = LocalListPane.current?.isSplit == true
    return if (isSplit) Configuration.ORIENTATION_PORTRAIT else LocalConfiguration.current.orientation
}

/** As many [columns] as set, or as many as fit when 0. */
@Composable
@ReadOnlyComposable
internal fun coverColumns(columns: Int): GridCells {
    val isSplit = LocalListPane.current?.isSplit == true
    return when {
        columns > 0 -> GridCells.Fixed(columns)
        isSplit -> GridCells.Adaptive(100.dp)
        else -> GridCells.Adaptive(128.dp)
    }
}
