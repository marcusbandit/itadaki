package mihon.bandit.library

import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.IntPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
import kotlin.time.Clock
import kotlin.time.Instant

class HiatusStoreTest {

    private val records = InMemoryPreference<Map<String, HiatusRecord>>(HiatusStore.KEY, null, emptyMap())

    private val periods =
        InMemoryPreference<Map<String, List<HiatusPeriod>>>(HiatusStore.PERIODS_KEY, null, emptyMap())

    private val legacyRecords = InMemoryPreference<Map<Long, HiatusRecord>>(LEGACY_KEY, null, emptyMap())

    /** The series in the database, by id. */
    private val database = mutableMapOf<Long, Manga>()

    private val preferenceStore = mockk<PreferenceStore> {
        every { getObjectFromString(HiatusStore.KEY, any<Map<String, HiatusRecord>>(), any(), any()) } returns records
        every {
            getObjectFromString(HiatusStore.PERIODS_KEY, any<Map<String, List<HiatusPeriod>>>(), any(), any())
        } returns periods
        every { getObjectFromString(LEGACY_KEY, any<Map<Long, HiatusRecord>>(), any(), any()) } returns legacyRecords
    }

    private val getManga = mockk<GetManga> {
        coEvery { await(any<Long>()) } answers { database[firstArg()] }
    }

    @Test
    fun `records kept by id move to their series' keys once`() = runTest {
        add(id = 1)
        add(id = 2)
        legacyRecords.set(mapOf(1L to MARKED, 2L to FROM_SOURCE))

        launch().get() shouldBe mapOf("10 /series/1" to MARKED, "10 /series/2" to FROM_SOURCE)
        legacyRecords.isSet() shouldBe false
    }

    @Test
    fun `a record whose series isn't found waits for a later launch`() = runTest {
        add(id = 1)
        legacyRecords.set(mapOf(1L to MARKED, 2L to FROM_SOURCE))

        launch().get() shouldBe mapOf("10 /series/1" to MARKED)
        legacyRecords.get() shouldBe mapOf(2L to FROM_SOURCE)

        add(id = 2)
        launch().get() shouldBe mapOf("10 /series/1" to MARKED, "10 /series/2" to FROM_SOURCE)
        legacyRecords.isSet() shouldBe false
    }

    @Test
    fun `a record already in the new place wins over the old one`() = runTest {
        add(id = 1)
        records.set(mapOf("10 /series/1" to FROM_SOURCE))
        legacyRecords.set(mapOf(1L to MARKED))

        launch().get() shouldBe mapOf("10 /series/1" to FROM_SOURCE)
    }

    @Test
    fun `changes wait for the move`() = runTest {
        add(id = 1)
        legacyRecords.set(mapOf(1L to MARKED))

        launch().changes().first() shouldBe mapOf("10 /series/1" to MARKED)
    }

    @Test
    fun `taking a series out of the library forgets its record`() = runTest {
        add(id = 1)
        add(id = 2)
        records.set(mapOf("10 /series/1" to MARKED, "10 /series/2" to FROM_SOURCE))
        val store = launch()

        store.onUpdate(
            listOf(
                MangaUpdate(1) { favoriteAt = null },
                MangaUpdate(2) { notes = "Example note" },
            ),
        )
        store.onUpdate(listOf(MangaUpdate(2) { favoriteAt = Instant.fromEpochMilliseconds(1_800_000_000_000) }))

        store.get() shouldBe mapOf("10 /series/2" to FROM_SOURCE)
    }

    @Test
    fun `a hiatus that ends leaves its period behind`() = runTest {
        records.set(mapOf("10 /series/1" to MARKED, "10 /series/2" to FROM_SOURCE))
        val store = launch()
        val before = Clock.System.now().toEpochMilliseconds()

        store.update { it - "10 /series/1" }

        store.getPeriods().keys shouldBe setOf("10 /series/1")
        val period = store.getPeriods().getValue("10 /series/1").single()
        period.fromMillis shouldBe MARKED.sinceMillis
        (period.untilMillis >= before) shouldBe true
    }

    @Test
    fun `a hiatus that goes on leaves no period, but taking the series out of it does`() = runTest {
        records.set(mapOf("10 /series/1" to MARKED))
        val store = launch()

        store.update { it.mapValues { (_, record) -> record.copy(manual = false) } }
        store.getPeriods() shouldBe emptyMap()

        store.update { it.mapValues { (_, record) -> record.copy(keptOut = true) } }
        store.getPeriods().keys shouldBe setOf("10 /series/1")

        store.update { emptyMap() }
        store.getPeriods().getValue("10 /series/1").size shouldBe 1
    }

