package mihon.bandit.library

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.MangaUpdate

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
        deserializer = { value ->
            runCatching { json.decodeFromString<Map<String, HiatusRecord>>(value) }.getOrDefault(emptyMap())
        },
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

    fun changes(): Flow<Map</* Key */ String, HiatusRecord>> = preference.changes().onStart { moveLegacyRecords() }

    /** Replaces the records with [transform] of the current ones, one caller at a time so no change is lost. */
    suspend fun update(transform: (Map<String, HiatusRecord>) -> Map<String, HiatusRecord>) {
        moveLegacyRecords()
        write(transform)
    }

    /**
     * Forgets the records of the series [updates] take out of the library, so one added back later starts afresh.
     * Only the reader takes series out this way; a restore doesn't.
     */
    suspend fun onUpdate(updates: List<MangaUpdate>) {
        val removedKeys = updates
            .filter { it.isSet(MangaUpdate::favoriteAt) && it.favoriteAt == null }
            .mapNotNullTo(HashSet()) { update -> getManga.await(update.id)?.let(::seriesKey) }
        if (removedKeys.isNotEmpty()) update { it - removedKeys }
    }

    @Synchronized
    private fun write(transform: (Map<String, HiatusRecord>) -> Map<String, HiatusRecord>) {
        val current = preference.get()
        val updated = transform(current)
        if (updated != current) preference.set(updated)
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
    }
}
