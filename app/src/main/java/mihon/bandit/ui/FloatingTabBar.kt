package mihon.bandit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import tachiyomi.presentation.core.components.material.LocalFloatingBarInsets
import kotlin.math.roundToInt

private val BarHeight = 64.dp
private val BarMargin = 12.dp
private val TabSpacing = 2.dp
private val BarInsets = WindowInsets(bottom = BarHeight + BarMargin + BarMargin)

/** Lays [bar] over the bottom of [content], whose scaffolds keep room for it even while it isn't visible. */
@Composable
internal fun FloatingTabBarLayout(
    hasBar: Boolean,
    isBarVisible: Boolean,
    bar: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Box {
        CompositionLocalProvider(
            LocalFloatingBarInsets provides if (hasBar) BarInsets else WindowInsets(),
            content = content,
        )
        AnimatedVisibility(
            visible = isBarVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it },
            exit = slideOutVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it },
        ) {
            Surface(
                modifier = Modifier
                    // Takes the taps that just miss the bar, so they don't open what lies behind it
                    .pointerInput(Unit) {}
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    )
                    .padding(BarMargin)
                    .fillMaxWidth()
                    .height(BarHeight),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 6.dp,
            ) {
                TabRow(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .selectableGroup(),
                    content = bar,
                )
            }
        }
    }
}

/** Gives each tab its own width and an equal share of the room left. With too little, the widest gives way. */
@Composable
private fun TabRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val spacing = TabSpacing.roundToPx()
        val ownWidths = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val room = constraints.maxWidth - spacing * (measurables.size - 1) - ownWidths.sum()
        val widest = ownWidths.indexOf(ownWidths.max())
        val tabs = measurables.mapIndexed { index, measurable ->
            val extra = when {
                room >= 0 -> room / measurables.size
                index == widest -> room
                else -> 0
            }
            measurable.measure(constraints.copy(minHeight = 0).withFixedWidth(ownWidths[index] + extra))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            var x = 0
            tabs.forEach { tab ->
                tab.placeRelative(x, (constraints.maxHeight - tab.height) / 2)
                x += tab.width + spacing
            }
        }
    }
}

private fun Constraints.withFixedWidth(width: Int): Constraints {
    return copy(minWidth = width.coerceAtLeast(0), maxWidth = width.coerceAtLeast(0))
}

@Composable
internal fun FloatingTabBarItem(
    selected: Boolean,
    title: String,
    icon: Painter,
    badge: (@Composable () -> Unit)?,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val titleShare by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "tabTitle",
    )
    val hasTitle by remember { derivedStateOf { titleShare > 0f } }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = if (selected) contentColorFor(containerColor) else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .height(52.dp)
                .widthIn(min = 48.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BadgedBox(badge = { badge?.invoke() }) {
                Icon(painter = icon, contentDescription = title.takeIf { !selected })
            }
            if (hasTitle) {
                Text(
                    text = title,
                    modifier = Modifier
                        .shareOfWidth { titleShare }
                        .padding(start = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Shows the first [share] of the content's width. Row widths follow it, which AnimatedVisibility's don't. */
private fun Modifier.shareOfWidth(share: () -> Float): Modifier = clipToBounds().layout { measurable, constraints ->
    val shownShare = share().coerceIn(0f, 1f)
    // Cut short only once it stands still, so that no ellipsis comes and goes on the way
    val room = if (shownShare == 1f) constraints.maxWidth else Constraints.Infinity
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = room))
    val width = (placeable.width * shownShare).roundToInt().coerceAtMost(constraints.maxWidth)
    layout(width, placeable.height) { placeable.placeRelative(0, 0) }
}