    @Test
    fun `a series moved to another source takes its periods along`() = runTest {
        add(id = 1)
        records.set(mapOf("10 /series/1" to MARKED))
        periods.set(mapOf("10 /series/1" to listOf(PERIOD)))
        val store = launch()

        store.onMigrate(from = database.getValue(1), to = Manga.create().copy(id = 2, source = 20, url = "/series/1"))
        store.onUpdate(listOf(MangaUpdate(1) { favoriteAt = null }))

        store.getPeriods().keys shouldBe setOf("20 /series/1")
        store.getPeriods().getValue("20 /series/1").map { it.fromMillis } shouldBe
            listOf(PERIOD.fromMillis, MARKED.sinceMillis)
    }

    @Test
    fun `a restore adds its periods to the current ones`() = runTest {
        val later = HiatusPeriod(fromMillis = 30, untilMillis = 40)
        periods.set(mapOf("10 /series/1" to listOf(later)))
        val restored = Json.encodeToString(mapOf("10 /series/1" to listOf(PERIOD, later)))
        val store = launch()

        val others = store.takeRestored(
            listOf(BackupPreference(HiatusStore.PERIODS_KEY, StringPreferenceValue(restored))),
        )

        others shouldBe emptyList()
        store.getPeriods() shouldBe mapOf("10 /series/1" to listOf(PERIOD, later))
    }

    @Test
    fun `a restore adds its records to the current ones`() = runTest {
        records.set(mapOf("10 /series/1" to MARKED))
        val restoredRecords = mapOf("10 /series/1" to FROM_SOURCE, "10 /series/2" to FROM_SOURCE)
        val columns = BackupPreference("pref_library_columns_portrait_key", IntPreferenceValue(3))
        val store = launch()

        val others = store.takeRestored(
            listOf(
                BackupPreference(HiatusStore.KEY, StringPreferenceValue(Json.encodeToString(restoredRecords))),
                columns,
            ),
        )

        others shouldBe listOf(columns)
        store.get() shouldBe mapOf("10 /series/1" to MARKED, "10 /series/2" to FROM_SOURCE)
    }

    @Test
    fun `a series moved to another source keeps its record, counted from the move`() = runTest {
        add(id = 1)
        records.set(mapOf("10 /series/1" to MARKED))
        val target = Manga.create().copy(id = 2, source = 20, url = "/series/1")
        val store = launch()
        val before = Clock.System.now().toEpochMilliseconds()

        store.onMigrate(from = database.getValue(1), to = target)

        val carried = store.get().getValue("20 /series/1")
        carried.copy(sinceMillis = MARKED.sinceMillis) shouldBe MARKED
        (carried.sinceMillis >= before) shouldBe true
    }

    @Test
    fun `moving a series without a record leaves the target's alone`() = runTest {
        add(id = 1)
        records.set(mapOf("20 /series/1" to FROM_SOURCE))
        val store = launch()

        store.onMigrate(from = database.getValue(1), to = Manga.create().copy(id = 2, source = 20, url = "/series/1"))

        store.get() shouldBe mapOf("20 /series/1" to FROM_SOURCE)
    }

    @Test
    fun `records keep the field that earlier versions can't read them without`() {
        Json.encodeToString(HiatusRecord(sinceMillis = 1)) shouldBe """{"sinceMillis":1,"fromReading":true}"""
    }

    @Test
    fun `records go into backups`() {
        Preference.isAppState(HiatusStore.KEY) shouldBe false
        Preference.isPrivate(HiatusStore.KEY) shouldBe false
    }

    private fun launch() = HiatusStore(preferenceStore, Json, getManga)

    private fun add(id: Long) {
        database[id] = Manga.create().copy(id = id, source = 10, url = "/series/$id")
    }

    private companion object {
        val LEGACY_KEY = Preference.appStateKey("bandit_hiatus_records")
        val MARKED = HiatusRecord(1_800_000_000_000, fromReading = true, manual = true)
        val PERIOD = HiatusPeriod(fromMillis = 10, untilMillis = 20)
        val FROM_SOURCE = HiatusRecord(1_700_000_000_000, fromReading = false)
    }
}
