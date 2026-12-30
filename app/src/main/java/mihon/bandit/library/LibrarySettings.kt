package mihon.bandit.library

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.library.LibraryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.model.sort
import tachiyomi.domain.library.service.LibraryPreferences

/** How much room the library has. Only a phone that unfolds is ever [Unfolded]. */
enum class LibraryForm { Folded, Unfolded }

/** The pages of the library's settings, which an unfolded phone shares with the folded one or not, each by itself. */
enum class LibrarySettingsPage { Sort, Filter, Display }

@Serializable
data class SortChoice(val serializedSort: String, val randomSeed: Int) {
    constructor(sort: LibrarySort, randomSeed: Int) : this(sort.serialize(), randomSeed)

    val sort: LibrarySort get() = LibrarySort.deserialize(serializedSort)
}

@Serializable
data class FilterChoice(
    val downloaded: TriState = TriState.DISABLED,
    val unread: TriState = TriState.DISABLED,
    val started: TriState = TriState.DISABLED,
    val bookmarked: TriState = TriState.DISABLED,
    val completed: TriState = TriState.DISABLED,
    val intervalCustom: TriState = TriState.DISABLED,
    val trackers: Map</* Tracker */ Long, TriState> = emptyMap(),
) {
    fun tracker(id: Long): TriState = trackers[id] ?: TriState.DISABLED

    /** Whether anything is filtered while the reader is logged in to [trackerIds]. */
    fun isActive(trackerIds: Set<Long>): Boolean {
        return listOf(downloaded, unread, started, bookmarked, completed, intervalCustom)
            .plus(trackerIds.map(::tracker))
            .any { it != TriState.DISABLED }
    }
}

/** @property sidewaysColumns the columns while the window is wider than it's tall, unless the phone is unfolded. */
@Serializable
data class DisplayChoice(
    val serializedMode: String = LibraryDisplayMode.ComfortableGrid.serialize(),
    val columns: Int = 0,
    val sidewaysColumns: Int = 0,
    val hasUnread: Boolean = true,
    val hasRating: Boolean = false,
    val hasDownloads: Boolean = false,
    val hasLocal: Boolean = true,
    val hasLanguage: Boolean = false,
    val hasReadButton: Boolean = false,
) {
    val mode: LibraryDisplayMode get() = LibraryDisplayMode.deserialize(serializedMode)

    fun columns(isSideways: Boolean): Int = if (isSideways) sidewaysColumns else columns

    fun withColumns(columns: Int, isSideways: Boolean): DisplayChoice {
        return if (isSideways) copy(sidewaysColumns = columns) else copy(columns = columns)
    }

    /** What of [badges] goes on a cover. */
    fun pick(badges: LibraryItem.Badges) = LibraryItem.Badges(
        downloadCount = if (hasDownloads) badges.downloadCount else 0,
        unreadCount = if (hasUnread) badges.unreadCount else 0,
        isLocal = hasLocal && badges.isLocal,
        sourceLanguage = if (hasLanguage) badges.sourceLanguage else "",
        rating = badges.rating.takeIf { hasRating },
    )
}

/** What the reader chose on each page, or null where they never did. */
@Serializable
data class LibraryChoices(
    val sort: SortChoice? = null,
    val filters: FilterChoice? = null,
    val display: DisplayChoice? = null,
) {
    fun has(page: LibrarySettingsPage): Boolean = when (page) {
        LibrarySettingsPage.Sort -> sort != null
        LibrarySettingsPage.Filter -> filters != null
        LibrarySettingsPage.Display -> display != null
    }
}

/** A section's choices. A page that [unfolded] lacks is synced, so the one from [folded] holds there too. */
@Serializable
data class SectionSettings(
    val folded: LibraryChoices = LibraryChoices(),
    val unfolded: LibraryChoices = LibraryChoices(),
) {
    fun <T : Any> pick(form: LibraryForm, page: (LibraryChoices) -> T?): T? {
        val own = if (form == LibraryForm.Unfolded) page(unfolded) else null
        return own ?: page(folded)
    }
}

/**
 * How every section and category is sorted, filtered and shown.
 *
 * @property sections the reader's choices by [LibraryLayout.pageKey].
 * @property defaults what holds in a section until the reader chooses something there, except for its sort, which the
 *  category has itself.
 */
