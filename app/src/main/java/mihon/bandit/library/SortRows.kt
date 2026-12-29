package mihon.bandit.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import tachiyomi.presentation.core.components.BaseSortItem as PlainBaseSortItem
import tachiyomi.presentation.core.components.SortItem as PlainSortItem

/** A row of the library's sort list, highlighted while it's the chosen one. */
@Composable
internal fun SortItem(label: String, sortDescending: Boolean?, onClick: () -> Unit) {
    Highlight(isShown = sortDescending != null) {
        PlainSortItem(label = label, sortDescending = sortDescending, onClick = onClick)
    }
}

@Composable
internal fun BaseSortItem(label: String, icon: ImageVector?, onClick: () -> Unit) {
    Highlight(isShown = icon != null) {
        PlainBaseSortItem(label = label, icon = icon, onClick = onClick)
    }
}

@Composable
private fun Highlight(isShown: Boolean, content: @Composable () -> Unit) {
    val color by animateColorAsState(
        targetValue = if (isShown) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
        label = "highlight",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val margin = 10.dp.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset(margin, 0f),
                    size = Size(size.width - margin * 2, size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            },
    ) {
        content()
    }
}
