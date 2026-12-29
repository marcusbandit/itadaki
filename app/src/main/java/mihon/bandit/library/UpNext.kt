package mihon.bandit.library

import dev.zacsweers.metro.Inject
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.category.interactor.SetSortModeForCategory
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.service.LibraryPreferences
import kotlin.time.Instant

/**
 * What the Up next sort goes by: when the last new chapter arrived for a series the reader was caught up with, and
 * otherwise when it was last read. A series never started, or one the reader has [isSetAside], isn't waited for, so its
 * new chapters don't count.
 */
fun LibraryManga.upNextDate(isSetAside: Boolean): Instant? {
    val unread = unreadArrivals
    if (unread == null || !hasStarted || isSetAside) return lastRead
    // Chapters only marked as read leave no reading date
    val readUntil = lastRead ?: manga.favoriteAt
    val wasCaughtUp = readUntil == null || unread.first > readUntil
    return if (wasCaughtUp) unread.last else lastRead
}

/** Makes Up next the library's sort once, also for a library from before it existed. */
@Inject
class UpNextDefault(
    private val setSortModeForCategory: SetSortModeForCategory,
    private val libraryPreferences: LibraryPreferences,
    preferenceStore: PreferenceStore,
) {

    private val isSet = preferenceStore.getBoolean(Preference.appStateKey("bandit_up_next_default_set"), false)

    suspend fun setOnce() {
        if (isSet.get()) return
        val sort = LibrarySort(LibrarySort.Type.UpNext, LibrarySort.Direction.Descending)
        libraryPreferences.sortingMode.set(sort)
        // Where every category has a sort of its own, only the one the sections share changes
        setSortModeForCategory.await(Category.UNCATEGORIZED_ID, sort.type, sort.direction)
        isSet.set(true)
    }
}
