package mihon.bandit.series

import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.scale
import coil3.Image
import coil3.asImage
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import eu.kanade.presentation.manga.components.DotSeparatorText
import eu.kanade.presentation.manga.components.query
import eu.kanade.presentation.util.rememberResourceBitmapPainter
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.util.system.copyToClipboard
import mihon.bandit.library.LocalMangaOnHiatus
import mihon.bandit.ui.coverTarget
import mihon.bandit.ui.coverTargetCorner
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.Pause
import mihon.icons.materialsymbols.roundedfilled.Warning
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaStatus
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.clickableNoIndication
import kotlin.math.sqrt

/** The width of a cover at the top of a series' page on a phone. */
internal val SeriesCoverWidth = 120.dp

/** The width of a cover at the top of a series' page in a pane next to its chapters. */
internal val SeriesCoverWidthLarge = 144.dp

/** How far the page scrolls before the app bar has its full background. */
internal val SeriesBarFadeDistance = 120.dp

private const val BOOK_ASPECT = 2f / 3f

private val CoverCorner = 20.dp

private const val BACKDROP_SOURCE_SIZE = 96

private val CoverPlaceholderColor = Color(0x1F888888)

/** The cover beside the series' title, author, status and source, on a blurred copy of the cover. */
@Composable
internal fun SeriesHeader(
    appBarPadding: Dp,
    coverWidth: Dp,
    manga: Manga,
    source: Source,
    sourceName: String,
    isStubSource: Boolean,
    isLoaded: Boolean,
    onCoverClick: () -> Unit,
    doSearch: (query: String, global: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // A search would act on a series the page doesn't know yet, and some searches leave the page
    val search: (String, Boolean) -> Unit = if (isLoaded) doSearch else { _, _ -> }
    Box(modifier = modifier.fillMaxWidth()) {
        SeriesBackdrop(manga = manga, modifier = Modifier.matchParentSize())
        Row(
            modifier = Modifier.padding(start = 16.dp, top = appBarPadding + 8.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            SeriesCover(manga = manga, baseWidth = coverWidth, onClick = onCoverClick)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SeriesTitle(title = manga.title, isLoaded = isLoaded, onSearch = { search(it, true) })
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                        // Until then they'd say unknown, and they keep their room so the title stays put
                        Column(
                            modifier = if (isLoaded) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SeriesCreators(
                                author = manga.author,
                                artist = manga.artist,
                                onSearch = { search(it, true) },
                            )
                            SeriesStatus(
                                status = manga.status,
                                sourceName = sourceName,
                                isStubSource = isStubSource,
                                onSourceClick = { search(source.query(), false) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The whole cover, as large as a [baseWidth] wide 2:3 cover whatever its shape, within bounds. */
@Composable
private fun SeriesCover(manga: Manga, baseWidth: Dp, onClick: () -> Unit) {
    val context = LocalContext.current
    val imageLoader = context.imageLoader
    val cacheKey = remember(context, manga) { imageLoader.components.key(manga, Options(context)) }
    // The list the cover was tapped in has it in memory, so its shape is known before the page's first frame
    var aspect by remember(manga.id) {
        val cached = cacheKey?.let { imageLoader.memoryCache?.get(MemoryCache.Key(it))?.image }
        mutableFloatStateOf(cached?.aspect() ?: BOOK_ASPECT)
    }
    // A new cover replaces the one shown, rather than a placeholder
    var shownKey by remember(manga.id) { mutableStateOf<MemoryCache.Key?>(null) }
    val request = remember(context, manga) {
        ImageRequest.Builder(context)
            .data(manga)
            .placeholderMemoryCacheKey(shownKey ?: cacheKey?.let { MemoryCache.Key(it) })
            // Shown only when the key above finds nothing. AsyncImage's placeholder would replace the cached cover
            .placeholder(CoverPlaceholderColor.toArgb().toDrawable().asImage())
            .crossfade(true)
            .build()
    }
    val shape = RoundedCornerShape(coverTargetCorner(manga.id, CoverCorner))
    AsyncImage(
        model = request,
        contentDescription = stringResource(MR.strings.manga_cover),
        error = rememberResourceBitmapPainter(id = R.drawable.cover_error),
        onSuccess = { state ->
            state.result.image.aspect()?.let { aspect = it }
            shownKey = state.result.memoryCacheKey
        },
        // The box takes the cover's own shape once that's known, so this crops only until then
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(coverSize(aspect, baseWidth))
            .coverTarget(manga.id)
            .shadow(elevation = 6.dp, shape = shape)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
    )
}

private fun Image.aspect(): Float? = if (width > 0 && height > 0) width.toFloat() / height else null

private fun coverSize(aspect: Float, baseWidth: Dp): DpSize {
    val area = baseWidth.value * baseWidth.value / BOOK_ASPECT
    val maxWidth = baseWidth.value * 1.4f
    val maxHeight = baseWidth.value / BOOK_ASPECT
    var width = sqrt(area * aspect)
    var height = width / aspect
    if (width > maxWidth) {
        width = maxWidth
        height = width / aspect
    }
    if (height > maxHeight) {
        height = maxHeight
        width = height * aspect
    }
    return DpSize(width.dp, height.dp)
}

@Composable
private fun SeriesBackdrop(manga: Manga, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val fade = remember(background) {
        Brush.verticalGradient(
            // The status bar has to stay readable over any cover
            0f to background.copy(alpha = 0.7f),
            0.3f to background.copy(alpha = 0.5f),
            0.6f to background.copy(alpha = 0.6f),
            1f to background,
        )
    }
    val context = LocalContext.current
    // A new backdrop replaces the one shown, rather than leaving the header blank while it loads
    var shownKey by remember(manga.id) { mutableStateOf<MemoryCache.Key?>(null) }
    val request = remember(context, manga) {
        ImageRequest.Builder(context)
            .data(manga)
            // With a transformation the size is part of the memory cache key, so it mustn't follow the header's
            .size(BACKDROP_SOURCE_SIZE)
            .transformations(Shrink)
            .placeholderMemoryCacheKey(shownKey)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        onSuccess = { state -> shownKey = state.result.memoryCacheKey },
        contentScale = ContentScale.Crop,
        // Smooths the few pixels into a blur where the blur modifier does nothing, before Android 12
        filterQuality = FilterQuality.High,
        modifier = modifier
            .drawWithContent {
                drawContent()
                // The cover can bleed a pixel past its edge, which would show as a line
                drawRect(fade, size = size.copy(height = size.height + 1.dp.toPx()))
            }
            .blur(24.dp),
    )
}

/** Shrinks a cover to a few pixels, which leaves only its colours. */
private object Shrink : Transformation() {
    private const val WIDTH = 12

    override val cacheKey = "series-backdrop-shrink"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        // Halving averages every pixel, where one bilinear step down to a few would sample only some
        var shrunk = input
        while (shrunk.width / 2 >= WIDTH) {
            shrunk = shrunk.scale(shrunk.width / 2, (shrunk.height / 2).coerceAtLeast(1))
        }
        val height = (WIDTH * shrunk.height / shrunk.width.coerceAtLeast(1)).coerceAtLeast(1)
        return shrunk.scale(WIDTH, height)
    }
}

@Composable
private fun SeriesTitle(title: String, isLoaded: Boolean, onSearch: (String) -> Unit) {
    val context = LocalContext.current
    Text(
        // A page opened from covers shown without titles gets its title once it has loaded
        text = if (title.isBlank() && isLoaded) stringResource(MR.strings.unknown_title) else title,
        modifier = Modifier.clickableNoIndication(
            onLongClick = { if (title.isNotBlank()) context.copyToClipboard(title, title) },
            onClick = { if (title.isNotBlank()) onSearch(title) },
        ),
        style = MaterialTheme.typography.headlineSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.25).sp,
            lineHeight = 1.15.em,
        ),
        color = MaterialTheme.colorScheme.onBackground,
        autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 26.sp, stepSize = 2.sp),
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SeriesCreators(author: String?, artist: String?, onSearch: (String) -> Unit) {
    val names = listOfNotNull(author, artist).filter { it.isNotBlank() }.distinct()
    if (names.isEmpty()) {
        Text(text = stringResource(MR.strings.unknown_author))
        return
    }
    val context = LocalContext.current
    DotRow(
        items = names.map<String, @Composable () -> Unit> { name ->
            {
                Text(
                    text = name,
                    modifier = Modifier.clickableNoIndication(
                        onLongClick = { context.copyToClipboard(name, name) },
                        onClick = { onSearch(name) },
                    ),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
            }
        },
    )
}

@Composable
private fun SeriesStatus(
    status: MangaStatus,
    sourceName: String,
    isStubSource: Boolean,
    onSourceClick: () -> Unit,
) {
    val onHiatus = LocalMangaOnHiatus.current
    DotRow(
        items = listOf<@Composable () -> Unit>(
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onHiatus) {
                        Icon(
                            imageVector = MaterialSymbols.RoundedFilled.Pause,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = statusLabel(if (onHiatus) MangaStatus.OnHiatus else status),
                        color = if (onHiatus) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        maxLines = 1,
                    )
                }
            },
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isStubSource) {
                        Icon(
                            imageVector = MaterialSymbols.RoundedFilled.Warning,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(18.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        text = sourceName,
                        modifier = Modifier.clickableNoIndication(onClick = onSourceClick),
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                    )
                }
            },
        ),
    )
}

/** [items] in lines that wrap, with a dot between two items on the same line. */
@Composable
private fun DotRow(items: List<@Composable () -> Unit>) {
    Layout(
        content = {
            items.forEach { it() }
            repeat((items.size - 1).coerceAtLeast(0)) { DotSeparatorText() }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val itemPlaceables = measurables.take(items.size).map { it.measure(loose) }
        val dotPlaceables = measurables.drop(items.size).map { it.measure(loose) }

        class Placed(val placeable: Placeable, val x: Int, val line: Int)
        val placed = mutableListOf<Placed>()
        val lineHeights = mutableListOf<Int>()
        var x = 0
        itemPlaceables.forEachIndexed { index, item ->
            val dot = dotPlaceables.getOrNull(index - 1)
            val fitsBeside = dot != null && x + dot.width + item.width <= constraints.maxWidth
            if (dot != null && fitsBeside) {
                placed += Placed(dot, x, lineHeights.lastIndex)
                x += dot.width
                lineHeights[lineHeights.lastIndex] = maxOf(lineHeights.last(), dot.height)
            } else {
                lineHeights += 0
                x = 0
            }
            placed += Placed(item, x, lineHeights.lastIndex)
            x += item.width
            lineHeights[lineHeights.lastIndex] = maxOf(lineHeights.last(), item.height)
        }

        val lineTops = lineHeights.runningFold(0) { top, height -> top + height }
        val width = placed.maxOfOrNull { it.x + it.placeable.width } ?: 0
        layout(width, lineTops.last()) {
            placed.forEach {
                val centred = (lineHeights[it.line] - it.placeable.height) / 2
                it.placeable.placeRelative(it.x, lineTops[it.line] + centred)
            }
        }
    }
}

@Composable
private fun statusLabel(status: MangaStatus): String {
    return stringResource(
        when (status) {
            MangaStatus.Ongoing -> MR.strings.ongoing
            MangaStatus.Completed -> MR.strings.completed
            MangaStatus.Licensed -> MR.strings.licensed
            MangaStatus.PublishingFinished -> MR.strings.publishing_finished
            MangaStatus.Cancelled -> MR.strings.cancelled
            MangaStatus.OnHiatus -> MR.strings.on_hiatus
            MangaStatus.Dropped -> MR.strings.dropped
            MangaStatus.Upcoming -> MR.strings.upcoming
            else -> MR.strings.unknown
        },
    )
}
