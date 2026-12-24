package mihon.bandit.series

import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.manga.ChapterList
import mihon.bandit.chapter.ChapterState
import mihon.bandit.chapter.VersionPicker
import mihon.bandit.chapter.asVersion
import tachiyomi.domain.chapter.model.Chapter

/**
 * Every version of a series' chapters as one item per chapter, in the order of the list, led by the version to show and
 * holding the others. Only the chapters whose state [keep] holds for stay.
 */
internal fun List<ChapterList.Item>.groupedByChapter(
    keep: (ChapterState) -> Boolean = { true },
): List<ChapterList.Item> {
    return itemPicker.chapters(this, keep = keep).map { chapter ->
        val others = chapter.versions.filter { it !== chapter.lead }
        if (others.isEmpty()) return@map chapter.lead
        chapter.lead.copy(otherVersions = others.sortedBy { it.chapter.sourceOrder })
    }
}

private val itemPicker = VersionPicker<ChapterList.Item>(
    version = { it.chapter.asVersion() },
    isDownloaded = { it.isDownloaded },
    isQueued = { it.downloadState == Download.State.QUEUE || it.downloadState == Download.State.DOWNLOADING },
)

/** The first unread chapter in reading order, which runs from the end of the list when it's [descending]. */
internal fun List<ChapterList.Item>.nextUnread(descending: Boolean): ChapterList.Item? {
    return if (descending) findLast { !it.read } else find { !it.read }
}

/**
 * What is selected: a chapter as a whole when all its versions are, otherwise the versions picked on their own, each
 * without the others.
 */
internal fun List<ChapterList.Item>.selectedVersions(): List<ChapterList.Item> {
    return flatMap { chapter ->
        val selected = chapter.versions.filter { it.selected }
        if (selected.size == chapter.versions.size) {
            listOf(chapter)
        } else {
            selected.map { it.copy(otherVersions = emptyList()) }
        }
    }
}

/** Every version these items stand for. */
internal fun List<ChapterList.Item>.versionChapters(): List<Chapter> {
    return flatMap { item -> item.versions.map { it.chapter } }
}

internal val ChapterList.Item.isNoneQueuedOrDownloaded: Boolean
    get() = versions.all { it.downloadState == Download.State.NOT_DOWNLOADED }

/**
 * What downloading a selection queues: of a chapter, the version it shows, or the one that failed to download, unless a
 * version is downloaded or on its way; a version picked on its own as it is.
 */
internal fun List<ChapterList.Item>.toDownload(): List<ChapterList.Item> {
    return mapNotNull { item ->
        val version = when {
            item.otherVersions.isEmpty() -> item
            item.versions.any { it.downloadState in QueuedOrDownloaded } -> null
            else -> item.versions.find { it.downloadState == Download.State.ERROR } ?: item
        }
        version?.copy(otherVersions = emptyList())
    }
}

private val QueuedOrDownloaded = setOf(Download.State.QUEUE, Download.State.DOWNLOADING, Download.State.DOWNLOADED)

/** Whether marking these unread would change anything. */
internal val List<ChapterList.Item>.hasProgress: Boolean
    get() = any { item -> item.versions.any { it.chapter.read || it.chapter.lastPageRead > 0 } }
