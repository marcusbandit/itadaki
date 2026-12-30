package mihon.bandit.library

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastMap
import androidx.compose.ui.util.fastMaxOfOrDefault
import androidx.compose.ui.util.lerp
import eu.kanade.presentation.category.visualName
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import tachiyomi.domain.category.model.Category
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.roundToInt

/**
 * The library's tabs: a chip per reading status and manual category, and buttons for the subsections of the current
 * status, such as Caught up and Behind under Reading. Pages stay one flat list, so swiping walks through every
 * subsection in turn. Everything that changes with the page follows [TabStripState.share], so a swipe carries the tabs
 * along instead of switching them halfway.
 */
@Composable
internal fun ReadingSectionTabs(
    categories: List<Category>,
    pagerState: PagerState,
    getItemCountForCategory: (Category) -> Int?,
) {
    val groups = remember(categories) { groupPages(categories) }
    val state = rememberTabStripState(pagerState)
    val counts = categories.map(getItemCountForCategory)

    BoxWithConstraints {
        val hasInlineSubsections = maxWidth >= InlineSubsectionsWidth
        Column {
            TabStrip(state, groups) {
                groups.forEach { group ->
                    SectionChips(
                        state = state,
                        group = group,
                        categories = categories,
                        counts = counts,
                        hasInlineSubsections = hasInlineSubsections,
                    )
                }
            }
            if (!hasInlineSubsections) {
                SubsectionButtons(state, groups.filter { it.pages.size > 1 }, categories, counts)
            }
        }
    }
}

/** The tabs in one row, which a chip's touch target fills. */
internal val SectionTabsHeight = 48.dp

private val InlineSubsectionsWidth = 640.dp
private val StripPadding = 16.dp
private val ChipSpacing = 8.dp
private val ChipMaxLabelWidth = 240.dp
private val ConnectedCorner = 4.dp
private val SubsectionRowSpacing = 8.dp

/** Lays the [groups]' chips out in a row that scrolls along with the current page. */
@Composable
private fun TabStrip(state: TabStripState, groups: List<PageGroup>, content: @Composable () -> Unit) {
    val scrollableState = rememberScrollableState(state::dragBy)
    Layout(
        content = content,
        modifier = Modifier
            .clipToBounds()
            .scrollable(
                state = scrollableState,
                orientation = Orientation.Horizontal,
                reverseDirection = ScrollableDefaults.reverseDirection(
                    layoutDirection = LocalLayoutDirection.current,
                    orientation = Orientation.Horizontal,
                    reverseScrolling = false,
                ),
            )
            .semantics {
                horizontalScrollAxisRange = ScrollAxisRange(value = { state.offset }, maxValue = { state.maxOffset })
                scrollBy { x, _ -> state.dragBy(x) != 0f }
            }
            .selectableGroup(),
    ) { measurables, constraints ->
        val placeables = measurables.fastMap { it.measure(Constraints(maxHeight = constraints.maxHeight)) }
        val viewport = constraints.maxWidth
        val starts = IntArray(placeables.size)
        var end = StripPadding.roundToPx()
        placeables.forEachIndexed { index, placeable ->
            starts[index] = end
            end += placeable.width + ChipSpacing.roundToPx()
        }
        val contentWidth = end - ChipSpacing.roundToPx() + StripPadding.roundToPx()

        var followed = 0f
        groups.forEachIndexed { index, group ->
            // Leaves the end of the chip before it in view, so it's clear there is one
            val atStart = starts[index] - viewport / 6f
            val withEndInView = starts[index] + placeables[index].width + StripPadding.toPx() - viewport
            val firstShare = state.share(group.pages.first())
            followed += firstShare * atStart
            followed += (state.share(group.pages) - firstShare) * maxOf(atStart, withEndInView)
        }
        state.follow(followed, max = (contentWidth - viewport).coerceAtLeast(0).toFloat())

        layout(viewport, placeables.fastMaxOfOrDefault(0) { it.height }) {
            val offset = state.offset.roundToInt()
            placeables.forEachIndexed { index, placeable -> placeable.placeRelative(starts[index] - offset, 0) }
        }
    }
}

