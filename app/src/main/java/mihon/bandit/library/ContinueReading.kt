package mihon.bandit.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mihon.bandit.chapter.groupVersions
import mihon.bandit.chapter.isAnyRead
import mihon.bandit.chapter.oneVersionEach
import mihon.bandit.series.CoverTheme
import mihon.bandit.series.chapterNumberLabel
import mihon.bandit.series.knowCoverColor
import mihon.bandit.ui.coverOrigin
import mihon.bandit.ui.rememberCoverOpener
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.PlayArrow
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.service.getChapterSort
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.manga.interactor.GetMangaWithChapters
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

private val CoverCorner = 16.dp

/** The series last read, and the [chapter] to go on with. */
@Immutable
data class ContinueReading(val manga: Manga, val chapter: Chapter, val readCount: Int, val chapterCount: Int)

/** Whether it's still unknown if there is a card, which the library waits for rather than moving its covers. */
@Composable
internal fun isContinueReadingLoading(): Boolean {
    val viewModel = metroViewModel<ContinueReadingViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    return state.isLoading
}

/**
 * The chapter to go on with after [lastChapterId]: that one until it's finished, then the first unread one after it, in
 * the version by the same scanlator where there is one. A chapter is read when one of its versions is.
 */
internal fun List<Chapter>.nextAfter(lastChapterId: Long): Chapter? {
    val last = find { it.id == lastChapterId } ?: return null
    val readIds = groupVersions().filter { it.isAnyRead }.flatten().mapTo(HashSet()) { it.id }
    return oneVersionEach(current = last)
        .dropWhile { it.id != lastChapterId }
        .firstOrNull { it.id !in readIds }
}

/**
 * The card that goes on with the series last read, or null while it isn't [wanted] or would leave no room for covers.
 */
@Composable
internal fun continueReadingCard(wanted: Boolean, enabled: Boolean): (@Composable () -> Unit)? {
    val viewModel = metroViewModel<ContinueReadingViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val windowSize = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    val continueReading = state.continueReading?.takeIf { wanted && windowSize.height >= MinWindowHeight }
        ?: return null
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    return {
        val manga = continueReading.manga
        val mangaId = manga.id
        val openCover = rememberCoverOpener(manga.asMangaCover(), manga.title, CoverCorner)
        ContinueReadingCard(
            continueReading = continueReading,
            enabled = enabled,
            onColor = { viewModel.keepColor(manga, it) },
            onClick = {
                openCover()
                navigator.push(MangaRoute(mangaId))
            },
            onContinueClick = {
                val chapter = continueReading.chapter
                context.startActivity(ReaderActivity.newIntent(context, chapter.mangaId, chapter.id))
            },
            modifier = Modifier
                .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 8.dp)
                .widthIn(max = if (windowSize.width < WideWindow) Dp.Unspecified else WideWindowCardWidth),
        )
    }
}

private val MinWindowHeight = 480.dp
private val WideWindow = 600.dp

/** Keeps the card beside the navigation rail on one side of an unfolded phone's hinge. */
private val WideWindowCardWidth = 328.dp

@Composable
private fun ContinueReadingCard(
    continueReading: ContinueReading,
    enabled: Boolean,
    onColor: (Color) -> Unit,
    onClick: () -> Unit,
    onContinueClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val manga = continueReading.manga
    CoverTheme(manga.id, manga.asMangaCover(), onColor) {
        FadingColors {
            ContinueReadingCardContent(
                continueReading = continueReading,
                enabled = enabled,
                onClick = onClick,
                onContinueClick = onContinueClick,
                modifier = modifier,
            )
        }
    }
}

/** Fades to new colours, such as the cover's once they're known, rather than switching at once. */
@Composable
private fun FadingColors(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
    val primary by animateColorAsState(colors.primary, spec)
    val onPrimary by animateColorAsState(colors.onPrimary, spec)
    val secondaryContainer by animateColorAsState(colors.secondaryContainer, spec)
    val surfaceContainerHigh by animateColorAsState(colors.surfaceContainerHigh, spec)
    val onSurface by animateColorAsState(colors.onSurface, spec)
    val onSurfaceVariant by animateColorAsState(colors.onSurfaceVariant, spec)
    // Only the colours the card uses
    val fadingColors = colors.copy(
        primary = primary,
        onPrimary = onPrimary,
        secondaryContainer = secondaryContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant,
    )
    MaterialExpressiveTheme(colorScheme = fadingColors, content = content)
}

