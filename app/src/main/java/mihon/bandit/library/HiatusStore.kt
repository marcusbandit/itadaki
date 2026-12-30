package mihon.bandit.library

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
import kotlin.time.Clock

/**
 * The [HiatusRecord]s by [seriesKey]. They're kept in a preference that goes into backups, so they still hold after a
 * restore gives series new ids, rather than in the database, so the fork adds no migration that could clash with
 * upstream's.
 */
@Inject
@SingleIn(AppScope::class)
class HiatusStore(
    preferenceStore: PreferenceStore,
    private val json: Json,
    private val getManga: GetManga,
) {

    private val preference: Preference<Map<String, HiatusRecord>> = preferenceStore.getObjectFromString(
        key = KEY,
        defaultValue = emptyMap(),
        serializer = { json.encodeToString(it) },
        deserializer = ::decode,
    )

    /** The hiatuses that are over, which their records don't outlive. */
    private val periods: Preference<Map<String, List<HiatusPeriod>>> = preferenceStore.getObjectFromString(
        key = PERIODS_KEY,
        defaultValue = emptyMap(),
        serializer = { json.encodeToString(it) },
        deserializer = ::decodePeriods,
    )

    /** Where the records were kept by manga id, as app state that backups leave out, before they moved. */
    private val legacyPreference: Preference<Map<Long, HiatusRecord>> = preferenceStore.getObjectFromString(
        key = Preference.appStateKey("bandit_hiatus_records"),
        defaultValue = emptyMap(),
        serializer = { json.encodeToString(it) },
        deserializer = { runCatching { json.decodeFromString<Map<Long, HiatusRecord>>(it) }.getOrDefault(emptyMap()) },
    )

    private val moveMutex = Mutex()

    @Volatile
    private var moveTried = false

    suspend fun get(): Map</* Key */ String, HiatusRecord> {
        moveLegacyRecords()
        return preference.get()
    }

    fun getPeriods(): Map</* Key */ String, List<HiatusPeriod>> = periods.get()

    fun periodChanges(): Flow<Map</* Key */ String, List<HiatusPeriod>>> = periods.changes()

    fun changes(): Flow<Map</* Key */ String, HiatusRecord>> = preference.changes().onStart { moveLegacyRecords() }

    /** Replaces the records with [transform] of the current ones, one caller at a time so no change is lost. */
    suspend fun update(transform: (Map<String, HiatusRecord>) -> Map<String, HiatusRecord>) {
        moveLegacyRecords()
        write(transform)
    }

    /**
     * Forgets the records and periods of the series [updates] take out of the library, so one added back later starts
     * afresh. Only the reader takes series out this way; a restore doesn't.
     */
    suspend fun onUpdate(updates: List<MangaUpdate>) {
        val removedKeys = updates
            .filter { it.isSet(MangaUpdate::favoriteAt) && it.favoriteAt == null }
            .mapNotNullTo(HashSet()) { update -> getManga.await(update.id)?.let(::seriesKey) }
        if (removedKeys.isEmpty()) return
        update { it - removedKeys }
        writePeriods { it - removedKeys }
    }

    /**
     * Carries the record and periods of [from] over to [to] when a series moves to another source. The record counts
     * from now, or the chapters the move has just fetched would end it, so the time before becomes a period.
     */
    suspend fun onMigrate(from: Manga, to: Manga) {
        val fromKey = seriesKey(from)
        val toKey = seriesKey(to)
        val record = get()[fromKey]
        val carriedPeriods = getPeriods().filterKeys { it == fromKey }.mapKeys { toKey }
        if (record == null) {
            writePeriods { it.mergedWith(carriedPeriods) }
            return
        }
        val now = Clock.System.now()
        val soFar = endedHiatuses(current = mapOf(toKey to record), updated = emptyMap(), now = now)
        update { it + (toKey to record.copy(sinceMillis = now.toEpochMilliseconds())) }
        writePeriods { it.mergedWith(carriedPeriods).mergedWith(soFar) }
    }

    /**
     * Adds the records and periods among the restored [preferences] to the current ones and returns the other
     * preferences. A restore would otherwise replace them, losing the marks made since the backup. The current records
     * win.
     */
    suspend fun takeRestored(preferences: List<BackupPreference>): List<BackupPreference> {
        val (restored, others) = preferences.partition { it.key == KEY || it.key == PERIODS_KEY }
        val restoredRecords = restored
            .filter { it.key == KEY }
            .mapNotNull { (it.value as? StringPreferenceValue)?.value }
            .flatMap { value -> decode(value).entries }
            .associate { it.toPair() }
        if (restoredRecords.isNotEmpty()) update { current -> restoredRecords + current }
        restored
            .filter { it.key == PERIODS_KEY }
            .mapNotNull { (it.value as? StringPreferenceValue)?.value }
            .forEach { value -> writePeriods { it.mergedWith(decodePeriods(value)) } }
        return others
    }

    private fun decode(value: String): Map<String, HiatusRecord> {
        return runCatching { json.decodeFromString<Map<String, HiatusRecord>>(value) }.getOrDefault(emptyMap())
    }

    @Synchronized
    private fun write(transform: (Map<String, HiatusRecord>) -> Map<String, HiatusRecord>) {
        val current = preference.get()
        val updated = transform(current)
        if (updated == current) return
        writePeriods { it.mergedWith(endedHiatuses(current, updated, Clock.System.now())) }
        preference.set(updated)
    }

    private fun decodePeriods(value: String): Map<String, List<HiatusPeriod>> {
        return runCatching { json.decodeFromString<Map<String, List<HiatusPeriod>>>(value) }.getOrDefault(emptyMap())
    }

    @Synchronized
    private fun writePeriods(transform: (Map<String, List<HiatusPeriod>>) -> Map<String, List<HiatusPeriod>>) {
        val current = periods.get()
        val updated = transform(current)
        if (updated != current) periods.set(updated)
    }

    /**
     * Moves the records kept by manga id, once per launch until none are left. A record whose series can't be found
     * stays where it was for the next launch, and one the new place already has gives way to it.
     */
    suspend fun moveLegacyRecords() {
        if (moveTried) return
        moveMutex.withLock {
            if (moveTried) return
            if (legacyPreference.isSet()) {
                val legacy = legacyPreference.get()
                val found = legacy.mapNotNull { (id, record) ->
                    getManga.await(id)?.let { manga -> id to (seriesKey(manga) to record) }
                }
                    .toMap()
                write { current -> found.values.toMap() + current }
                val left = legacy - found.keys
                if (left.isEmpty()) legacyPreference.delete() else legacyPreference.set(left)
            }
            moveTried = true
        }
    }

    companion object {
        const val KEY = "bandit_hiatus"
        const val PERIODS_KEY = "bandit_hiatus_periods"
    }
}
