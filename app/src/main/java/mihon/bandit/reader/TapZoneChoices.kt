package mihon.bandit.reader

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.NavigationMode
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.TappingInvertMode
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.viewer.NavigationSettings
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.LNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.RightAndLeftNavigation
import tachiyomi.i18n.MR
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource as rStringResource
import tachiyomi.presentation.core.i18n.stringResource as mrStringResource

/**
 * The tap zones as drawings of the screen with their zones and arrows, as [invertMode] turns them in [readingMode].
 * Default isn't offered: it shows as the zones it stands for in this reading mode.
 */
@Composable
fun TapZoneChoices(
    selected: NavigationMode,
    invertMode: TappingInvertMode,
    readingMode: ReadingMode,
    onSelect: (NavigationMode) -> Unit,
) {
    val resolved = resolveTapZones(selected, readingMode)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TapZoneModes.forEach { mode ->
            val label = when (mode) {
                NavigationMode.RIGHT_AND_LEFT -> rStringResource(R.string.bandit_reader_tap_sides)
                NavigationMode.L_SHAPED -> mrStringResource(MR.strings.l_nav)
                NavigationMode.KINDLISH -> rStringResource(R.string.bandit_reader_tap_kindle)
                NavigationMode.EDGE -> mrStringResource(MR.strings.edge_nav)
                else -> mrStringResource(MR.strings.off)
            }
            val isSelected = mode == resolved
            Choice(
                label = label,
                selected = isSelected,
                // Picking what Default already gives would tie the other viewers sharing it to this one
                onClick = { if (!isSelected) onSelect(mode) },
            ) { interactionSource ->
                TapZoneDrawing(
                    navigation = remember(mode, invertMode, readingMode) {
                        navigationOf(mode, invertMode, readingMode)
                    },
                    readingMode = readingMode,
                    selected = isSelected,
                    interactionSource = interactionSource,
                )
            }
        }
    }
}

/** What [mode] stands for in [readingMode], with Default resolved as the viewers resolve it. */
fun resolveTapZones(mode: NavigationMode, readingMode: ReadingMode): NavigationMode {
    if (mode != NavigationMode.DEFAULT) return mode
    return if (readingMode.direction == ReadingMode.Direction.Vertical) {
        NavigationMode.L_SHAPED
    } else {
        NavigationMode.RIGHT_AND_LEFT
    }
}

private fun navigationOf(
    mode: NavigationMode,
    invertMode: TappingInvertMode,
    readingMode: ReadingMode,
): ViewerNavigation {
    val default: (TappingInvertMode, Boolean) -> ViewerNavigation =
        if (readingMode.direction == ReadingMode.Direction.Vertical) ::LNavigation else ::RightAndLeftNavigation
    return NavigationSettings(mode, invertMode).navigator(readingMode == ReadingMode.RIGHT_TO_LEFT, default)
}

@Composable
private fun TapZoneDrawing(
    navigation: ViewerNavigation,
    readingMode: ReadingMode,
    selected: Boolean,
    interactionSource: MutableInteractionSource,
) {
    val zones = remember(navigation) { zonesOf(navigation) }
    val outline by animateColorAsState(if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent)
    val forward = MaterialTheme.colorScheme.primary
    val onForward = MaterialTheme.colorScheme.onPrimary
    val backward = MaterialTheme.colorScheme.tertiary
    val onBackward = MaterialTheme.colorScheme.onTertiary
    val menu = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        modifier = Modifier
            .widthIn(max = 56.dp)
            .fillMaxWidth()
            .aspectRatio(DRAWING_RATIO)
            .border(2.5.dp, outline, RoundedCornerShape(9.dp))
            .padding(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .indication(interactionSource, ripple())
            .alpha(if (selected) 1f else UNSELECTED_ALPHA),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gap = 1.6.dp.toPx()
            val corner = CornerRadius(2.5.dp.toPx())
            zones.forEach { zone ->
                val rect = Rect(
                    left = zone.rect.left * size.width + gap / 2,
                    top = zone.rect.top * size.height + gap / 2,
                    right = zone.rect.right * size.width - gap / 2,
                    bottom = zone.rect.bottom * size.height - gap / 2,
                )
                val (fill, arrow) = when (zone.action) {
                    ViewerNavigation.Action.FORWARD -> forward to onForward
                    ViewerNavigation.Action.BACKWARD -> backward to onBackward
                    ViewerNavigation.Action.MENU -> menu to null
                }
                drawRoundRect(fill, rect.topLeft, rect.size, corner)
                if (arrow != null) drawArrow(rect.center, arrowDirection(zone.action, readingMode), arrow)
            }
        }
    }
}

