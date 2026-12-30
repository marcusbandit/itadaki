package eu.kanade.presentation.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.components.TabbedDialogPaddings
import eu.kanade.presentation.components.TabbedPages
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.library.LibrarySettingsViewModel
import eu.kanade.tachiyomi.util.system.isReleaseBuildType
import mihon.bandit.library.BaseSortItem
import mihon.bandit.library.FilterChoice
import mihon.bandit.library.LibraryDisplayPage
import mihon.bandit.library.LibraryForm
import mihon.bandit.library.LibrarySettingsPage
import mihon.bandit.library.SortItem
import mihon.bandit.library.SyncButton
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.TriStateItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import androidx.compose.ui.res.stringResource as androidStringResource

@Composable
fun LibrarySettingsDialog(
    onDismissRequest: () -> Unit,
    viewModel: LibrarySettingsViewModel,
    category: Category,
    form: LibraryForm,
    pagerState: PagerState,
    previewCover: MangaCover?,
) {
    TabbedDialog(
        onDismissRequest = onDismissRequest,
        tabTitles = settingsTabTitles(),
        pagerState = pagerState,
    ) { page ->
        SettingsPage(LibrarySettingsPage.entries[page], viewModel, category, form, previewCover)
    }
}

/** The pages of [LibrarySettingsDialog] to put over a part of the library. */
@Composable
fun LibrarySettingsPages(
    onClose: () -> Unit,
    viewModel: LibrarySettingsViewModel,
    category: Category,
    form: LibraryForm,
    pagerState: PagerState,
    previewCover: MangaCover?,
) {
    TabbedPages(
        tabTitles = settingsTabTitles(),
        pagerState = pagerState,
        besideTabs = {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Close,
                    contentDescription = stringResource(MR.strings.action_close),
                )
            }
        },
    ) { page ->
        SettingsPage(LibrarySettingsPage.entries[page], viewModel, category, form, previewCover)
    }
}

@Composable
private fun settingsTabTitles() = LibrarySettingsPage.entries.map { page ->
    when (page) {
        LibrarySettingsPage.Sort -> stringResource(MR.strings.action_sort)
        LibrarySettingsPage.Filter -> stringResource(MR.strings.action_filter)
        LibrarySettingsPage.Display -> stringResource(MR.strings.action_display)
    }
}

@Composable
private fun SettingsPage(
    page: LibrarySettingsPage,
    viewModel: LibrarySettingsViewModel,
    category: Category,
    form: LibraryForm,
    previewCover: MangaCover?,
) {
    val settings by viewModel.librarySettings.collectAsState()
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = TabbedDialogPaddings.Vertical),
    ) {
        if (form == LibraryForm.Unfolded) {
            SyncButton(
                isSynced = settings.isSynced(category, page),
                onSyncedChange = { viewModel.setSynced(category, page, it) },
            )
        }
        when (page) {
            LibrarySettingsPage.Sort -> SortPage(
                sort = settings.sort(category, form).sort,
                viewModel = viewModel,
                onSort = { type, direction -> viewModel.setSort(category, form, type, direction) },
            )
            LibrarySettingsPage.Filter -> FilterPage(
                filters = settings.filters(category, form),
                viewModel = viewModel,
                onChange = { viewModel.changeFilters(category, form, it) },
            )
            LibrarySettingsPage.Display -> LibraryDisplayPage(
                display = settings.display(category, form),
                form = form,
                preferences = viewModel.libraryPreferences,
                previewCover = previewCover,
                onChange = { viewModel.setDisplay(category, form, it) },
            )
        }
    }
}

