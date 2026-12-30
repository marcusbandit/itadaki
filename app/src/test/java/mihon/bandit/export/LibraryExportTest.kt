package mihon.bandit.export

import eu.kanade.tachiyomi.data.backup.BackupReader
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.creators.CategoriesBackupCreator
import eu.kanade.tachiyomi.data.backup.create.creators.ExtensionStoresBackupCreator
import eu.kanade.tachiyomi.data.backup.create.creators.MangaBackupCreator
import eu.kanade.tachiyomi.data.backup.create.creators.PreferenceBackupCreator
import eu.kanade.tachiyomi.data.backup.create.creators.SourcesBackupCreator
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupSource
import eu.kanade.tachiyomi.data.backup.models.BackupTracking
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.protobuf.ProtoBuf
import mihon.bandit.hidden.HiddenManga
import mihon.bandit.library.HiatusPeriod
import mihon.bandit.library.HiatusRecord
import mihon.bandit.library.HiatusStore
import mihon.bandit.library.ReadingStatus
import mihon.bandit.library.Sitting
import mihon.bandit.library.StatusPick
import mihon.bandit.library.StatusPicks
import okio.Buffer
import okio.GzipSource
import okio.buffer
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.source.service.SourceManager
import java.io.EOFException
import java.io.IOException

class LibraryExportTest {

    private val settings = mapOf(
        "__PRIVATE_track_token_2" to "token-that-must-stay",
        "__PRIVATE_pref_mangasync_username_2" to "login-that-must-stay",
        "__PRIVATE_pref_mangasync_password_2" to "password-that-must-stay",
        "__APP_STATE_incognito_mode" to true,
        "use_biometric_lock" to true,
        "pref_library_columns_portrait_key" to 3,
        "bandit_hidden_manga" to setOf("10 /series/1"),
    )

    /** Strict, so any look at source settings, where extensions keep their logins, fails the test. */
    private val sourceManager = mockk<SourceManager>()

    private val preferenceStore = mockk<PreferenceStore> {
        every { getAll() } returns settings
    }

    private val series = BackupManga(
        source = 10,
        url = "/series/1",
        title = "Example Series",
        favorite = true,
        chapters = listOf(BackupChapter(url = "/series/1/1", name = "Chapter 1", read = true)),
        tracking = listOf(BackupTracking(syncId = 2, libraryId = LARGE_ID, mediaId = LARGE_ID)),
    )

    private var library = listOf(series)

    private val hiatusStore = mockk<HiatusStore> {
        coEvery { get() } returns mapOf("10 /series/1" to MARKED)
        every { getPeriods() } returns mapOf("10 /series/1" to listOf(HiatusPeriod(1, 2)))
        coEvery { moveLegacyRecords() } just runs
    }

    private val categoriesBackupCreator = mockk<CategoriesBackupCreator>()
    private val mangaBackupCreator = mockk<MangaBackupCreator>()
    private val extensionStoresBackupCreator = mockk<ExtensionStoresBackupCreator>()
    private val sourcesBackupCreator = mockk<SourcesBackupCreator>()

    init {
        coEvery { categoriesBackupCreator.invoke() } returns listOf(BackupCategory("Weekly", 1))
        every { mangaBackupCreator.invoke(any(), any()) } answers { flowOf(*library.toTypedArray()) }
        coEvery { extensionStoresBackupCreator.invoke() } returns emptyList()
        coEvery { sourcesBackupCreator.invoke(any()) } returns listOf(BackupSource("Example", 10))
    }

    private val backupCreator = BackupCreator(
        isAutoBackup = false,
        context = mockk(relaxed = true),
        parser = ProtoBuf,
        getFavorites = mockk { coEvery { await() } returns emptyList() },
        backupPreferences = mockk(relaxed = true),
        mangaRepository = mockk { coEvery { getReadMangaNotInLibrary() } returns emptyList() },
        categoriesBackupCreator = categoriesBackupCreator,
        mangaBackupCreator = mangaBackupCreator,
        preferenceBackupCreator = PreferenceBackupCreator(sourceManager, preferenceStore),
        extensionStoresBackupCreator = extensionStoresBackupCreator,
        sourcesBackupCreator = sourcesBackupCreator,
        backupFileValidator = mockk(),
        hiatusStore = hiatusStore,
    )

    private val export = LibraryExport(
        backupCreatorFactory = { backupCreator },
        hiatusStore = hiatusStore,
        hiddenManga = mockk {
            every { isHidden(10, "/series/1") } returns true
        },
        statusPicks = mockk {
            coEvery { getAll() } returns mapOf("10 /series/1" to StatusPick(ReadingStatus.OnHold, readCount = 1))
        },
        readingLog = mockk {
            coEvery { getAll() } returns listOf(Sitting("10 /series/1", "/series/1/1", 5, 4, isRead = true))
        },
    )