private fun DrawScope.drawArrow(center: Offset, direction: Offset, color: Color) {
    val reach = 3.4.dp.toPx()
    // A chevron pointing along direction, drawn around its middle
    val tip = center + direction * (reach / 2)
    val back = center - direction * (reach / 2)
    val side = Offset(-direction.y, direction.x) * reach
    val path = Path().apply {
        moveTo(back.x + side.x, back.y + side.y)
        lineTo(tip.x, tip.y)
        lineTo(back.x - side.x, back.y - side.y)
    }
    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun arrowDirection(action: ViewerNavigation.Action, readingMode: ReadingMode): Offset {
    val forward = when {
        readingMode.direction == ReadingMode.Direction.Vertical -> Offset(0f, 1f)
        readingMode == ReadingMode.RIGHT_TO_LEFT -> Offset(-1f, 0f)
        else -> Offset(1f, 0f)
    }
    return if (action == ViewerNavigation.Action.BACKWARD) -forward else forward
}

private class Zone(val rect: Rect, val action: ViewerNavigation.Action)

/**
 * The zones of [navigation] on a 3 by 3 grid, with each connected stretch of the rest, which opens the menu, as one
 * more zone.
 */
private fun zonesOf(navigation: ViewerNavigation): List<Zone> {
    val regions = navigation.getRegions()
    val zones = regions.map { region ->
        Zone(region.rect.snappedToThirds(), navigation.actionOf(region.type))
    }
    val menuCells = buildSet {
        for (row in 0..2) {
            for (column in 0..2) {
                val center = Offset((column + 0.5f) / 3, (row + 0.5f) / 3)
                if (regions.none { center in it.rect }) add(column to row)
            }
        }
    }
    val menuZones = mutableListOf<Zone>()
    val unvisited = menuCells.toMutableSet()
    while (unvisited.isNotEmpty()) {
        val stretch = mutableListOf(unvisited.first())
        unvisited.remove(stretch.first())
        var index = 0
        while (index < stretch.size) {
            val (column, row) = stretch[index++]
            listOf(column - 1 to row, column + 1 to row, column to row - 1, column to row + 1)
                .filter { it in unvisited }
                .forEach {
                    unvisited.remove(it)
                    stretch.add(it)
                }
        }
        val bounds = Rect(
            left = stretch.minOf { it.first } / 3f,
            top = stretch.minOf { it.second } / 3f,
            right = (stretch.maxOf { it.first } + 1) / 3f,
            bottom = (stretch.maxOf { it.second } + 1) / 3f,
        )
        menuZones.add(Zone(bounds, ViewerNavigation.Action.MENU))
    }
    return menuZones + zones
}

/** The navigation classes give thirds as 0.33 and 0.66. */
private fun Rect.snappedToThirds() = Rect(
    left = (left * 3).roundToInt() / 3f,
    top = (top * 3).roundToInt() / 3f,
    right = (right * 3).roundToInt() / 3f,
    bottom = (bottom * 3).roundToInt() / 3f,
)

private val TapZoneModes = listOf(
    NavigationMode.RIGHT_AND_LEFT,
    NavigationMode.L_SHAPED,
    NavigationMode.KINDLISH,
    NavigationMode.EDGE,
    NavigationMode.DISABLED,
)

private const val DRAWING_RATIO = 48f / 78f
private const val UNSELECTED_ALPHA = 0.72f
