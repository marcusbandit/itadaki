package mihon.bandit.library

import eu.kanade.tachiyomi.ui.library.LibraryItem
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibrarySort

class LibrarySettingsTest {

    private val upNext = LibrarySort(LibrarySort.Type.UpNext, LibrarySort.Direction.Descending)
    private val title = LibrarySort(LibrarySort.Type.Alphabetical, LibrarySort.Direction.Ascending)

    private val behind = section(ReadingSection.Behind)
    private val completed = section(ReadingSection.Completed)
    private val weekend = Category(id = 4, name = "Weekend", order = 1, flags = upNext.flag)

    private val untouched = LibrarySettings(
        sections = emptyMap(),
        defaults = LibrarySettings.Defaults(
            randomSeed = 7,
            filters = FilterChoice(unread = TriState.ENABLED_IS),
            display = DisplayChoice(columns = 3, sidewaysColumns = 6),
        ),
    )

    @Test
    fun `a section nobody changed looks as the library did before`() {
        for (form in LibraryForm.entries) {
            untouched.sort(behind, form) shouldBe SortChoice(upNext, 7)
            untouched.filters(behind, form) shouldBe untouched.defaults.filters
            untouched.display(behind, form) shouldBe untouched.defaults.display
        }
    }

    @Test
    fun `a change stays in its own section`() {
        val settings = untouched
            .withSort(behind, LibraryForm.Folded, SortChoice(title, 7))
            .withFilters(behind, LibraryForm.Folded, FilterChoice(started = TriState.ENABLED_NOT))
            .withDisplay(behind, LibraryForm.Folded, DisplayChoice(columns = 5))

        settings.sort(behind, LibraryForm.Folded).sort shouldBe title
        for (other in listOf(completed, weekend)) {
            settings.sort(other, LibraryForm.Folded) shouldBe untouched.sort(other, LibraryForm.Folded)
            settings.filters(other, LibraryForm.Folded) shouldBe untouched.defaults.filters
            settings.display(other, LibraryForm.Folded) shouldBe untouched.defaults.display
        }
    }

    @Test
    fun `a synced page is the same folded and unfolded whichever changes it`() {
        val changedUnfolded = untouched.withDisplay(behind, LibraryForm.Unfolded, DisplayChoice(columns = 5))
        changedUnfolded.display(behind, LibraryForm.Folded).columns shouldBe 5

        val changedFolded = changedUnfolded.withDisplay(behind, LibraryForm.Folded, DisplayChoice(columns = 2))
        changedFolded.display(behind, LibraryForm.Unfolded).columns shouldBe 2
    }

    @Test
    fun `a page that isn't synced starts as it was and then goes its own way`() {
        val apart = untouched.withSynced(behind, LibrarySettingsPage.Display, isSynced = false)
        apart.display(behind, LibraryForm.Unfolded) shouldBe untouched.defaults.display

        val changed = apart
            .withDisplay(behind, LibraryForm.Unfolded, DisplayChoice(columns = 8))
            .withDisplay(behind, LibraryForm.Folded, DisplayChoice(columns = 2))
        changed.display(behind, LibraryForm.Unfolded).columns shouldBe 8
        changed.display(behind, LibraryForm.Folded).columns shouldBe 2

        val syncedAgain = changed.withSynced(behind, LibrarySettingsPage.Display, isSynced = true)
        syncedAgain.display(behind, LibraryForm.Unfolded).columns shouldBe 2
    }

    @Test
    fun `pages are synced one by one`() {
        val settings = untouched
            .withSynced(behind, LibrarySettingsPage.Display, isSynced = false)
            .withSort(behind, LibraryForm.Unfolded, SortChoice(title, 7))

        settings.isSynced(behind, LibrarySettingsPage.Display) shouldBe false
        settings.isSynced(behind, LibrarySettingsPage.Sort) shouldBe true
        settings.isSynced(completed, LibrarySettingsPage.Display) shouldBe true
        settings.sort(behind, LibraryForm.Folded).sort shouldBe title
    }

    @Test
    fun `the order of the library doesn't change with how covers look`() {
        val settings = untouched.withDisplay(behind, LibraryForm.Folded, DisplayChoice(columns = 9))

        settings.ordersIn(LibraryForm.Folded) shouldBe untouched.ordersIn(LibraryForm.Folded)
        untouched.withSort(behind, LibraryForm.Folded, SortChoice(title, 7))
            .ordersIn(LibraryForm.Folded).sort(behind).sort shouldBe title
    }

    @Test
    fun `tracks are needed for what any section does with them`() {
        val byScore = LibrarySort(LibrarySort.Type.TrackerMean, LibrarySort.Direction.Descending)
        val tracked = FilterChoice(trackers = mapOf(2L to TriState.ENABLED_IS))

        untouched.needsTracks(listOf(weekend)) shouldBe false
        untouched.withSort(behind, LibraryForm.Folded, SortChoice(byScore, 7)).needsTracks(emptyList()) shouldBe true
        untouched.withFilters(behind, LibraryForm.Folded, tracked).needsTracks(emptyList()) shouldBe true
        untouched.withDisplay(behind, LibraryForm.Folded, DisplayChoice(hasRating = true)).showsRatings shouldBe true
    }

    @Test
    fun `a tracker the reader has logged out of doesn't count as a filter`() {
        val tracked = FilterChoice(trackers = mapOf(2L to TriState.ENABLED_IS))
        tracked.isActive(trackerIds = setOf(2)) shouldBe true
        tracked.isActive(trackerIds = setOf(1)) shouldBe false
    }

    @Test
    fun `a cover shows only the badges its section has on`() {
        val badges = LibraryItem.Badges(
            downloadCount = 2,
            unreadCount = 5,
            isLocal = true,
            sourceLanguage = "en",
            rating = "8",
        )
        DisplayChoice(hasUnread = false, hasRating = true, hasLocal = false).pick(badges) shouldBe
            LibraryItem.Badges(downloadCount = 0, unreadCount = 0, isLocal = false, sourceLanguage = "", rating = "8")
    }

    @Test
    fun `settings survive being saved`() {
        val sections = untouched
            .withSort(weekend, LibraryForm.Folded, SortChoice(title, 7))
            .withFilters(weekend, LibraryForm.Folded, FilterChoice(trackers = mapOf(2L to TriState.ENABLED_NOT)))
            .withSynced(weekend, LibrarySettingsPage.Display, isSynced = false)
            .sections

        Json.decodeFromString<Map<String, SectionSettings>>(Json.encodeToString(sections)) shouldBe sections
    }

    private fun section(section: ReadingSection) =
        Category(id = section.categoryId, name = section.name, order = 0, flags = upNext.flag)
}
