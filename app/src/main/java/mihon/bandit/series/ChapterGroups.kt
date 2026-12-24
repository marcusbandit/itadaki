package mihon.bandit.series

import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.manga.ChapterList
import mihon.bandit.chapter.ScanlatorPreference
import mihon.bandit.chapter.asVersion
import mihon.bandit.chapter.groupVersions
import mihon.bandit.chapter.leadVersion
import mihon.bandit.chapter.versionKey
import tachiyomi.domain.chapter.model.Chapter

/**
 * Every version of a series' chapters as one item per chapter, led by the version to show and holding the others, in
 * the order of the list. A version that [matches] leads before any other.
 */
internal fun List<ChapterList.Item>.groupedByChapter(
    matches: (ChapterList.Item) -> Boolean = { true },
): List<ChapterList.Item> {
    val chapters = groupVersions { it.chapter.versionKey }
    if (chapters.size == size) return this
    val preference = ScanlatorPreference(chapters.map { versions -> versions.map { it.chapter.asVersion() } })
    return chapters.map { versions ->
        if (versions.size == 1) return@map versions.single()
        val lead = versions.leadVersion(
            version = { it.chapter.asVersion() },
            preference = preference,
            isDownloaded = { it.isDownloaded },
            matches = matches,
        )
        lead.copy(otherVersions = versions.filter { it !== lead }.sortedBy { it.chapter.sourceOrder })
    }
}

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
 * What downloading a selection queues: of a chapter, the version it shows, unless a version is downloaded or queued
 * already; a version picked on its own as it is.
 */
internal fun List<ChapterList.Item>.toDownload(): List<ChapterList.Item> {
    return filter { it.otherVersions.isEmpty() || it.isNoneQueuedOrDownloaded }
        .map { it.copy(otherVersions = emptyList()) }
}

/** Whether marking these unread would change anything. */
internal val List<ChapterList.Item>.hasProgress: Boolean
    get() = any { item -> item.versions.any { it.chapter.read || it.chapter.lastPageRead > 0 } }
