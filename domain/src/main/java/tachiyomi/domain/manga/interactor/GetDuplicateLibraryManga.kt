package tachiyomi.domain.manga.interactor

import dev.zacsweers.metro.Inject
import mihon.bandit.chapter.LibraryVersionCounts
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaWithChapterCount
import tachiyomi.domain.manga.repository.MangaRepository

@Inject
class GetDuplicateLibraryManga(
    private val mangaRepository: MangaRepository,
    private val libraryVersionCounts: LibraryVersionCounts,
) {

    suspend operator fun invoke(manga: Manga): List<MangaWithChapterCount> {
        val duplicates = mangaRepository.getDuplicateLibraryManga(manga.id, manga.title.lowercase())
        if (duplicates.isEmpty()) return duplicates
        val chapterCounts = libraryVersionCounts.chapterCounts(duplicates.associate { it.manga.id to it.chapterCount })
        return duplicates.map { it.copy(chapterCount = chapterCounts.getValue(it.manga.id)) }
    }
}
