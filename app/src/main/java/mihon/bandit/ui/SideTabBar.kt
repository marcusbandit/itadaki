package mihon.bandit.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val BarWidth = 64.dp
private val BarMargin = 10.dp
private val BarPadding = 6.dp

/** The tabs in the bottom corner, with [top] in the other one and [middle] between them, under the thumb. */
@Composable
internal fun SideTabBar(top: @Composable () -> Unit, middle: @Composable () -> Unit, tabs: @Composable () -> Unit) {
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Column(
        modifier = Modifier
            .windowInsetsPadding(insets.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .padding(start = BarMargin, top = BarMargin, bottom = BarMargin)
            .width(BarWidth)
            .fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(BarMargin),
    ) {
        AboveTabs(top = top, middle = middle, modifier = Modifier.weight(1f))
        Surface(
            shape = RoundedCornerShape(BarWidth / 2),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    // For windows too low for all tabs
                    .verticalScroll(rememberScrollState())
                    .padding(BarPadding)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                tabs()
            }
        }
    }
}

/** Centres [middle] in the room between [top] and the tabs, where it glides when the buttons in [top] change. */
@Composable
private fun AboveTabs(top: @Composable () -> Unit, middle: @Composable () -> Unit, modifier: Modifier = Modifier) {
    var measuredTopHeight by remember { mutableStateOf<Int?>(null) }
    val topHeight = measuredTopHeight?.let { height ->
        val animatedHeight by animateIntAsState(
            targetValue = height,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            label = "topHeight",
        )
        animatedHeight
    }
    Layout(
        contents = listOf(
            { Box(modifier = Modifier.onSizeChanged { if (it.height > 0) measuredTopHeight = it.height }) { top() } },
            middle,
        ),
        modifier = modifier,
    ) { (topMeasurables, middleMeasurables), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val topPlaceables = topMeasurables.map { it.measure(loose) }
        val roomStart = (topHeight ?: topPlaceables.maxOfOrNull { it.height } ?: 0) + BarMargin.roundToPx()
        val room = (constraints.maxHeight - roomStart).coerceAtLeast(SideButtonSize.roundToPx())
        val middlePlaceables = middleMeasurables.map { it.measure(loose.copy(maxHeight = room)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            topPlaceables.forEach { it.placeRelative(0, 0) }
            middlePlaceables.forEach { it.placeRelative(0, roomStart + (room - it.height) / 2) }
        }
    }
}

@Composable
internal fun SideTabBarItem(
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
        shape = RoundedCornerShape((BarWidth - BarPadding * 2) / 2),
        color = containerColor,
        contentColor = if (selected) contentColorFor(containerColor) else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Column(
            modifier = Modifier
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .width(BarWidth - BarPadding * 2)
                .padding(vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BadgedBox(badge = { badge?.invoke() }) {
                Icon(painter = icon, contentDescription = title.takeIf { !selected })
            }
            if (hasTitle) {
                Text(
                    text = title,
                    modifier = Modifier
                        .shareOfHeight { titleShare }
                        .padding(start = 4.dp, top = 4.dp, end = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Shows the top [share] of the content's height, which the column follows. */
private fun Modifier.shareOfHeight(share: () -> Float): Modifier = clipToBounds().layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val height = (placeable.height * share().coerceIn(0f, 1f)).roundToInt()
    layout(placeable.width, height) { placeable.placeRelative(0, 0) }
}