    @Test
    fun `the backup holds the library and settings without logins or source settings`() = runTest {
        val buffer = Buffer()
        export.writeBackup(buffer)

        val reader = BackupReader(GzipSource(buffer).buffer(), ProtoBuf)
        reader.nextEntry() shouldBe true
        reader.readEntry().url shouldBe "/series/1"
        val metadata = reader.readMetadata()
        metadata.backupPreferences.map { it.key }.toSet() shouldBe SHARED_SETTINGS
        metadata.backupSourcePreferences.shouldBeEmpty()
        coVerify(exactly = 0) { val _ = sourceManager.getAll() }
    }

    @Test
    fun `a backup moves the hiatus records kept by id before reading the settings`() = runTest {
        backupCreator.write(Buffer(), LibraryExport.OPTIONS)

        coVerifyOrder {
            hiatusStore.moveLegacyRecords()
            val _ = preferenceStore.getAll()
        }
    }

    @Test
    fun `a backup that fails partway reads as cut off`() = runTest {
        every { mangaBackupCreator.invoke(any(), any()) } returns flow {
            emit(series)
            throw IOException("The database went away")
        }
        val buffer = Buffer()

        shouldThrow<IOException> { export.writeBackup(buffer) }

        shouldThrow<EOFException> { GzipSource(buffer).buffer().readByteArray() }
    }

    @Test
    fun `the json holds the library, settings and the fork's state without logins`() = runTest {
        val text = writeJson()
        val root = Json.parseToJsonElement(text).jsonObject

        val entry = root.getValue("series").jsonArray.single().jsonObject
        entry.getValue("title").jsonPrimitive.content shouldBe "Example Series"
        entry.getValue("chapters").jsonArray.single().jsonObject.getValue("read").jsonPrimitive.boolean shouldBe true
        val itadaki = entry.getValue("itadaki").jsonObject
        itadaki.getValue("hidden").jsonPrimitive.boolean shouldBe true
        itadaki.getValue("hiatus").jsonObject.getValue("manual").jsonPrimitive.boolean shouldBe true
        itadaki.getValue("statusPick").jsonObject.getValue("status").jsonPrimitive.content shouldBe "OnHold"
        val hiatusPeriod = itadaki.getValue("hiatusPeriods").jsonArray.single().jsonObject
        hiatusPeriod.getValue("untilMillis") shouldBe JsonPrimitive(2)
        val sitting = root.getValue("sittings").jsonArray.single().jsonObject
        sitting.getValue("chapter").jsonPrimitive.content shouldBe "/series/1/1"
        root.getValue("categories").jsonArray.single().jsonObject.getValue("name").jsonPrimitive.content shouldBe
            "Weekly"
        root.getValue("settings").jsonObject.keys shouldBe SHARED_SETTINGS
        text shouldNotContain "must-stay"
        entry.getValue("source") shouldBe JsonPrimitive("10")
        val tracking = entry.getValue("tracking").jsonArray.single().jsonObject
        tracking.getValue("libraryId") shouldBe JsonPrimitive(LARGE_ID.toString())
        tracking.getValue("mediaId") shouldBe JsonPrimitive(LARGE_ID.toString())
        root.getValue("sources").jsonArray.single().jsonObject.getValue("sourceId") shouldBe JsonPrimitive("10")
        root.getValue("categories").jsonArray.single().jsonObject.getValue("id") shouldBe JsonPrimitive("0")
        text shouldNotContain "__PRIVATE_"
        coVerify(exactly = 0) { val _ = sourceManager.getAll() }
    }

    @Test
    fun `the json of an empty library is still whole`() = runTest {
        library = emptyList()

        val root = Json.parseToJsonElement(writeJson()).jsonObject

        root.getValue("series").jsonArray.shouldBeEmpty()
        root.getValue("settings").jsonObject.keys shouldBe SHARED_SETTINGS
    }

    private suspend fun writeJson(): String {
        val buffer = Buffer()
        export.writeJson(buffer)
        return buffer.readUtf8()
    }

    private companion object {
        const val LARGE_ID = 2_499_283_573_021_220_255
        val SHARED_SETTINGS = setOf("use_biometric_lock", "pref_library_columns_portrait_key", "bandit_hidden_manga")
        val MARKED = HiatusRecord(1_800_000_000_000, fromReading = true, manual = true)
    }
}