data class LibrarySettings(
    val sections: Map<String, SectionSettings>,
    val defaults: Defaults,
) {
    data class Defaults(
        val randomSeed: Int = 0,
        val filters: FilterChoice = FilterChoice(),
        val display: DisplayChoice = DisplayChoice(),
    )

    fun sort(category: Category, form: LibraryForm): SortChoice = ordersIn(form).sort(category)

    fun filters(category: Category, form: LibraryForm): FilterChoice = ordersIn(form).filters(category)

    fun display(category: Category, form: LibraryForm): DisplayChoice {
        return sections[LibraryLayout.pageKey(category)]?.pick(form) { it.display } ?: defaults.display
    }

    /** How All is shown, which lists of covers outside the library follow. */
    fun displayOfAll(form: LibraryForm): DisplayChoice {
        return sections[LibraryLayout.ALL_KEY]?.pick(form) { it.display } ?: defaults.display
    }

    fun isSynced(category: Category, page: LibrarySettingsPage): Boolean {
        return sections[LibraryLayout.pageKey(category)]?.unfolded?.has(page) != true
    }

    fun withSort(category: Category, form: LibraryForm, sort: SortChoice): LibrarySettings {
        return withPage(category, form, LibrarySettingsPage.Sort) { it.copy(sort = sort) }
    }

    fun withFilters(category: Category, form: LibraryForm, filters: FilterChoice): LibrarySettings {
        return withPage(category, form, LibrarySettingsPage.Filter) { it.copy(filters = filters) }
    }

    fun withDisplay(category: Category, form: LibraryForm, display: DisplayChoice): LibrarySettings {
        return withPage(category, form, LibrarySettingsPage.Display) { it.copy(display = display) }
    }

    /**
     * Syncs [page] of [category] with the folded phone again, or gives the unfolded one its own, which starts as what
     * it shows now.
     */
    fun withSynced(category: Category, page: LibrarySettingsPage, isSynced: Boolean): LibrarySettings {
        if (isSynced == isSynced(category, page)) return this
        val form = LibraryForm.Unfolded
        return withSection(category) {
            val unfolded = when (page) {
                LibrarySettingsPage.Sort ->
                    it.unfolded.copy(sort = if (isSynced) null else sort(category, form))
                LibrarySettingsPage.Filter ->
                    it.unfolded.copy(filters = if (isSynced) null else filters(category, form))
                LibrarySettingsPage.Display ->
                    it.unfolded.copy(display = if (isSynced) null else display(category, form))
            }
            it.copy(unfolded = unfolded)
        }
    }

    fun ordersIn(form: LibraryForm) = SectionOrders(
        sorts = choicesIn(form) { it.sort },
        filters = choicesIn(form) { it.filters },
        defaults = defaults.copy(display = DisplayChoice()),
    )

    private fun <T : Any> choicesIn(form: LibraryForm, page: (LibraryChoices) -> T?): Map<String, T> = buildMap {
        sections.forEach { (key, section) -> section.pick(form, page)?.let { put(key, it) } }
    }

    /** Whether some section shows ratings on its covers. */
    val showsRatings: Boolean
        get() = defaults.display.hasRating || choices.any { it.display?.hasRating == true }

    /** Whether some section of [categories] is sorted or filtered by what trackers say. */
    fun needsTracks(categories: List<Category>): Boolean {
        val sorts = categories.map { it.sort } + choices.mapNotNull { it.sort?.sort }
        val filters = choices.mapNotNull { it.filters } + defaults.filters
        return sorts.any { it.type == LibrarySort.Type.TrackerMean } ||
            filters.any { choice -> choice.trackers.values.any { it != TriState.DISABLED } }
    }

    private val choices: List<LibraryChoices>
        get() = sections.values.flatMap { listOf(it.folded, it.unfolded) }

    private fun withPage(
        category: Category,
        form: LibraryForm,
        page: LibrarySettingsPage,
        transform: (LibraryChoices) -> LibraryChoices,
    ): LibrarySettings {
        val isShared = form == LibraryForm.Folded || isSynced(category, page)
        return withSection(category) {
            if (isShared) it.copy(folded = transform(it.folded)) else it.copy(unfolded = transform(it.unfolded))
        }
    }

    private fun withSection(category: Category, transform: (SectionSettings) -> SectionSettings): LibrarySettings {
        val key = LibraryLayout.pageKey(category)
        return copy(sections = sections + (key to transform(sections[key] ?: SectionSettings())))
    }
}