/** The chip of [group], and those of its subsections connected to it while it's open. */
@Composable
private fun SectionChips(
    state: TabStripState,
    group: PageGroup,
    categories: List<Category>,
    counts: List<Int?>,
    hasInlineSubsections: Boolean,
) {
    val firstPage = group.pages.first()
    val firstName = categories[firstPage].visualName
    val name = group.status?.let { stringResource(it.label) } ?: firstName
    val isExpandable = hasInlineSubsections && group.pages.size > 1
    // On hold has a subsection of the same name, so while open its chip stands for that one
    val standsForFirst = isExpandable && name == firstName
    val groupCounts = group.pages.map { counts[it] }
    val total = if (groupCounts.any { it == null }) null else groupCounts.sumOf { it ?: 0 }
    val openShare = { if (isExpandable) state.share(group.pages) else 0f }

    Row {
        StripChip(
            isSelected = if (standsForFirst) state.selectedPage == firstPage else state.selectedPage in group.pages,
            selection = { if (standsForFirst) state.share(firstPage) else state.share(group.pages) },
            colors = if (standsForFirst) TabColors.subsection() else TabColors.section(),
            onClick = { state.open(firstPage) },
            endConnection = openShare,
        ) { contentColor ->
            Blend(
                share = { if (standsForFirst) 0f else state.share(group.pages) },
                from = { Spacer(Modifier.width(16.dp)) },
                to = {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .size(FilterChipDefaults.IconSize),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                },
            )
            TabLabel(name, contentColor, Modifier.widthIn(max = ChipMaxLabelWidth))
            if (standsForFirst && total != groupCounts.first()) {
                Blend(
                    share = openShare,
                    from = { TabCount(total, contentColor) },
                    to = { TabCount(groupCounts.first(), contentColor) },
                )
            } else {
                TabCount(total, contentColor)
            }
            Spacer(Modifier.width(16.dp))
        }
        if (isExpandable) {
            Row(modifier = Modifier.revealWidth(openShare)) {
                val pages = if (standsForFirst) group.pages.drop(1) else group.pages
                pages.forEach { page ->
                    StripChip(
                        isSelected = state.selectedPage == page,
                        selection = { state.share(page) },
                        colors = TabColors.subsection(),
                        onClick = { state.open(page) },
                        modifier = Modifier.padding(start = ButtonGroupDefaults.ConnectedSpaceBetween),
                        startConnection = { 1f },
                        endConnection = { if (page == pages.last()) 0f else 1f },
                    ) { contentColor ->
                        Spacer(Modifier.width(16.dp))
                        TabLabel(categories[page].visualName, contentColor, Modifier.widthIn(max = ChipMaxLabelWidth))
                        TabCount(counts[page], contentColor)
                        Spacer(Modifier.width(16.dp))
                    }
                }
            }
        }
    }
}

