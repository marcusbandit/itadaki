package mihon.bandit.export

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupExtensionStore
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupSource
import eu.kanade.tachiyomi.data.backup.models.BooleanPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.FloatPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.IntPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.LongPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.PreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringSetPreferenceValue
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import mihon.bandit.hidden.HiddenManga
import mihon.bandit.library.HiatusPeriod
import mihon.bandit.library.HiatusRecord
import mihon.bandit.library.HiatusStore
import mihon.bandit.library.ReadingLog
import mihon.bandit.library.Sitting
import mihon.bandit.library.StatusPick
import mihon.bandit.library.StatusPicks
import mihon.bandit.library.seriesKey
import okio.Sink
import okio.buffer
import okio.gzip

/**
 * The library as a backup the app restores, or as the same content in JSON with the fork's own state of each series.
 *
 * Both leave out private settings, which hold tracker logins, and source settings, where extensions keep usernames,
 * passwords, tokens and cookies under keys of their own choosing that can't be told apart from the rest.
 */
@Inject
class LibraryExport(
    private val backupCreatorFactory: BackupCreator.Factory,
    private val hiatusStore: HiatusStore,
    private val hiddenManga: HiddenManga,
    private val statusPicks: StatusPicks,
    private val readingLog: ReadingLog,
) {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    /**
     * Writes a gzipped backup, as the app's own files are, to [sink] and closes it. One that fails partway is left
     * without the gzip trailer, so it reads as cut off rather than as a smaller backup.
     */
    suspend fun writeBackup(sink: Sink) {
        val out = sink.gzip().buffer()
        try {
            backupCreatorFactory.create(isAutoBackup = false).write(out, OPTIONS)
        } catch (e: Throwable) {
            sink.close()
            throw e
        }
        out.close()
    }

    /** Writes the JSON to [sink] one series at a time and closes it. */
    suspend fun writeJson(sink: Sink) {
        val hiatusRecords = hiatusStore.get()
        val hiatusPeriods = hiatusStore.getPeriods()
        val picks = statusPicks.getAll()
        sink.buffer().use { out ->
            out.writeUtf8("{\n$INDENT\"series\": [")
            var isFirst = true
            val metadata = backupCreatorFactory.create(isAutoBackup = false).create(OPTIONS) { manga ->
                out.writeUtf8(if (isFirst) "\n" else ",\n")
                isFirst = false
                val entry = series(manga, hiatusRecords, hiatusPeriods, picks)
                out.writeUtf8(json.encodeToString(JsonObject.serializer(), entry).prependIndent(INDENT.repeat(2)))
            }
            out.writeUtf8(if (isFirst) "]," else "\n$INDENT],")
            // The rest of the object after the series, without its opening brace
            val rest = rest(metadata, readingLog.getAll())
            out.writeUtf8(json.encodeToString(JsonObject.serializer(), rest).removePrefix("{"))
            out.writeUtf8("\n")
        }
    }

    private fun series(
        manga: BackupManga,
        hiatusRecords: Map<String, HiatusRecord>,
        hiatusPeriods: Map<String, List<HiatusPeriod>>,
        picks: Map<String, StatusPick>,
    ): JsonObject {
        val key = seriesKey(manga.source, manga.url)
        val hiatus = hiatusRecords[key]?.let { json.encodeToJsonElement(HiatusRecord.serializer(), it) }
        val pick = picks[key]?.let { json.encodeToJsonElement(StatusPick.serializer(), it) }
        val itadaki = buildJsonObject {
            put("hidden", hiddenManga.isHidden(manga.source, manga.url))
            put("hiatus", hiatus ?: JsonNull)
            put("hiatusPeriods", encode(HiatusPeriod.serializer(), hiatusPeriods[key].orEmpty()))
            put("statusPick", pick ?: JsonNull)
        }
        val fields = json.encodeToJsonElement(BackupManga.serializer(), manga).jsonObject.withStringIds("source")
        val tracking = fields.getValue("tracking").withStringIds("libraryId", "mediaId")
        return JsonObject(fields + ("tracking" to tracking) + ("itadaki" to itadaki))
    }

    private fun rest(metadata: Backup, sittings: List<Sitting>) = buildJsonObject {
        put("categories", encode(BackupCategory.serializer(), metadata.backupCategories).withStringIds("id"))
        put("sources", encode(BackupSource.serializer(), metadata.backupSources).withStringIds("sourceId"))
        put("settings", JsonObject(metadata.backupPreferences.associate { it.key to it.value.toJson() }))
        put("extensionStores", encode(BackupExtensionStore.serializer(), metadata.backupExtensionStores))
        put("sittings", encode(Sitting.serializer(), sittings))
    }

    private fun <T> encode(serializer: KSerializer<T>, items: List<T>): JsonElement {
        return json.encodeToJsonElement(ListSerializer(serializer), items)
    }

    /** This object with its [names] written as strings, as many JSON readers round 64-bit numbers. */
    private fun JsonObject.withStringIds(vararg names: String): JsonObject {
        return JsonObject(
            mapValues { (name, value) ->
                if (name in names && value is JsonPrimitive && !value.isString) JsonPrimitive(value.content) else value
            },
        )
    }

    /** This list of objects with their [names] written as strings. */
    private fun JsonElement.withStringIds(vararg names: String): JsonArray {
        return JsonArray(jsonArray.map { it.jsonObject.withStringIds(*names) })
    }

    private fun PreferenceValue.toJson(): JsonElement = when (this) {
        is IntPreferenceValue -> JsonPrimitive(value)
        is LongPreferenceValue -> JsonPrimitive(value)
        is FloatPreferenceValue -> JsonPrimitive(value)
        is StringPreferenceValue -> JsonPrimitive(value)
        is BooleanPreferenceValue -> JsonPrimitive(value)
        is StringSetPreferenceValue -> JsonArray(value.sorted().map(::JsonPrimitive))
    }

    companion object {
        val OPTIONS = BackupOptions(sourceSettings = false, privateSettings = false)

        private const val INDENT = "    "
    }
}
