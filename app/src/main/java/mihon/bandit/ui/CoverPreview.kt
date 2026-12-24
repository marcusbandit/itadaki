package mihon.bandit.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import kotlin.time.Instant

/** What the list of the cover tapped last knew about its series. */
private val LocalTappedCover = staticCompositionLocalOf<MutableState<Manga?>?> { null }

/** Lets a series page in [content] show the cover and title it was opened with until the series has loaded. */
@Composable
internal fun CoverPreviewLayout(content: @Composable () -> Unit) {
    val tappedCover = remember { mutableStateOf<Manga?>(null) }
    CompositionLocalProvider(LocalTappedCover provides tappedCover, content = content)
}

/** To be called when a tap on [cover] opens its series' page, which shows it and [title] at once. */
@Composable
internal fun rememberCoverOpener(cover: MangaCover, title: String?): () -> Unit {
    val tappedCover = LocalTappedCover.current
    return remember(tappedCover, cover, title) {
        { tappedCover?.value = cover.preview(title) }
    }
}

/** What the page of [mangaId] can show before the series has loaded, if a tap on its cover opened it. */
@Composable
internal fun coverPreview(mangaId: Long): Manga? = LocalTappedCover.current?.value?.takeIf { it.id == mangaId }

private fun MangaCover.preview(title: String?) = Manga.create().copy(
    id = mangaId,
    source = sourceId,
    // Only whether it's set counts here, as it tells the cover's image apart
    favoriteAt = if (isMangaFavorite) Instant.DISTANT_PAST else null,
    thumbnailUrl = url,
    coverLastModified = lastModified,
    title = title.orEmpty(),
)