@Composable
private fun ColumnScope.FilterPage(
    filters: FilterChoice,
    viewModel: LibrarySettingsViewModel,
    onChange: ((FilterChoice) -> FilterChoice) -> Unit,
) {
    val downloadedOnly by viewModel.preferences.downloadedOnly.collectAsState()
    val autoUpdateMangaRestrictions by viewModel.libraryPreferences.autoUpdateMangaRestrictions.collectAsState()

    TriStateItem(
        label = stringResource(MR.strings.label_downloaded),
        state = if (downloadedOnly) {
            TriState.ENABLED_IS
        } else {
            filters.downloaded
        },
        enabled = !downloadedOnly,
        onClick = { onChange { it.copy(downloaded = it.downloaded.next()) } },
    )
    TriStateItem(
        label = stringResource(MR.strings.action_filter_unread),
        state = filters.unread,
        onClick = { onChange { it.copy(unread = it.unread.next()) } },
    )
    TriStateItem(
        label = stringResource(MR.strings.label_started),
        state = filters.started,
        onClick = { onChange { it.copy(started = it.started.next()) } },
    )
    TriStateItem(
        label = stringResource(MR.strings.action_filter_bookmarked),
        state = filters.bookmarked,
        onClick = { onChange { it.copy(bookmarked = it.bookmarked.next()) } },
    )
    TriStateItem(
        label = stringResource(MR.strings.completed),
        state = filters.completed,
        onClick = { onChange { it.copy(completed = it.completed.next()) } },
    )
    // TODO: re-enable when custom intervals are ready for stable
    if ((!isReleaseBuildType) && LibraryPreferences.MANGA_OUTSIDE_RELEASE_PERIOD in autoUpdateMangaRestrictions) {
        TriStateItem(
            label = stringResource(MR.strings.action_filter_interval_custom),
            state = filters.intervalCustom,
            onClick = { onChange { it.copy(intervalCustom = it.intervalCustom.next()) } },
        )
    }

    val trackers by viewModel.trackersFlow.collectAsState()
    val toggleTracker = { id: Long -> onChange { it.copy(trackers = it.trackers + (id to it.tracker(id).next())) } }
    when (trackers.size) {
        0 -> {
            // No trackers
        }
        1 -> {
            val service = trackers[0]
            TriStateItem(
                label = stringResource(MR.strings.action_filter_tracked),
                state = filters.tracker(service.id),
                onClick = { toggleTracker(service.id) },
            )
        }
        else -> {
            HeadingItem(MR.strings.action_filter_tracked)
            trackers.forEach { service ->
                TriStateItem(
                    label = service.name,
                    state = filters.tracker(service.id),
                    onClick = { toggleTracker(service.id) },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.SortPage(
    sort: LibrarySort,
    viewModel: LibrarySettingsViewModel,
    onSort: (LibrarySort.Type, LibrarySort.Direction) -> Unit,
) {
    val trackers by viewModel.trackersFlow.collectAsState()
    val sortingMode = sort.type
    val sortDescending = !sort.isAscending

    val options = remember(trackers.isEmpty()) {
        val trackerMeanPair = if (trackers.isNotEmpty()) {
            MR.strings.action_sort_tracker_score to LibrarySort.Type.TrackerMean
        } else {
            null
        }
        listOfNotNull(
            MR.strings.action_sort_alpha to LibrarySort.Type.Alphabetical,
            MR.strings.action_sort_total to LibrarySort.Type.TotalChapters,
            MR.strings.action_sort_last_read to LibrarySort.Type.LastRead,
            MR.strings.action_sort_last_manga_update to LibrarySort.Type.LastUpdate,
            MR.strings.action_sort_unread_count to LibrarySort.Type.UnreadCount,
            MR.strings.action_sort_latest_chapter to LibrarySort.Type.LatestChapter,
            MR.strings.action_sort_chapter_fetch_date to LibrarySort.Type.ChapterFetchDate,
            MR.strings.action_sort_date_added to LibrarySort.Type.DateAdded,
            trackerMeanPair,
            MR.strings.action_sort_random to LibrarySort.Type.Random,
        )
    }

    SortItem(
        label = androidStringResource(R.string.bandit_sort_up_next),
        sortDescending = sortDescending.takeIf { sortingMode == LibrarySort.Type.UpNext },
        onClick = {
            val isReversing = sortingMode == LibrarySort.Type.UpNext && sortDescending
            val direction = if (isReversing) LibrarySort.Direction.Ascending else LibrarySort.Direction.Descending
            onSort(LibrarySort.Type.UpNext, direction)
        },
    )
    options.forEach { (titleRes, mode) ->
        if (mode == LibrarySort.Type.Random) {
            BaseSortItem(
                label = stringResource(titleRes),
                icon = MaterialSymbols.Rounded.Refresh
                    .takeIf { sortingMode == LibrarySort.Type.Random },
                onClick = {
                    onSort(mode, LibrarySort.Direction.Ascending)
                },
            )
            return@forEach
        }
        SortItem(
            label = stringResource(titleRes),
            sortDescending = sortDescending.takeIf { sortingMode == mode },
            onClick = {
                val isTogglingDirection = sortingMode == mode
                val direction = when {
                    isTogglingDirection -> if (sortDescending) {
                        LibrarySort.Direction.Ascending
                    } else {
                        LibrarySort.Direction.Descending
                    }
                    else -> if (sortDescending) {
                        LibrarySort.Direction.Descending
                    } else {
                        LibrarySort.Direction.Ascending
                    }
                }
                onSort(mode, direction)
            },
        )
    }
}
