package mihon.bandit.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import mihon.core.navigation.MangaRoute
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import kotlin.time.Instant

private const val OPEN_FADE_MILLIS = 120
private const val OPEN_MOVE_MILLIS = 400
private const val CLOSE_MILLIS = 300
private const val ARRIVING_COVER_FADE_MILLIS = 100

private const val MANGA_ID_KEY = "coverPageMangaId"

/** Metadata for the page of [mangaId], for [CoverTransitions] to tell its scene by. */
internal fun coverPage(mangaId: Long): Map<String, Any> = mapOf(MANGA_ID_KEY to mangaId)

/**
 * Which cover the series page on screen grew out of. Only the one that was tapped takes part, since a series can have
 * its cover in several places at once.
 */
@Stable
internal class CoverTransitions(private val sharedScope: SharedTransitionScope) {
    private var origin by mutableStateOf<Origin?>(null)

    /** The entry of the page that grew out of [origin], for [onPop] to know it by. */
    private var pageKey: Any? = null

    fun open(place: String, preview: Manga, corner: Dp) {
        origin = Origin(place, preview, corner)
    }

    fun isOrigin(place: String, mangaId: Long): Boolean {
        return origin?.let { it.place == place && it.mangaId == mangaId } ?: false
    }

    fun isOpen(mangaId: Long): Boolean = origin?.mangaId == mangaId

    /** The corner radius of the cover the page of [mangaId] grew out of. */
    fun originCorner(mangaId: Long): Dp? = origin?.takeIf { it.mangaId == mangaId }?.corner

    /** What the list of the cover the page of [mangaId] grew out of knew about the series. */
    fun preview(mangaId: Long): Manga? = origin?.preview?.takeIf { it.id == mangaId }

    fun onShown(entry: NavEntry<*>) {
        if (isPage(entry)) pageKey = entry.contentKey
    }

    /** Forgets the cover once its page is gone, so opening the page from anywhere else doesn't involve it. */
    fun onPop(contentKey: Any) {
        if (contentKey != pageKey) return
        origin = null
        pageKey = null
    }

    /** Whether [route] is the series page that grew out of the cover. */
    fun isPage(route: NavKey): Boolean = route is MangaRoute && isOpen(route.mangaId)

    /** Whether [scene] shows the series page that grew out of the cover. */
    fun isPage(scene: Scene<*>): Boolean = scene.entries.lastOrNull()?.let(::isPage) ?: false

    private fun isPage(entry: NavEntry<*>): Boolean {
        val mangaId = entry.metadata[MANGA_ID_KEY] as? Long ?: return false
        return isOpen(mangaId)
    }

    /**
     * Both covers keep their own size and are stretched to the moving bounds, as a cover laid out at another size
     * would load its image again and fade it in mid-flight. The arriving one fades in above the leaving one, which
     * stays whole below it, so the two never show through each other. Both move alike, as a back gesture plays the
     * close as far as it has gone, and a cover still moving would draw out the rest of it.
     */
    @Composable
    fun Modifier.shared(
        mangaId: Long,
        visibilityScope: AnimatedVisibilityScope,
        isPage: Boolean,
    ): Modifier {
        val isArriving = visibilityScope.transition.targetState == EnterExitState.Visible
        val isClosing = isArriving != isPage
        val boundsSpec = if (isClosing) {
            tween<Rect>(CLOSE_MILLIS, easing = FastOutSlowInEasing)
        } else {
            MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
        }
        return with(sharedScope) {
            sharedBounds(
                sharedContentState = rememberSharedContentState("cover-$mangaId"),
                animatedVisibilityScope = visibilityScope,
                enter = fadeIn(tween(ARRIVING_COVER_FADE_MILLIS)),
                exit = ExitTransition.None,
                boundsTransform = BoundsTransform { _, _ -> boundsSpec },
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillBounds),
                // Above everything, or the page's buttons and rows, or the list around the cover, would cut it off
                renderInOverlayDuringTransition = true,
                zIndexInOverlay = if (isArriving) 1f else 0f,
                // Both covers clip themselves, and a clip here would cut off the page cover's shadow
                clipInOverlayDuringTransition = NoOverlayClip,
            )
        }
    }

    private data class Origin(val place: String, val preview: Manga, val corner: Dp) {
        val mangaId: Long get() = preview.id
    }
}

