package mihon.bandit.reader

import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.serialization.Serializable

/**
 * Which pages of a chapter were on screen.
 *
 * @property count how many different ones, where of a double page only one counts.
 * @property first the index of the earliest one.
 * @property last the index of the furthest one.
 * @property total how many the chapter has.
 */
@Serializable
data class PageSpan(val count: Int, val first: Int, val last: Int, val total: Int)

/**
 * The pages shown since a chapter's last sitting. They're kept by chapter, since the first page of the next one shows
 * before the sitting of the one before it is over.
 */
class SeenPages {

    private class Seen(val total: Int, val indexes: MutableSet<Int> = HashSet())

    private val seenByChapter = HashMap</* Chapter */ Long, Seen>()

    fun add(page: ReaderPage) {
        val total = page.chapter.pages?.size ?: return
        add(page.chapter.chapter.id, page.index, total)
    }

    @Synchronized
    fun add(chapterId: Long, index: Int, total: Int) {
        seenByChapter.getOrPut(chapterId) { Seen(total) }.indexes += index
    }

    /** The pages seen of the chapter, which start over from here. Null when none were. */
    @Synchronized
    fun take(chapterId: Long): PageSpan? {
        val seen = seenByChapter.remove(chapterId) ?: return null
        return PageSpan(seen.indexes.size, seen.indexes.min(), seen.indexes.max(), seen.total)
    }
}
