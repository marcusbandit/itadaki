package eu.kanade.tachiyomi.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.data.track.TrackerManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import mihon.bandit.library.DisplayChoice
import mihon.bandit.library.FilterChoice
import mihon.bandit.library.LibraryForm
import mihon.bandit.library.LibrarySettingsPage
import mihon.bandit.library.LibrarySettingsStore
import mihon.bandit.library.SortChoice
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.service.LibraryPreferences
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class LibrarySettingsViewModel(
    val preferences: BasePreferences,
    val libraryPreferences: LibraryPreferences,
    private val librarySettingsStore: LibrarySettingsStore,
    trackerManager: TrackerManager,
) : ViewModel() {

    val trackersFlow = trackerManager.loggedInTrackersFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds),
            initialValue = trackerManager.loggedInTrackers(),
        )

    val librarySettings = librarySettingsStore.changes()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds),
            initialValue = librarySettingsStore.get(),
        )

    fun changeFilters(category: Category, form: LibraryForm, change: (FilterChoice) -> FilterChoice) {
        librarySettingsStore.update { it.withFilters(category, form, change(it.filters(category, form))) }
    }

    fun setDisplay(category: Category, form: LibraryForm, display: DisplayChoice) {
        librarySettingsStore.update { it.withDisplay(category, form, display) }
    }

    fun setSynced(category: Category, page: LibrarySettingsPage, isSynced: Boolean) {
        librarySettingsStore.update { it.withSynced(category, page, isSynced) }
    }

    fun setSort(category: Category, form: LibraryForm, mode: LibrarySort.Type, direction: LibrarySort.Direction) {
        librarySettingsStore.update {
            val seed = if (mode == LibrarySort.Type.Random) Random.nextInt() else it.sort(category, form).randomSeed
            it.withSort(category, form, SortChoice(LibrarySort(mode, direction), seed))
        }
    }
}