@Composable
private fun ContinueReadingCardContent(
    continueReading: ContinueReading,
    enabled: Boolean,
    onClick: () -> Unit,
    onContinueClick: () -> Unit,
    modifier: Modifier,
) {
    val manga = continueReading.manga
    val chapter = continueReading.chapter
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .clickable(enabled = enabled, onClick = onClick)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MangaCover.Book(
                modifier = Modifier
                    .size(width = 64.dp, height = 96.dp)
                    .coverOrigin(manga.id),
                data = manga.asMangaCover(),
                shape = RoundedCornerShape(CoverCorner),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = manga.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        chapterNumberLabel(chapter.chapterNumber)
                            ?.let { stringResource(MR.strings.display_mode_chapter, it) }
                            ?: chapter.name,
                        chapter.lastPageRead.takeIf { it > 0 }
                            ?.let { stringResource(MR.strings.chapter_progress, it + 1) },
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearWavyProgressIndicator(
                    progress = { continueReading.readCount.toFloat() / continueReading.chapterCount },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    // Standing still, since nothing is loading
                    waveSpeed = 0.dp,
                )
            }
            FilledIconButton(
                onClick = onContinueClick,
                enabled = enabled,
                modifier = Modifier.size(60.dp),
                shape = RoundedCornerShape(20.dp),
            ) {
                Icon(
                    imageVector = MaterialSymbols.RoundedFilled.PlayArrow,
                    contentDescription = stringResource(MR.strings.action_resume),
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ContinueReadingViewModel(
    getHistory: GetHistory,
    getMangaWithChapters: GetMangaWithChapters,
    preferenceStore: PreferenceStore,
    private val json: Json,
) : ViewModel() {

    /** The colour of the card's cover, kept so the card has it from the first frame of the next start. */
    private val keptColor: Preference<KeptColor?> = preferenceStore.getObjectFromString(
        key = Preference.appStateKey("bandit_continue_reading_color"),
        defaultValue = null,
        serializer = { json.encodeToString(it) },
        deserializer = { runCatching { json.decodeFromString<KeptColor?>(it) }.getOrNull() },
    )

    val state: StateFlow<ContinueReadingState> = getHistory.subscribe(query = "")
        .map { history -> history.firstOrNull()?.let { it.mangaId to it.chapterId } }
        .distinctUntilChanged()
        .flatMapLatest { last ->
            val (mangaId, lastChapterId) = last ?: return@flatMapLatest flowOf(null)
            getMangaWithChapters.subscribe(mangaId, applyScanlatorFilter = true).map { (manga, chapters) ->
                val inReadingOrder = chapters.sortedWith(getChapterSort(manga, sortDescending = false))
                val next = inReadingOrder.nextAfter(lastChapterId) ?: return@map null
                val chapterVersions = chapters.groupVersions()
                ContinueReading(
                    manga = manga,
                    chapter = next,
                    readCount = chapterVersions.count { it.isAnyRead },
                    chapterCount = chapterVersions.size,
                )
            }
        }
        .onEach { continueReading -> continueReading?.manga?.let(::useKeptColor) }
        .map { ContinueReadingState(isLoading = false, continueReading = it) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds),
            ContinueReadingState(isLoading = true, continueReading = null),
        )

    fun keepColor(manga: Manga, color: Color) {
        val kept = KeptColor(
            mangaId = manga.id,
            coverUrl = manga.thumbnailUrl,
            coverLastModified = manga.coverLastModified?.toEpochMilliseconds(),
            argb = color.toArgb(),
        )
        if (keptColor.get() != kept) keptColor.set(kept)
    }

    private fun useKeptColor(manga: Manga) {
        val kept = keptColor.get() ?: return
        val isSameCover = kept.mangaId == manga.id &&
            kept.coverUrl == manga.thumbnailUrl &&
            kept.coverLastModified == manga.coverLastModified?.toEpochMilliseconds()
        if (isSameCover) knowCoverColor(manga.id, manga.asMangaCover(), Color(kept.argb))
    }
}

@Serializable
private data class KeptColor(val mangaId: Long, val coverUrl: String?, val coverLastModified: Long?, val argb: Int)

@Immutable
data class ContinueReadingState(val isLoading: Boolean, val continueReading: ContinueReading?)
