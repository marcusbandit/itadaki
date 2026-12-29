package mihon.bandit.chapter

import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class ChapterVersionsTest {

    private var nextId = 1L

    private fun chapter(
        number: String?,
        scanlator: String? = null,
        order: Long = nextId,
        volume: String? = null,
        language: String? = null,
        read: Boolean = false,
        lastPageRead: Int = 0,
        scanlators: List<String> = listOfNotNull(scanlator),
    ): Chapter {
        val id = nextId++
        return Chapter.create().copy(
            id = id,
            mangaId = 1,
            name = "Chapter $number",
            number = number,
            volume = volume,
            language = language,
            scanlators = scanlators,
            sourceOrder = order,
            read = read,
            lastPageRead = lastPageRead,
        )
    }

    private fun List<List<Chapter>>.ids() = map { versions -> versions.map { it.id } }

    @Nested
    inner class Grouping {

        @Test
        fun `different scanlators with the same number are one chapter`() {
            val harbor = chapter("60", "Harbor")
            val vellum = chapter("60", "Vellum")
            val tidal = chapter("60", "Tidal")

            listOf(harbor, vellum, tidal).groupVersions().ids() shouldBe listOf(listOf(harbor.id, vellum.id, tidal.id))
        }

        @Test
        fun `one scanlator with a number twice has two chapters`() {
            val seasonTwo = chapter("5", "Harbor")
            val seasonOne = chapter("5", "Harbor")

            listOf(seasonTwo, seasonOne).groupVersions().ids() shouldBe
                listOf(listOf(seasonTwo.id), listOf(seasonOne.id))
        }

        @Test
        fun `two entries without a scanlator are two chapters`() {
            val first = chapter("5")
            val second = chapter("5")
            val blank = chapter("5", scanlators = listOf(" "))

            listOf(first, second, blank).groupVersions().size shouldBe 3
        }

        @Test
        fun `an entry without a scanlator is a version of one with a scanlator`() {
            val unnamed = chapter("5")
            val harbor = chapter("5", "Harbor")

            listOf(unnamed, harbor).groupVersions().ids() shouldBe listOf(listOf(unnamed.id, harbor.id))
        }

        @Test
        fun `entries without a known number are never versions`() {
            val chapters = listOf(
                chapter(null, "Harbor"),
                chapter(null, "Vellum"),
                chapter(Chapter.NAN, "Harbor"),
                chapter(Chapter.NAN, "Vellum"),
                chapter("-1", "Harbor"),
                chapter("-1", "Vellum"),
            )

            chapters.groupVersions().size shouldBe 6
        }

        @Test
        fun `different numbers are different chapters`() {
            val five = chapter("5", "Harbor")
            val fiveAndAHalf = chapter("5.5", "Vellum")
            val fivePointZero = chapter("5.0", "Tidal")

            listOf(five, fiveAndAHalf, fivePointZero).groupVersions().ids() shouldBe
                listOf(listOf(five.id, fivePointZero.id), listOf(fiveAndAHalf.id))
        }

        @Test
        fun `a letter suffix counts as its number`() {
            val lettered = chapter("10a", "Harbor")
            val decimal = chapter("10.1", "Vellum")

            listOf(lettered, decimal).groupVersions().size shouldBe 1
        }

        @Test
        fun `known volumes must agree`() {
            val volumeOne = chapter("1", "Harbor", volume = "1")
            val volumeTwo = chapter("1", "Vellum", volume = "2")
            val noVolume = chapter("1", "Tidal")
            val unknownVolume = chapter("1", "Ember", volume = Chapter.NAN)
            val sameVolume = chapter("1", "Quill", volume = "01")

            // The ones without a volume go with the nearest, volume two
            listOf(volumeOne, volumeTwo, noVolume, unknownVolume, sameVolume).groupVersions().ids() shouldBe listOf(
                listOf(volumeOne.id, sameVolume.id),
                listOf(volumeTwo.id, noVolume.id, unknownVolume.id),
            )
        }

        @Test
        fun `a version agrees with the volume the chapter already has`() {
            val volumeThree = chapter("12", "Harbor", order = 0, volume = "3")
            val noVolume = chapter("12", "Vellum", order = 1)
            val volumeTwo = chapter("12", "Tidal", order = 2, volume = "2")

            listOf(volumeThree, noVolume, volumeTwo).groupVersions().ids() shouldBe
                listOf(listOf(volumeThree.id, noVolume.id), listOf(volumeTwo.id))
        }

        @Test
        fun `known languages must agree`() {
            val english = chapter("3", "Harbor", language = "en")
            val spanish = chapter("3", "Vellum", language = "es")
            val unknown = chapter("3", "Tidal")
            val alsoEnglish = chapter("3", "Ember", language = "EN")

            listOf(english, spanish, unknown, alsoEnglish).groupVersions().ids() shouldBe listOf(
                listOf(english.id, alsoEnglish.id),
                listOf(spanish.id, unknown.id),
            )
        }

        @Test
        fun `joint releases are versions only when they share no scanlator`() {
            val joint = chapter("7", scanlators = listOf("Harbor", "Vellum"))
            val harbor = chapter("7", "Harbor")
            val tidal = chapter("7", "Tidal")

            listOf(joint, harbor, tidal).groupVersions().ids() shouldBe
                listOf(listOf(joint.id), listOf(harbor.id, tidal.id))
        }

        @Test
        fun `scanlator names are compared regardless of case and spaces`() {
            val first = chapter("8", "Harbor")
            val second = chapter("8", " harbor ")

            listOf(first, second).groupVersions().size shouldBe 2
        }

        @Test
        fun `repeated numbers pair up by source order`() {
            val harborNew = chapter("5", "Harbor", order = 0)
            val vellumNew = chapter("5", "Vellum", order = 1)
            val harborOld = chapter("5", "Harbor", order = 10)
            val vellumOld = chapter("5", "Vellum", order = 11)

            listOf(harborOld, vellumNew, harborNew, vellumOld).groupVersions().ids() shouldBe listOf(
                listOf(harborOld.id, vellumOld.id),
                listOf(vellumNew.id, harborNew.id),
            )
        }

        @Test
        fun `a scanlator with the number once goes with the nearest of the others`() {
            val harborNew = chapter("5", "Harbor", order = 0)
            val harborOld = chapter("5", "Harbor", order = 1)
            val vellum = chapter("5", "Vellum", order = 2)
            val tidal = chapter("5", "Tidal", order = 3)

            listOf(harborNew, harborOld, vellum, tidal).groupVersions().ids() shouldBe
                listOf(listOf(harborNew.id), listOf(harborOld.id, vellum.id, tidal.id))
        }

        /** A series listed newest first: [newSeason] above [oldSeason], each from its highest number down. */
        private fun seasons(
            oldSeason: List<Pair<Int, List<String>>>,
            newSeason: List<Pair<Int, List<String>>>,
        ): Pair<List<Chapter>, List<Chapter>> {
            var order = 0L
            fun season(
                numbers: List<Pair<Int, List<String>>>,
                read: Boolean,
            ) = numbers.flatMap { (number, scanlators) ->
                scanlators.map { chapter(number.toString(), it, order = order++, read = read) }
            }
            val new = season(newSeason, read = false)
            val old = season(oldSeason, read = true)
            return new to old
        }

        @Test
        fun `a new season's chapter stays apart from the old season's with the same number`() {
            val (newSeason, oldSeason) = seasons(
                oldSeason = (8 downTo 1).map { it to listOf("Harbor", "Vellum") },
                newSeason = (5 downTo 1).map { it to listOf("Harbor") },
            )

            val chapters = (newSeason + oldSeason).groupVersions()

            newSeason.forEach { chapter -> chapters.single { chapter in it } shouldBe listOf(chapter) }
            oldSeason.chunked(2).forEach { (harbor, vellum) -> chapters shouldContain listOf(harbor, vellum) }
        }

        @Test
        fun `a new season by another scanlator stays apart from the old season`() {
            val (newSeason, oldSeason) = seasons(
                oldSeason = (8 downTo 1).map { it to listOf("Harbor") },
                newSeason = (3 downTo 1).map { it to listOf("Vellum") },
            )

            val chapters = (newSeason + oldSeason).groupVersions()

            newSeason.filter { it.chapterNumber > 1 }.forEach { chapter ->
                chapters.single { chapter in it } shouldBe listOf(chapter)
            }
        }

        @Test
        fun `chapters both seasons have pair up within their season`() {
            val (newSeason, oldSeason) = seasons(
                oldSeason = (8 downTo 1).map { it to listOf("Harbor", "Vellum") },
                newSeason = (5 downTo 1).map { it to listOf("Vellum", "Harbor") },
            )

            val chapters = (newSeason + oldSeason).groupVersions()

            (newSeason.chunked(2) + oldSeason.chunked(2)).forEach { versions -> chapters shouldContain versions }
        }

        @Test
        fun `a late version listed among newer chapters is a version`() {
            val late = chapter("60", "Vellum", order = 0)
            val newer = chapter("61", "Harbor", order = 1)
            val harbor = chapter("60", "Harbor", order = 2)
            val older = chapter("59", "Harbor", order = 3)

            listOf(late, newer, harbor, older).groupVersions().ids() shouldBe
                listOf(listOf(late.id, harbor.id), listOf(newer.id), listOf(older.id))
        }

        @Test
        fun `versions the source lists at the same place are a chapter`() {
            val harbor = chapter("58", "Harbor", order = 0)
            val vellum = chapter("58", "Vellum", order = 0)
            val earlier = chapter("57", "Harbor", order = 1)

            listOf(harbor, vellum, earlier).groupVersions().size shouldBe 2
        }

        @Test
        fun `the same entries group the same way in any order`() {
            val chapters = listOf(
                chapter("1", "Harbor"),
                chapter("1", "Vellum"),
                chapter("2", "Harbor"),
                chapter("2", "Harbor"),
                chapter("2", "Tidal"),
                chapter("3"),
                chapter("3"),
                chapter(null, "Vellum"),
            )
            val expected = chapters.groupVersions().map { it.toSet() }

            listOf(chapters.reversed(), chapters.shuffled(kotlin.random.Random(4)), chapters.sortedBy { it.name })
                .forEach { order -> order.groupVersions().map { it.toSet() } shouldContainExactlyInAnyOrder expected }
        }

        @Test
        fun `chapters stand where their first version does`() {
            val tenHarbor = chapter("10", "Harbor")
            val nine = chapter("9", "Harbor")
            val tenVellum = chapter("10", "Vellum")
            val unnumbered = chapter(null)

            listOf(nine, tenVellum, unnumbered, tenHarbor).groupVersions().ids() shouldBe listOf(
                listOf(nine.id),
                listOf(tenVellum.id, tenHarbor.id),
                listOf(unnumbered.id),
            )
        }
    }

    @Nested
    inner class Preference {

        @Test
        fun `a scanlator picked when there was a choice comes first`() {
            val chapters = listOf(
                chapter("1", "Harbor"),
                chapter("1", "Vellum", read = true, lastPageRead = 20),
                chapter("2", "Harbor"),
                chapter("2", "Vellum"),
                chapter("3", "Harbor"),
            ).groupVersions()
            val preference = ScanlatorPreference.of(chapters)

            preference.rankOf(chapters[0][1].asVersion()) shouldBe 0
            preference.rankOf(chapters[0][0].asVersion()) shouldBe 1
        }

        @Test
        fun `half read counts as picked`() {
            val chapters = listOf(
                chapter("1", "Harbor"),
                chapter("1", "Vellum", lastPageRead = 3),
                chapter("2", "Harbor"),
            ).groupVersions()

            ScanlatorPreference.of(chapters).rankOf(chapters[0][1].asVersion()) shouldBe 0
        }

        @Test
        fun `marking every version read picks none`() {
            val chapters = listOf(
                chapter("1", "Vellum", read = true),
                chapter("1", "Harbor", read = true),
                chapter("2", "Harbor"),
            ).groupVersions()

            ScanlatorPreference.of(chapters).rankOf(chapters[0][1].asVersion()) shouldBe 0
        }

        @Test
        fun `a version read while another isn't is picked`() {
            val chapters = listOf(
                chapter("1", "Harbor"),
                chapter("1", "Vellum", read = true),
                chapter("2", "Harbor"),
            ).groupVersions()

            ScanlatorPreference.of(chapters).rankOf(chapters[0][1].asVersion()) shouldBe 0
        }

        @Test
        fun `a chapter only one scanlator has is no choice`() {
            val chapters = listOf(
                chapter("1", "Vellum", read = true, lastPageRead = 9),
                chapter("2", "Harbor"),
                chapter("3", "Harbor"),
            ).groupVersions()
            val preference = ScanlatorPreference.of(chapters)

            preference.rankOf(chapters[1].single().asVersion()) shouldBe 0
        }

        @Test
        fun `without picks the scanlator with the most chapters comes first, then the first in source order`() {
            val chapters = listOf(
                chapter("1", "Tidal", order = 0),
                chapter("1", "Vellum", order = 1),
                chapter("1", "Harbor", order = 2),
                chapter("2", "Harbor", order = 3),
                chapter("2", "Vellum", order = 4),
            ).groupVersions()
            val preference = ScanlatorPreference.of(chapters)

            preference.rankOf(chapters[0][1].asVersion()) shouldBe 0
            preference.rankOf(chapters[0][2].asVersion()) shouldBe 1
            preference.rankOf(chapters[0][0].asVersion()) shouldBe 2
        }
    }

    @Nested
    inner class Lead {

        private val harbor = chapter("4", "Harbor", order = 2)
        private val vellum = chapter("4", "Vellum", order = 1)
        private val tidal = chapter("4", "Tidal", order = 0)
        private val versions = listOf(harbor, vellum, tidal)

        // Harbor has more chapters than the others
        private val preference = ScanlatorPreference.of(listOf(versions, listOf(chapter("5", "Harbor"))))

        @Test
        fun `the preferred scanlator leads`() {
            versions.leadVersion({ it.asVersion() }, preference) shouldBe harbor
        }

        @Test
        fun `a downloaded version leads over the preferred scanlator`() {
            versions.leadVersion({ it.asVersion() }, preference, isDownloaded = { it == tidal }) shouldBe tidal
        }

        @Test
        fun `a half read version leads over a downloaded one`() {
            val started = vellum.copy(lastPageRead = 5)

            listOf(harbor, started, tidal).leadVersion({
                it.asVersion()
            }, preference, isDownloaded = { it == tidal }) shouldBe
                started
        }

        @Test
        fun `a read version leads over a downloaded one`() {
            val finished = vellum.copy(read = true, lastPageRead = 5)

            listOf(harbor, finished, tidal)
                .leadVersion({ it.asVersion() }, preference, isDownloaded = { it == tidal }) shouldBe finished
        }

        @Test
        fun `a half read version leads over a read one`() {
            val finished = harbor.copy(read = true)
            val started = vellum.copy(lastPageRead = 5)

            listOf(finished, started, tidal).leadVersion({ it.asVersion() }, preference) shouldBe started
        }

        @Test
        fun `without anything else the first in source order leads`() {
            versions.leadVersion({ it.asVersion() }, ScanlatorPreference(emptyList())) shouldBe tidal
        }
    }

    @Nested
    inner class Picking {

        private val oneHarbor = chapter("1", "Harbor", order = 5)
        private val oneVellum = chapter("1", "Vellum", order = 4)
        private val twoVellum = chapter("2", "Vellum", order = 3)
        private val twoHarbor = chapter("2", "Harbor", order = 2)
        private val threeVellum = chapter("3", "Vellum", order = 1)
        private val fourHarbor = chapter("4", "Harbor", order = 0)
        private val inReadingOrder = listOf(oneHarbor, oneVellum, twoVellum, twoHarbor, threeVellum, fourHarbor)

        private fun List<PickedChapter<Chapter>>.leads() = map { it.lead }

        @Test
        fun `keeps to the scanlator being read`() {
            inReadingOrder.pickedChapters(current = oneVellum).leads() shouldBe
                listOf(oneVellum, twoVellum, threeVellum, fourHarbor)
            inReadingOrder.pickedChapters(current = oneHarbor).leads() shouldBe
                listOf(oneHarbor, twoHarbor, threeVellum, fourHarbor)
        }

        @Test
        fun `takes the lead without a chapter being read`() {
            val started = twoVellum.copy(lastPageRead = 2)
            val chapters = listOf(oneHarbor, oneVellum, started, twoHarbor, threeVellum, fourHarbor)

            // Vellum is the one being read, so it leads where nothing else decides
            chapters.pickedChapters().leads() shouldBe listOf(oneVellum, started, threeVellum, fourHarbor)
        }

        @Test
        fun `leaves out chapters with a read version`() {
            val read = oneVellum.copy(read = true)
            val chapters = listOf(oneHarbor, read, twoVellum, twoHarbor, threeVellum, fourHarbor)

            chapters.pickedChapters { !it.read }.leads() shouldBe listOf(twoVellum, threeVellum, fourHarbor)
        }

        @Test
        fun `keeps the chapter being read whatever the filter says`() {
            val read = oneVellum.copy(read = true)
            val chapters = listOf(oneHarbor, read, twoVellum, twoHarbor, threeVellum, fourHarbor)

            chapters.pickedChapters(current = read) { !it.read }.leads() shouldBe
                listOf(read, twoVellum, threeVellum, fourHarbor)
        }

        @Test
        fun `a late version stands where its chapter comes in reading`() {
            val sixtyHarbor = chapter("60", "Harbor", order = 2)
            val sixtyOne = chapter("61", "Harbor", order = 1)
            val sixtyVellum = chapter("60", "Vellum", order = 0)

            // In reading order, the late Vellum 60 comes last
            val chapters = listOf(sixtyHarbor, sixtyOne, sixtyVellum).pickedChapters()

            chapters.map { it.lead.chapterNumber } shouldBe listOf(60.0, 61.0)
            chapters.first().versions shouldBe listOf(sixtyHarbor, sixtyVellum)
        }

        @Test
        fun `a chapter with a version downloaded or queued isn't downloaded again`() {
            val fiveHarbor = chapter("5", "Harbor", order = 5, lastPageRead = 3)
            val fiveVellum = chapter("5", "Vellum", order = 4)
            val six = chapter("6", "Harbor", order = 3)
            val sevenHarbor = chapter("7", "Harbor", order = 2)
            val sevenVellum = chapter("7", "Vellum", order = 1)
            val chapters = listOf(fiveHarbor, fiveVellum, six, sevenHarbor, sevenVellum)

            chapters
                .pickedChapters(isDownloaded = { it == fiveVellum }, isQueued = { it == sevenVellum }) {
                    !it.read && !it.downloaded && !it.queued
                }
                .leads() shouldBe listOf(six)
        }

        @Test
        fun `a bookmarked version leads among the bookmarked chapters`() {
            val harbor = chapter("8", "Harbor", order = 3)
            val vellum = chapter("8", "Vellum", order = 2).copy(bookmark = true)
            val nine = chapter("9", "Harbor", order = 1)
            // Harbor has more chapters, so it leads where nothing else decides
            val chapters = listOf(harbor, vellum, nine)

            chapters.pickedChapters { it.bookmark && !it.downloaded }.leads() shouldBe listOf(vellum)
        }

        @Test
        fun `with downloaded only, a chapter goes by its downloaded version`() {
            val fiveHarbor = chapter("5", "Harbor", order = 3, lastPageRead = 3)
            val fiveVellum = chapter("5", "Vellum", order = 2)
            val six = chapter("6", "Harbor", order = 1)
            val downloaded = setOf(fiveVellum, six)

            listOf(fiveHarbor, fiveVellum, six)
                .pickedChapters(isDownloaded = { it in downloaded }) { !it.read && it.downloaded }
                .first()
                .lead shouldBe fiveVellum
        }

        @Test
        fun `filters leave out whole chapters across seasons`() {
            // Two seasons of chapters 4 to 6 and 1 to 5, both with a chapter 5 by Harbor and Vellum
            val oldFour = chapter("4", "Harbor", order = 13)
            val oldFiveHarbor = chapter("5", "Harbor", order = 12)
            val oldFiveVellum = chapter("5", "Vellum", order = 11)
            val oldSix = chapter("6", "Harbor", order = 10)
            val newSeason = (1..4).map { chapter("$it", "Harbor", order = 10L - it) }
            val newFiveHarbor = chapter("5", "Harbor", order = 1)
            val newFiveVellum = chapter("5", "Vellum", order = 0)
            val chapters = listOf(oldFour, oldFiveHarbor, oldFiveVellum, oldSix) + newSeason +
                listOf(newFiveHarbor, newFiveVellum)
            val downloaded = setOf(oldFiveVellum, newFiveHarbor)

            val notDownloaded = chapters
                .pickedChapters(current = oldFour, isDownloaded = { it in downloaded }) { !it.downloaded }
                .leads()
            notDownloaded shouldBe listOf(oldFour, oldSix) + newSeason

            val onlyDownloaded = chapters
                .pickedChapters(current = oldFour, isDownloaded = { it in downloaded }) { it.downloaded }
                .leads()
            onlyDownloaded shouldBe listOf(oldFour, oldFiveVellum, newFiveHarbor)
        }
    }

    @Nested
    inner class Releases {

        private val day = Instant.fromEpochSeconds(1_700_000_000)

        @Test
        fun `a new version of a chapter the series had keeps its first fetch date`() {
            val four = chapter("4", "Harbor", order = 3).copy(url = "4h", dateFetch = day)
            val fiveHarbor = chapter("5", "Harbor", order = 2).copy(url = "5h", dateFetch = day + 1.days)
            val fiveVellum = chapter("5", "Vellum", order = 1).copy(url = "5v", dateFetch = day + 9.days)
            val six = chapter("6", "Vellum", order = 0).copy(url = "6v", dateFetch = day + 9.days)

            listOf(four, fiveHarbor, fiveVellum, six).firstFetchesOfNewVersions(setOf("5v", "6v")) shouldBe
                mapOf("5v" to day + 1.days)
        }

        @Test
        fun `a new season's chapter is no version of the old season's`() {
            val oldFive = chapter("5", "Vellum", order = 7).copy(url = "old", dateFetch = day, read = true)
            val oldSix = chapter("6", "Vellum", order = 6).copy(url = "6")
            val newSeason = (1..4).map { chapter("$it", "Harbor", order = 5L - it).copy(url = "new$it") }
            val newFive = chapter("5", "Harbor", order = 0).copy(url = "new5", dateFetch = day + 90.days)
            val listed = listOf(oldFive, oldSix) + newSeason + newFive

            listed.firstFetchesOfNewVersions(setOf("new5") + newSeason.map { it.url }) shouldBe emptyMap()
        }

        @Test
        fun `every version of a chapter read in one counts as read`() {
            val fiveHarbor = chapter("5", "Harbor", order = 2, read = true)
            val fiveVellum = chapter("5", "Vellum", order = 1)
            val six = chapter("6", "Vellum", order = 0)
            val candidates = VersionCandidates(listOf(fiveHarbor, fiveVellum, six).map { it.asVersion() })

            candidates.idsOfReadChapters() shouldBe setOf(fiveHarbor.id, fiveVellum.id)
        }

        @Test
        fun `a chapter came out when its first version did`() {
            val harbor = chapter("5", "Harbor", order = 1).copy(dateUpload = day, dateFetch = day)
            val vellum = chapter("5", "Vellum", order = 0).copy(dateUpload = day + 400.days, dateFetch = day + 400.days)

            val release = listOf(harbor, vellum).firstReleases().single()

            release.dateUpload shouldBe day
            release.dateFetch shouldBe day
        }
    }

    @Test
    fun `extra versions are counted per series`() {
        fun row(mangaId: Long, chapter: Chapter) = chapter.copy(mangaId = mangaId).asVersion()
        val rows = listOf(
            row(1, chapter("1", "Harbor", read = true)),
            row(1, chapter("1", "Vellum", read = true)),
            row(1, chapter("1", "Tidal")),
            row(1, chapter("2", "Harbor")),
            row(1, chapter("2", "Vellum")),
            row(1, chapter("3", "Harbor")),
            row(1, chapter("3", "Harbor")),
            row(2, chapter("1", "Harbor", read = true)),
            row(2, chapter("1.5", "Vellum")),
        )

        VersionCandidates(rows).extraVersionsBySeries() shouldBe mapOf(1L to ExtraVersions(total = 3, read = 1))
    }

    @Test
    fun `extra versions go by what the source lists between them`() {
        val newSeason = chapter("5", "Vellum", order = 0).asVersion()
        val oldSeason = chapter("5", "Harbor", order = 10).asVersion()
        val between = listOf(ListedEntry(mangaId = 1, number = 4.0, sourceOrder = 1), ListedEntry(1, 6.0, 9))

        VersionCandidates(listOf(newSeason, oldSeason)).extraVersionsBySeries() shouldBe
            mapOf(1L to ExtraVersions(total = 1, read = 0))
        VersionCandidates(listOf(newSeason, oldSeason), between).extraVersionsBySeries() shouldBe emptyMap()
    }

    @Test
    fun `unread arrivals leave out chapters read in any version and date the others by their first`() {
        val day = Instant.fromEpochSeconds(1_700_000_000)
        fun Chapter.arrived(days: Int) = copy(dateFetch = day + days.days).asVersion()
        val rows = listOf(
            chapter("1", "Harbor", read = true).arrived(0),
            chapter("1", "Vellum").arrived(9),
            chapter("2", "Harbor").arrived(3),
            chapter("2", "Vellum").arrived(8),
            chapter("2.5", "Harbor").arrived(5),
        )

        VersionCandidates(rows).unreadArrivalsBySeries() shouldBe
            mapOf(1L to UnreadArrivals(first = day + 3.days, last = day + 5.days))
        VersionCandidates(rows.take(2)).unreadArrivalsBySeries() shouldBe emptyMap()
    }

    @Test
    fun `only series with entries of one number listed apart need what lies between`() {
        fun row(mangaId: Long, chapter: Chapter) = chapter.copy(mangaId = mangaId).asVersion()
        val rows = listOf(
            row(1, chapter("5", "Harbor", order = 4)),
            row(1, chapter("5", "Vellum", order = 5)),
            row(2, chapter("5", "Harbor", order = 4)),
            row(2, chapter("5", "Vellum", order = 90)),
            row(3, chapter("5", "Harbor", order = 7)),
            row(3, chapter("5.5", "Vellum", order = 7)),
            row(4, chapter("5-6", "Harbor", order = 3)),
            row(4, chapter("5", "Vellum", order = 4)),
        )

        rows.seriesWithEntriesApart() shouldBe setOf(2L, 4L)
    }
}
