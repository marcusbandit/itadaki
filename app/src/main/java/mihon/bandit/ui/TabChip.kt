package mihon.bandit.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check

/**
 * A filled chip for picking a tab or a listing, as in the library's tabs. A selected chip shows a check unless it has
 * an [icon] of its own. An [isSubsection] chip stands out from the selected tab it belongs to by its colour instead.
 */
@Composable
internal fun TabChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isSubsection: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium,
) {
    val leadingIcon = icon ?: MaterialSymbols.Rounded.Check.takeIf { selected && !isSubsection }
    val selectedColor = with(MaterialTheme.colorScheme) { if (isSubsection) primary else primaryContainer }
    val onSelectedColor = with(MaterialTheme.colorScheme) { if (isSubsection) onPrimary else onPrimaryContainer }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        // The check widens the chip, which would push the chips after it aside in one jump
        modifier = modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()),
        leadingIcon = leadingIcon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            }
        },
        shape = shape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurface,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = selectedColor,
            selectedLabelColor = onSelectedColor,
            selectedLeadingIconColor = onSelectedColor,
        ),
        border = null,
    )
}
