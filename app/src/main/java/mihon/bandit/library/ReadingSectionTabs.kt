package mihon.bandit.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.category.visualName
import mihon.bandit.ui.TabChip
import tachiyomi.domain.category.model.Category
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The library's tabs: a chip per reading status and manual category, and buttons for the subsections of the current
 * status, such as Caught up and Behind under Reading. Pages stay one flat list, so swiping walks through every
 * subsection in turn.
 */
@Composable
internal fun ReadingSectionTabs(
    categories: List<Category>,
    pagerState: PagerState,
    getItemCountForCategory: (Category) -> Int?,
    onTabItemClick: (Int) -> Unit,
) {
    val currentPage = pagerState.targetPage.coerceAtMost(categories.lastIndex)
    val groups = remember(categories) { groupPages(categories) }
    val currentGroupIndex = groups.indexOfFirst { currentPage in it.pages }.coerceAtLeast(0)
    val subsectionPages = groups.getOrNull(currentGroupIndex)?.pages.orEmpty()

    BoxWithConstraints {
        val hasInlineSubsections = maxWidth >= InlineSubsectionsWidth
        Column {
            SectionChips(
                categories = categories,
                groups = groups,
                currentGroupIndex = currentGroupIndex,
                currentPage = currentPage,
                hasInlineSubsections = hasInlineSubsections,
                getItemCountForCategory = getItemCountForCategory,
                onPageClick = onTabItemClick,
            )
            AnimatedVisibility(visible = subsectionPages.size > 1 && !hasInlineSubsections) {
                SubsectionButtons(
                    categories = categories,
                    pages = subsectionPages,
                    currentPage = currentPage,
                    getItemCountForCategory = getItemCountForCategory,
                    onPageClick = onTabItemClick,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
            }
        }
    }
}

private val InlineSubsectionsWidth = 640.dp
private val ConnectedCorner = CornerSize(4.dp)

@Composable
private fun SectionChips(
    categories: List<Category>,
    groups: List<PageGroup>,
    currentGroupIndex: Int,
    currentPage: Int,
    hasInlineSubsections: Boolean,
    getItemCountForCategory: (Category) -> Int?,
    onPageClick: (Int) -> Unit,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentGroupIndex)
    LaunchedEffect(currentPage) {
        // Leaves the end of the chip before it in view, so it's clear there is one
        listState.animateScrollToItem(currentGroupIndex, scrollOffset = -listState.layoutInfo.viewportSize.width / 6)
        val isFirstPage = currentPage == groups.getOrNull(currentGroupIndex)?.pages?.first()
        val openItem = listState.layoutInfo.visibleItemsInfo.find { it.index == currentGroupIndex }
        if (!isFirstPage && openItem != null) {
            val hiddenWidth = openItem.offset + openItem.size - listState.layoutInfo.viewportEndOffset
            if (hiddenWidth > 0) listState.animateScrollBy(hiddenWidth.toFloat())
        }
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(groups, key = { _, group -> group.pages.first() }) { index, group ->
            val isSelected = index == currentGroupIndex
            val isOpen = isSelected && hasInlineSubsections && group.pages.size > 1
            val counts = group.pages.map { getItemCountForCategory(categories[it]) }
            val firstPage = group.pages.first()
            val firstName = categories[firstPage].visualName
            val name = group.status?.let { stringResource(it.label) } ?: firstName
            // On hold has a subsection of the same name, so while open its chip stands for that one
            val hasSameNameSubsection = group.pages.size > 1 && name == firstName
            val isFirstSubsection = isOpen && hasSameNameSubsection
            val shape = MaterialTheme.shapes.medium
            Row {
                TabChip(
                    selected = if (isFirstSubsection) currentPage == firstPage else isSelected,
                    onClick = { onPageClick(firstPage) },
                    label = {
                        CountedLabel(
                            text = name,
                            count = when {
                                isFirstSubsection -> counts.first()
                                counts.any { it == null } -> null
                                else -> counts.sumOf { it ?: 0 }
                            },
                        )
                    },
                    isSubsection = isFirstSubsection,
                    shape = if (isOpen) {
                        shape.copy(topEnd = ConnectedCorner, bottomEnd = ConnectedCorner)
                    } else {
                        shape
                    },
                )
                AnimatedVisibility(
                    visible = isOpen,
                    enter = expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(),
                    exit = shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
                ) {
                    SubsectionChips(
                        categories = categories,
                        pages = if (hasSameNameSubsection) group.pages.drop(1) else group.pages,
                        currentPage = currentPage,
                        getItemCountForCategory = getItemCountForCategory,
                        onPageClick = onPageClick,
                    )
                }
            }
        }
    }
}

/** The subsections as chips connected to the one before them. */
@Composable
private fun SubsectionChips(
    categories: List<Category>,
    pages: List<Int>,
    currentPage: Int,
    getItemCountForCategory: (Category) -> Int?,
    onPageClick: (Int) -> Unit,
) {
    Row {
        pages.forEachIndexed { index, page ->
            val endCorner = if (index == pages.lastIndex) MaterialTheme.shapes.medium.topEnd else ConnectedCorner
            TabChip(
                selected = page == currentPage,
                onClick = { onPageClick(page) },
                label = {
                    CountedLabel(
                        text = categories[page].visualName,
                        count = getItemCountForCategory(categories[page]),
                    )
                },
                modifier = Modifier
                    .padding(start = ButtonGroupDefaults.ConnectedSpaceBetween)
                    .semantics { role = Role.Tab },
                isSubsection = true,
                shape = RoundedCornerShape(
                    topStart = ConnectedCorner,
                    topEnd = endCorner,
                    bottomEnd = endCorner,
                    bottomStart = ConnectedCorner,
                ),
            )
        }
    }
}

@Composable
private fun SubsectionButtons(
    categories: List<Category>,
    pages: List<Int>,
    currentPage: Int,
    getItemCountForCategory: (Category) -> Int?,
    onPageClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        pages.forEachIndexed { index, page ->
            ToggleButton(
                checked = page == currentPage,
                onCheckedChange = { onPageClick(page) },
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.Tab },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    pages.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                CountedLabel(
                    text = categories[page].visualName,
                    count = getItemCountForCategory(categories[page]),
                )
            }
        }
    }
}

@Composable
private fun CountedLabel(text: String, count: Int?) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (count != null) {
            Text(text = "$count", maxLines = 1, modifier = Modifier.alpha(SECONDARY_ALPHA))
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