private val NoOverlayClip = object : SharedTransitionScope.OverlayClip {
    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path? = null
}

private val LocalCoverTransitions = staticCompositionLocalOf<CoverTransitions?> { null }

/** The screen's own visibility. The one navigation provides is the tab's on screens inside a tab. */
private val LocalScreenVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Tells covers of the same series apart, such as the ones on two pages of the library. Null while a tap on one doesn't
 * open its page.
 */
internal val LocalCoverPlace = compositionLocalOf<String?> { "" }

@Composable
internal fun CoverTransitionLayout(content: @Composable (CoverTransitions) -> Unit) {
    SharedTransitionLayout {
        val transitions = remember(this) { CoverTransitions(this) }
        CompositionLocalProvider(LocalCoverTransitions provides transitions) { content(transitions) }
    }
}

@Composable
internal fun <T : Any> rememberCoverTransitionNavEntryDecorator(covers: CoverTransitions): NavEntryDecorator<T> {
    return remember(covers) {
        NavEntryDecorator(onPop = covers::onPop) { entry ->
            SideEffect { covers.onShown(entry) }
            CompositionLocalProvider(LocalScreenVisibility provides LocalNavAnimatedContentScope.current) {
                entry.Content()
            }
        }
    }
}

/** Fades the series page in over the screen it was opened from, which stays until the cover has grown into place. */
internal fun coverOpen(): ContentTransform {
    // The cover moves only while the transition runs, which the fade alone would end before the cover has moved
    return fadeIn(tween(OPEN_FADE_MILLIS)) togetherWith fadeOut(snap(delayMillis = OPEN_MOVE_MILLIS))
}

/**
 * Fades the series page away from the screen it was opened from while the cover shrinks back, both over the same
 * time, so a back gesture that stops halfway shows them halfway.
 */
internal fun coverClose(): ContentTransform = EnterTransition.None togetherWith fadeOut(tween(CLOSE_MILLIS))

/** Lets this cover grow into the page of [mangaId] once [rememberCoverOpener] says it was tapped. */
@Composable
internal fun Modifier.coverOrigin(mangaId: Long): Modifier {
    val transitions = LocalCoverTransitions.current ?: return this
    val visibility = LocalScreenVisibility.current ?: return this
    val place = LocalCoverPlace.current ?: return this
    if (!transitions.isOrigin(place, mangaId)) return this
    return with(transitions) { shared(mangaId, visibility, isPage = false) }
}

/** Marks the cover at the top of the page of [mangaId]. */
@Composable
internal fun Modifier.coverTarget(mangaId: Long): Modifier {
    val transitions = LocalCoverTransitions.current ?: return this
    val visibility = LocalScreenVisibility.current ?: return this
    if (!transitions.isOpen(mangaId)) return this
    return with(transitions) { shared(mangaId, visibility, isPage = true) }
}

/**
 * The corner radius of the cover at the top of the page of [mangaId]: the one of the cover it grew out of, so neither
 * jumps when one turns into the other, or [default].
 */
@Composable
internal fun coverTargetCorner(mangaId: Long, default: Dp): Dp {
    return LocalCoverTransitions.current?.originCorner(mangaId) ?: default
}

/**
 * To be called when a tap on [cover], drawn with [corner] radius, opens its series' page, which shows the cover and
 * [title] until the series has loaded.
 */
@Composable
internal fun rememberCoverOpener(cover: MangaCover, title: String?, corner: Dp): () -> Unit {
    val transitions = LocalCoverTransitions.current
    val place = LocalCoverPlace.current
    return remember(transitions, place, cover, title, corner) {
        { if (place != null) transitions?.open(place, cover.preview(title), corner) }
    }
}

/** What the page of [mangaId] can show before the series has loaded, if it grew out of a cover. */
@Composable
internal fun coverPreview(mangaId: Long): Manga? = LocalCoverTransitions.current?.preview(mangaId)

private fun MangaCover.preview(title: String?) = Manga.create().copy(
    id = mangaId,
    source = sourceId,
    // Only whether it's set counts here, as it tells the cover's image apart
    favoriteAt = if (isMangaFavorite) Instant.DISTANT_PAST else null,
    thumbnailUrl = url,
    coverLastModified = lastModified,
    title = title.orEmpty(),
)
