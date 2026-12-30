package mihon.bandit.library

import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** A hiatus that is over, from when its [HiatusRecord] began until it was seen to end. */
@Serializable
data class HiatusPeriod(val fromMillis: Long, val untilMillis: Long)

/**
 * The hiatuses that end at [now] when the records go from [current] to [updated], by [seriesKey]. One that starts over,
 * as when the reader marks a series that is already on one, ends as well, since its record forgets when it began.
 */
internal fun endedHiatuses(
    current: Map</* Key */ String, HiatusRecord>,
    updated: Map</* Key */ String, HiatusRecord>,
    now: Instant,
): Map<String, List<HiatusPeriod>> {
    return current
        .filterValues { !it.keptOut }
        .filter { (key, record) ->
            val next = updated[key]
            next == null || next.keptOut || next.sinceMillis != record.sinceMillis
        }
        .mapValues { (_, record) -> listOf(HiatusPeriod(record.sinceMillis, now.toEpochMilliseconds())) }
}

/** The periods of both by [seriesKey], in order and each once. */
internal fun Map<String, List<HiatusPeriod>>.mergedWith(
    other: Map<String, List<HiatusPeriod>>,
): Map<String, List<HiatusPeriod>> {
    return (keys + other.keys).associateWith { key ->
        (this[key].orEmpty() + other[key].orEmpty()).distinct().sortedBy { it.fromMillis }
    }
}