/** A row of buttons for the subsections of the current one of [groups], as tall as it is open. */
@Composable
private fun SubsectionButtons(
    state: TabStripState,
    groups: List<PageGroup>,
    categories: List<Category>,
    counts: List<Int?>,
) {
    Layout(
        content = {
            groups.forEach { group ->
                Row(
                    modifier = Modifier
                        .padding(start = StripPadding, end = StripPadding, bottom = SubsectionRowSpacing)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    group.pages.forEach { page ->
                        StripChip(
                            isSelected = state.selectedPage == page,
                            selection = { state.share(page) },
                            colors = TabColors.subsection(),
                            onClick = { state.open(page) },
                            modifier = Modifier.weight(1f),
                            height = ButtonDefaults.MinHeight,
                            startConnection = { if (page == group.pages.first()) 0f else 1f },
                            endConnection = { if (page == group.pages.last()) 0f else 1f },
                            isRound = true,
                        ) { contentColor ->
                            TabLabel(
                                text = categories[page].visualName,
                                color = contentColor,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .weight(1f, fill = false),
                            )
                            TabCount(counts[page], contentColor)
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                }
            }
        },
        modifier = Modifier.clipToBounds(),
    ) { measurables, constraints ->
        val placeables = measurables.fastMap { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val shares = groups.fastMap { state.share(it.pages) }
        val height = placeables.fastMaxOfOrDefault(0) { it.height }
        layout(constraints.maxWidth, (height * shares.sum().coerceAtMost(1f)).roundToInt()) {
            placeables.forEachIndexed { index, placeable ->
                if (shares[index] > 0f) placeable.placeRelativeWithLayer(0, 0) { alpha = shares[index] }
            }
        }
    }
}

private class TabColors(val container: Color, val content: Color, val selected: Color, val onSelected: Color) {
    companion object {
        @Composable
        fun section() = with(MaterialTheme.colorScheme) {
            TabColors(surfaceContainerHigh, onSurface, primaryContainer, onPrimaryContainer)
        }

        /** Stands out from the selected tab it belongs to. */
        @Composable
        fun subsection() = with(MaterialTheme.colorScheme) {
            TabColors(surfaceContainerHigh, onSurface, primary, onPrimary)
        }
    }
}

/**
 * A chip that takes on its selected look as far as [selection] says, from 0 to 1. Its ends have the small corners of a
 * connected chip as far as [startConnection] and [endConnection] say, and an [isRound] one rounds off when selected.
 */
@Composable
private fun StripChip(
    isSelected: Boolean,
    selection: () -> Float,
    colors: TabColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = FilterChipDefaults.Height,
    startConnection: () -> Float = { 0f },
    endConnection: () -> Float = { 0f },
    isRound: Boolean = false,
    content: @Composable RowScope.(contentColor: () -> Color) -> Unit,
) {
    val looseCorner = MaterialTheme.shapes.medium.topStart
    val contentColor = { lerp(colors.content, colors.onSelected, selection()) }
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(height)
            .graphicsLayer {
                val round = size.minDimension / 2
                val loose = if (isRound) round else looseCorner.toPx(size, this)
                fun corner(connection: Float): Float {
                    val resting = lerp(loose, ConnectedCorner.toPx(), connection)
                    return if (isRound) lerp(resting, round, selection()) else resting
                }
                val start = corner(startConnection())
                val end = corner(endConnection())
                shape = RoundedCornerShape(topStart = start, topEnd = end, bottomEnd = end, bottomStart = start)
                clip = true
            }
            .drawBehind { drawRect(lerp(colors.container, colors.selected, selection())) }
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content(contentColor)
    }
}

@Composable
private fun TabLabel(text: String, color: () -> Color, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelLarge,
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        color = color,
    )
}

@Composable
private fun TabCount(count: Int?, color: () -> Color) {
    if (count == null) return
    BasicText(
        text = "$count",
        modifier = Modifier.padding(start = 6.dp),
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        color = { color().copy(alpha = SECONDARY_ALPHA) },
    )
}

/** Fades from one content to another and between their widths as [share] goes from 0 to 1. */
@Composable
private fun Blend(share: () -> Float, from: @Composable () -> Unit, to: @Composable () -> Unit) {
    Layout(contents = listOf(from, to), modifier = Modifier.clipToBounds()) { measurables, constraints ->
        val (fromPlaceables, toPlaceables) = measurables.fastMap { slot ->
            slot.fastMap { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        }
        val toShare = share()
        val fromWidth = fromPlaceables.fastMaxOfOrDefault(0) { it.width }
        val toWidth = toPlaceables.fastMaxOfOrDefault(0) { it.width }
        val height = (fromPlaceables + toPlaceables).fastMaxOfOrDefault(0) { it.height }
        layout(lerp(fromWidth, toWidth, toShare), height) {
            if (toShare < 1f) {
                fromPlaceables.fastForEach {
                    it.placeRelativeWithLayer(0, (height - it.height) / 2) {
                        alpha =
                            1 - toShare
                    }
                }
            }
            if (toShare > 0f) {
                toPlaceables.fastForEach { it.placeRelativeWithLayer(0, (height - it.height) / 2) { alpha = toShare } }
            }
        }
    }
}

/** Shows as much of the content's width as [share] says, from 0 to 1. */
private fun Modifier.revealWidth(share: () -> Float): Modifier {
    return clipToBounds().layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
        val shown = share()
        layout((placeable.width * shown).roundToInt(), placeable.height) {
            if (shown > 0f) placeable.placeRelativeWithLayer(0, 0) { alpha = shown }
        }
    }
}

/** Pages that share a top tab: the subsections of one reading status, or a single manual category. */
private data class PageGroup(val status: ReadingStatus?, val pages: List<Int>)

private fun groupPages(categories: List<Category>): List<PageGroup> {
    val groups = mutableListOf<PageGroup>()
    categories.forEachIndexed { page, category ->
        val status = ReadingSection.fromCategoryId(category.id)?.status
        val last = groups.lastOrNull()
        if (status != null && last?.status == status) {
            groups[groups.lastIndex] = last.copy(pages = last.pages + page)
        } else {
            groups += PageGroup(status, listOf(page))
        }
    }
    return groups
}