/** How every section and category is sorted and filtered in one [LibraryForm]. */
data class SectionOrders(
    private val sorts: Map<String, SortChoice>,
    private val filters: Map<String, FilterChoice>,
    private val defaults: LibrarySettings.Defaults,
) {
    fun sort(category: Category): SortChoice {
        return sorts[LibraryLayout.pageKey(category)] ?: SortChoice(category.sort, defaults.randomSeed)
    }

    fun filters(category: Category): FilterChoice = filters[LibraryLayout.pageKey(category)] ?: defaults.filters
}

/**
 * Keeps the [LibrarySettings] in a preference that goes into backups. The defaults are Mihon's own library
 * preferences, so a library looks as it did before the sections had settings, and as a backup from Mihon says.
 */
@Inject
@SingleIn(AppScope::class)
class LibrarySettingsStore(
    preferenceStore: PreferenceStore,
    private val libraryPreferences: LibraryPreferences,
    private val trackerManager: TrackerManager,
    private val json: Json,
) {

    private val preference: Preference<Map<String, SectionSettings>> = preferenceStore.getObjectFromString(
        key = KEY,
        defaultValue = emptyMap(),
        serializer = { json.encodeToString(it) },
        deserializer = {
            runCatching { json.decodeFromString<Map<String, SectionSettings>>(it) }.getOrDefault(emptyMap())
        },
    )

    fun get() = LibrarySettings(sections = preference.get(), defaults = defaults())

    fun changes(): Flow<LibrarySettings> = combine(
        preference.changes(),
        combine(defaultPreferences().map { it.changes() }) { defaults() },
        ::LibrarySettings,
    )
        .distinctUntilChanged()

    @Synchronized
    fun update(transform: (LibrarySettings) -> LibrarySettings) {
        preference.set(transform(get()).sections)
    }

    /** Keeps the settings of [from] when it's renamed to [name]. */
    fun rename(from: Category, name: String) {
        val oldKey = LibraryLayout.pageKey(from)
        val newKey = LibraryLayout.pageKey(from.copy(name = name))
        if (newKey == oldKey) return
        update { settings ->
            val renamed = settings.sections[oldKey]?.let { mapOf(newKey to it) }.orEmpty()
            settings.copy(sections = settings.sections - oldKey - newKey + renamed)
        }
    }

    /** Drops the settings of a deleted [category], or a new one with its name would take them over. */
    fun forget(category: Category) {
        update { it.copy(sections = it.sections - LibraryLayout.pageKey(category)) }
    }

    private fun trackerFilters(): Map<Long, Preference<TriState>> {
        return trackerManager.trackers.associate { it.id to libraryPreferences.filterTracking(it.id.toInt()) }
    }

    private fun defaultPreferences(): List<Preference<*>> = with(libraryPreferences) {
        listOf(
            randomSortSeed,
            filterDownloaded,
            filterUnread,
            filterStarted,
            filterBookmarked,
            filterCompleted,
            filterIntervalCustom,
            displayMode,
            portraitColumns,
            landscapeColumns,
            unreadBadge,
            ratingBadge,
            downloadBadge,
            localBadge,
            languageBadge,
            showContinueReadingButton,
        ) + trackerFilters().values
    }

    private fun defaults() = LibrarySettings.Defaults(
        randomSeed = libraryPreferences.randomSortSeed.get(),
        filters = FilterChoice(
            downloaded = libraryPreferences.filterDownloaded.get(),
            unread = libraryPreferences.filterUnread.get(),
            started = libraryPreferences.filterStarted.get(),
            bookmarked = libraryPreferences.filterBookmarked.get(),
            completed = libraryPreferences.filterCompleted.get(),
            intervalCustom = libraryPreferences.filterIntervalCustom.get(),
            trackers = trackerFilters().mapValues { it.value.get() }.filterValues { it != TriState.DISABLED },
        ),
        display = DisplayChoice(
            serializedMode = libraryPreferences.displayMode.get().serialize(),
            columns = libraryPreferences.portraitColumns.get(),
            sidewaysColumns = libraryPreferences.landscapeColumns.get(),
            hasUnread = libraryPreferences.unreadBadge.get(),
            hasRating = libraryPreferences.ratingBadge.get(),
            hasDownloads = libraryPreferences.downloadBadge.get(),
            hasLocal = libraryPreferences.localBadge.get(),
            hasLanguage = libraryPreferences.languageBadge.get(),
            hasReadButton = libraryPreferences.showContinueReadingButton.get(),
        ),
    )

    internal companion object {
        const val KEY = "bandit_library_section_settings"
    }
}
