package mihon.bandit.updates

import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.updates.UpdatesItem
import mihon.bandit.chapter.ChapterVersion
import mihon.bandit.chapter.ScanlatorPreference
import mihon.bandit.chapter.groupVersions
import mihon.bandit.chapter.leadVersion

/**
 * [this] with the versions of one chapter as one update: the version to show, read when any version is, from when the
 * first of them came. [versions] holds every version of the listed chapters, older ones too.
 */
internal fun List<UpdatesItem>.mergeVersions(versions: List<ChapterVersion>): List<UpdatesItem> {
    if (versions.isEmpty()) return this
    val versionsById = versions.associateBy { it.key.id }
    val chaptersBySeries = versions.groupBy { it.mangaId }.mapValues { (_, seriesVersions) ->
        seriesVersions.groupVersions { it.key }
    }
    val chapterOf = chaptersBySeries.values.flatten()
        .flatMap { chapter -> chapter.map { it.key.id to chapter } }
        .toMap()
    val preferences = chaptersBySeries.mapValues { (_, chapters) -> ScanlatorPreference(chapters) }

    return groupBy { item -> chapterOf[item.update.chapterId]?.first()?.key?.id ?: item.update.chapterId }
        .values
        .map { items ->
            val chapter = chapterOf[items.first().update.chapterId]
            if (chapter == null || chapter.size == 1) return@map items.single()
            val lead = items.leadVersion(
                version = { versionsById.getValue(it.update.chapterId) },
                preference = preferences.getValue(items.first().update.mangaId),
                isDownloaded = { it.downloadStateProvider() == Download.State.DOWNLOADED },
            )
            lead.copy(
                update = lead.update.copy(
                    read = chapter.any { it.read },
                    bookmark = items.any { it.update.bookmark },
                    dateFetch = items.minOf { it.update.dateFetch },
                ),
                otherVersionIds = chapter.map { it.key.id }.filter { it != lead.update.chapterId },
            )
        }
        .sortedByDescending { it.update.dateFetch }
}
