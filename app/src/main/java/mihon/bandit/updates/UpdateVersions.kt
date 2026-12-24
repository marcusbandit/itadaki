package mihon.bandit.updates

import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.updates.UpdatesItem
import mihon.bandit.chapter.ChapterState
import mihon.bandit.chapter.ScanlatorPreference
import mihon.bandit.chapter.VersionCandidates
import mihon.bandit.chapter.VersionPicker
import mihon.bandit.chapter.chapterState
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.manga.model.applyFilter
import tachiyomi.domain.updates.model.UpdatesWithRelations

/**
 * [this] with the versions of one chapter as one update, from when the first of them came, keeping only the chapters
 * whose state [keep] holds for. [candidates] holds every version of the listed chapters, older ones too, and a chapter
 * is read, started, bookmarked or downloaded when any of them is. [downloadStateOf] tells the download state of a
 * version that isn't listed, by its id, given the update listed for its chapter.
 */
internal fun List<UpdatesItem>.mergeVersions(
    candidates: VersionCandidates,
    keep: (ChapterState) -> Boolean = { true },
    downloadStateOf: (listed: UpdatesWithRelations, versionId: Long) -> Download.State = { _, _ ->
        Download.State.NOT_DOWNLOADED
    },
): List<UpdatesItem> {
    val versionsById = candidates.versions.associateBy { it.key.id }
    val chaptersBySeries = candidates.chaptersBySeries()
    val chapterOf = chaptersBySeries.values.flatten()
        .flatMap { chapter -> chapter.map { it.key.id to chapter } }
        .toMap()
    val preferences = chaptersBySeries.mapValues { (_, chapters) -> ScanlatorPreference(chapters) }
    val picker = VersionPicker<UpdatesItem>(
        version = { versionsById.getValue(it.update.chapterId) },
        isDownloaded = { it.downloadStateProvider() == Download.State.DOWNLOADED },
        isQueued = { it.downloadStateProvider() in Queued },
    )

    return groupBy { item -> chapterOf[item.update.chapterId]?.first()?.key?.id ?: item.update.chapterId }
        .values
        .mapNotNull { items ->
            val chapter = chapterOf[items.first().update.chapterId]
            if (chapter == null || chapter.size == 1) {
                return@mapNotNull items.single().takeIf { keep(it.ownState()) }
            }
            val listedById = items.associateBy { it.update.chapterId }
            // A filter may leave out the version that has the download
            val downloadStates = chapter.associate { version ->
                val versionId = version.key.id
                val listedState = listedById[versionId]?.downloadStateProvider?.invoke()
                versionId to (listedState ?: downloadStateOf(items.first().update, versionId))
            }
            val state = chapter.chapterState(
                downloaded = Download.State.DOWNLOADED in downloadStates.values,
                queued = downloadStates.values.any { it in Queued },
            )
            if (!keep(state)) return@mapNotNull null
            val lead = picker.pickLead(items, preferences.getValue(items.first().update.mangaId), keep = keep)
            val shownDownloadId = shownDownload(lead.update.chapterId, downloadStates)
            val shownDownloadState = downloadStates.getValue(shownDownloadId)
            lead.copy(
                update = lead.update.copy(
                    read = state.read,
                    bookmark = state.bookmark,
                    dateFetch = items.minOf { it.update.dateFetch },
                ),
                downloadStateProvider = { shownDownloadState },
                otherVersionIds = chapter.map { it.key.id }.filter { it != lead.update.chapterId },
                downloadChapterId = shownDownloadId,
            )
        }
        .sortedByDescending { it.update.dateFetch }
}

/**
 * The version whose download a chapter shows: the one with [leadId], unless only another version is downloaded, or
 * else queued. Then that copy can be deleted or its download followed and cancelled, and no second one is fetched.
 */
private fun shownDownload(leadId: Long, downloadStates: Map</* Chapter */ Long, Download.State>): Long {
    if (downloadStates.getValue(leadId) !in NotThere) return leadId
    val downloaded = downloadStates.entries.firstOrNull { it.value == Download.State.DOWNLOADED }
    val queued = downloadStates.entries.firstOrNull { it.value in Queued }
    return (downloaded ?: queued)?.key ?: leadId
}

/** Updates' chapter filters, judged on all of a chapter's versions. */
internal fun updatesFilter(
    unread: TriState,
    started: TriState,
    bookmarked: TriState,
    downloaded: TriState,
): (ChapterState) -> Boolean = { state ->
    applyFilter(unread) { !state.read } &&
        // Not started means unread too, as in the query
        applyFilter(started) { state.started } &&
        (started != TriState.ENABLED_NOT || !state.read) &&
        applyFilter(bookmarked) { state.bookmark } &&
        applyFilter(downloaded) { state.downloaded }
}

private fun UpdatesItem.ownState(): ChapterState {
    val downloadState = downloadStateProvider()
    return ChapterState(
        read = update.read,
        started = !update.read && update.lastPageRead > 0,
        bookmark = update.bookmark,
        downloaded = downloadState == Download.State.DOWNLOADED,
        queued = downloadState in Queued,
    )
}

private val Queued = setOf(Download.State.QUEUE, Download.State.DOWNLOADING)

private val NotThere = setOf(Download.State.NOT_DOWNLOADED, Download.State.ERROR)
