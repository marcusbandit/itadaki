package mihon.bandit.reader

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.manga.model.readerOrientation
import eu.kanade.domain.manga.model.readingMode
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsViewModel
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.viewer.webgpu.WebGpuViewerSettings
import eu.kanade.tachiyomi.util.system.hasDisplayCutout
import mihon.bandit.ui.ChipsRow
import mihon.bandit.ui.FoldRow
import mihon.bandit.ui.GroupDivider
import mihon.bandit.ui.HeadingButton
import mihon.bandit.ui.SettingsGroup
import mihon.bandit.ui.SliderRow
import mihon.bandit.ui.SwitchRow
import mihon.presentation.core.util.isTabletUi
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.util.collectAsState
import java.text.NumberFormat
import androidx.compose.ui.res.stringResource as rStringResource
import tachiyomi.presentation.core.i18n.stringResource as mrStringResource

/**
 * The reader's settings on one page: what this series is read with, then what every series is.
 */
@Composable
fun ReaderSettingsSheet(
    onDismissRequest: () -> Unit,
    onShowMenus: () -> Unit,
    onHideMenus: () -> Unit,
    viewModel: ReaderSettingsViewModel,
) {
    var colorsOpen by rememberSaveable { mutableStateOf(false) }
    // Open colors leave the page uncovered, to judge them by
    val scrim by animateColorAsState(if (colorsOpen) Color.Transparent else BottomSheetDefaults.ScrimColor)
    val isTabletUi = isTabletUi()

    BoxWithConstraints {
        AdaptiveSheet(
            modifier = Modifier.heightIn(max = maxHeight * 0.75f),
            onDismissRequest = {
                onDismissRequest()
                onShowMenus()
            },
            scrimColor = scrim,
        ) {
            // On tablets the sheet is a dialog, whose window dims what's behind it
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window?.takeIf { isTabletUi }
            val windowDim = remember(window) { window?.attributes?.dimAmount }
            LaunchedEffect(colorsOpen) {
                if (colorsOpen) {
                    window?.setDimAmount(0f)
                    onHideMenus()
                } else {
                    windowDim?.let { window?.setDimAmount(it) }
                    onShowMenus()
                }
            }

            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, top = 22.dp, end = 16.dp, bottom = 18.dp),
            ) {
                ThisSeries(viewModel)
                Spacer(Modifier.height(34.dp))
                AllSeries(viewModel, colorsOpen = colorsOpen, onColorsOpenChange = { colorsOpen = it })
            }
        }
    }
}

@Composable
private fun ColumnScope.ThisSeries(viewModel: ReaderSettingsViewModel) {
    val manga by viewModel.mangaFlow.collectAsState()
    val resolvedReadingMode by viewModel.readingMode.collectAsState()
    val defaultOrientation by viewModel.preferences.defaultOrientationType.collectAsState()

    SectionTitle(rStringResource(R.string.bandit_reader_this_series))

    val seriesReadingMode = ReadingMode.fromPreference(manga?.readingMode?.toInt())
    Heading(
        text = mrStringResource(MR.strings.pref_category_reading_mode),
        onReset = { viewModel.setReadingMode(ReadingMode.DEFAULT) }
            .takeIf { seriesReadingMode != ReadingMode.DEFAULT },
    )
    ReadingModeChoices(
        selected = resolvedReadingMode,
        onSelect = { if (it != resolvedReadingMode) viewModel.setReadingMode(it) },
    )

    val seriesOrientation = ReaderOrientation.fromPreference(manga?.readerOrientation?.toInt())
    val rotation = RotationChoice.of(seriesOrientation)
        ?: RotationChoice.of(ReaderOrientation.fromPreference(defaultOrientation))
        ?: RotationChoice(RotationChoice.Shape.FREE, locked = false)
    Heading(
        text = mrStringResource(MR.strings.rotation_type),
        onReset = { viewModel.setOrientation(ReaderOrientation.DEFAULT) }
            .takeIf { seriesOrientation != ReaderOrientation.DEFAULT },
    )
    RotationChoices(
        choice = rotation,
        // Picking what's shown keeps what's stored, such as reverse portrait
        onChoose = { if (it != rotation) viewModel.setOrientation(it.toOrientation()) },
    )
}

@Composable
private fun ColumnScope.AllSeries(
    viewModel: ReaderSettingsViewModel,
    colorsOpen: Boolean,
    onColorsOpenChange: (Boolean) -> Unit,
) {
    val preferences = viewModel.preferences
    val readingMode by viewModel.readingMode.collectAsState()
    val isWebGpu by viewModel.isWebGpu.collectAsState()
    val isStrip = readingMode.type == ReadingMode.ViewerType.Webtoon
    // The WebGPU viewers all go by the paged viewers' settings, except for cropping
    val isLongStrip = isStrip && !isWebGpu
    val navigationModePref = if (isLongStrip) preferences.navigationModeWebtoon else preferences.navigationModePager
    val invertModePref = if (isLongStrip) preferences.webtoonNavInverted else preferences.pagerNavInverted
    val navigationMode by navigationModePref.collectAsState()
    val invertMode by invertModePref.collectAsState()
    val tapZones = resolveTapZones(ReaderPreferences.NavigationMode.fromValue(navigationMode), readingMode)

    SectionTitle(rStringResource(R.string.bandit_reader_all_series))

    Heading(mrStringResource(MR.strings.pref_viewer_nav))
    TapZoneChoices(
        selected = ReaderPreferences.NavigationMode.fromValue(navigationMode),
        invertMode = invertMode,
        readingMode = readingMode,
        onSelect = { navigationModePref.set(it.value) },
    )

    Heading(mrStringResource(MR.strings.pref_reader_theme))
    val readerTheme by preferences.readerTheme.collectAsState()
    BackgroundChoices(
        selected = ReaderPreferences.ReaderTheme.fromValue(readerTheme),
        onSelect = { preferences.readerTheme.set(it.value) },
    )

    Spacer(Modifier.height(22.dp))
    SettingsGroup {
        SwitchRow(
            label = mrStringResource(MR.strings.pref_crop_borders),
            pref = if (isStrip) preferences.cropBordersWebtoon else preferences.cropBorders,
        )
        GroupDivider()
        SwitchRow(mrStringResource(MR.strings.pref_show_page_number), preferences.showPageNumber)
        GroupDivider()
        SwitchRow(mrStringResource(MR.strings.pref_keep_screen_on), preferences.keepScreenOn)
    }

    var wideOpen by rememberSaveable { mutableStateOf(false) }
    var turningOpen by rememberSaveable { mutableStateOf(false) }
    Spacer(Modifier.height(10.dp))
    SettingsGroup {
        FoldRow(rStringResource(R.string.bandit_reader_colors), colorsOpen, onColorsOpenChange) {
            ColorSettings(preferences)
        }
        GroupDivider()
        FoldRow(rStringResource(R.string.bandit_reader_wide_pages), wideOpen, { wideOpen = it }) {
            when {
                isWebGpu -> WebGpuViewerSettings(viewModel)
                isLongStrip -> LongStripSettings(preferences)
                else -> PagedSettings(preferences)
            }
            ScreenSettings(preferences)
        }
        GroupDivider()
        FoldRow(rStringResource(R.string.bandit_reader_page_turning), turningOpen, { turningOpen = it }) {
            if (tapZones != ReaderPreferences.NavigationMode.DISABLED) {
                ChipsRow(mrStringResource(MR.strings.pref_read_with_tapping_inverted)) {
                    ReaderPreferences.TappingInvertMode.entries.forEach {
                        FilterChip(
                            selected = it == invertMode,
                            onClick = { invertModePref.set(it) },
                            label = { Text(mrStringResource(it.titleRes)) },
                        )
                    }
                }
            }
            PageTurningSettings(preferences)
        }
    }
}

@Composable
private fun ColorSettings(preferences: ReaderPreferences) {
    SwitchRow(mrStringResource(MR.strings.pref_custom_color_filter), preferences.colorFilter)
    val colorFilter by preferences.colorFilter.collectAsState()
    if (colorFilter) {
        val color by preferences.colorFilterValue.collectAsState()
        ColorChannels.forEach { channel ->
            SliderRow(
                title = mrStringResource(channel.label),
                value = channel.read(color),
                valueRange = 0..255,
                steps = 0,
                onChange = { value -> preferences.colorFilterValue.getAndSet { channel.write(it, value) } },
            )
        }
        val colorFilterMode by preferences.colorFilterMode.collectAsState()
        ChipsRow(mrStringResource(MR.strings.pref_color_filter_mode)) {
            ReaderPreferences.ColorFilterMode.forEachIndexed { index, (labelRes, _) ->
                FilterChip(
                    selected = colorFilterMode == index,
                    onClick = { preferences.colorFilterMode.set(index) },
                    label = { Text(mrStringResource(labelRes)) },
                )
            }
        }
    }
    SwitchRow(mrStringResource(MR.strings.pref_grayscale), preferences.grayscale)
    SwitchRow(mrStringResource(MR.strings.pref_inverted_colors), preferences.invertedColors)
}

@Composable
private fun PagedSettings(preferences: ReaderPreferences) {
    val imageScaleType by preferences.imageScaleType.collectAsState()
    ChipsRow(mrStringResource(MR.strings.pref_image_scale_type)) {
        ReaderPreferences.ImageScaleType.forEachIndexed { index, labelRes ->
            FilterChip(
                selected = imageScaleType == index + 1,
                onClick = { preferences.imageScaleType.set(index + 1) },
                label = { Text(mrStringResource(labelRes)) },
            )
        }
    }
    val zoomStart by preferences.zoomStart.collectAsState()
    ChipsRow(mrStringResource(MR.strings.pref_zoom_start)) {
        ReaderPreferences.ZoomStart.forEachIndexed { index, labelRes ->
            FilterChip(
                selected = zoomStart == index + 1,
                onClick = { preferences.zoomStart.set(index + 1) },
                label = { Text(mrStringResource(labelRes)) },
            )
        }
    }
    SwitchRow(mrStringResource(MR.strings.pref_landscape_zoom), preferences.landscapeZoom)
    SwitchRow(mrStringResource(MR.strings.pref_navigate_pan), preferences.navigateToPan)
    DualPageSettings(
        split = preferences.dualPageSplitPaged,
        splitInvert = preferences.dualPageInvertPaged,
        rotate = preferences.dualPageRotateToFit,
        rotateInvert = preferences.dualPageRotateToFitInvert,
    )
}

@Composable
private fun LongStripSettings(preferences: ReaderPreferences) {
    val numberFormat = remember { NumberFormat.getPercentInstance() }
    val sidePadding by preferences.webtoonSidePadding.collectAsState()
    SliderRow(
        title = mrStringResource(MR.strings.pref_webtoon_side_padding),
        value = sidePadding,
        valueRange = ReaderPreferences.WEBTOON_PADDING_MIN..ReaderPreferences.WEBTOON_PADDING_MAX,
        valueString = numberFormat.format(sidePadding / 100f),
        onChange = preferences.webtoonSidePadding::set,
    )
    DualPageSettings(
        split = preferences.dualPageSplitWebtoon,
        splitInvert = preferences.dualPageInvertWebtoon,
        rotate = preferences.dualPageRotateToFitWebtoon,
        rotateInvert = preferences.dualPageRotateToFitInvertWebtoon,
    )
    SwitchRow(mrStringResource(MR.strings.pref_double_tap_zoom), preferences.webtoonDoubleTapZoomEnabled)
    SwitchRow(mrStringResource(MR.strings.pref_webtoon_disable_zoom_out), preferences.webtoonDisableZoomOut)
}

@Composable
private fun DualPageSettings(
    split: Preference<Boolean>,
    splitInvert: Preference<Boolean>,
    rotate: Preference<Boolean>,
    rotateInvert: Preference<Boolean>,
) {
    SwitchRow(mrStringResource(MR.strings.pref_dual_page_split), split)
    val splitOn by split.collectAsState()
    if (splitOn) SwitchRow(mrStringResource(MR.strings.pref_dual_page_invert), splitInvert)
    SwitchRow(mrStringResource(MR.strings.pref_page_rotate), rotate)
    val rotateOn by rotate.collectAsState()
    if (rotateOn) SwitchRow(mrStringResource(MR.strings.pref_page_rotate_invert), rotateInvert)
}

@Composable
private fun ScreenSettings(preferences: ReaderPreferences) {
    SwitchRow(mrStringResource(MR.strings.pref_fullscreen), preferences.fullscreen)
    val fullscreen by preferences.fullscreen.collectAsState()
    if (fullscreen && LocalActivity.current?.hasDisplayCutout() == true) {
        SwitchRow(mrStringResource(MR.strings.pref_cutout_short), preferences.drawUnderCutout)
    }
}

@Composable
private fun PageTurningSettings(preferences: ReaderPreferences) {
    val verticalNavigatorModes by preferences.verticalNavigator.collectAsState()
    ChipsRow(mrStringResource(MR.strings.pref_vertical_navigator)) {
        ReadingMode.entries.filter { it != ReadingMode.DEFAULT }.forEach { mode ->
            FilterChip(
                selected = mode in verticalNavigatorModes,
                onClick = {
                    preferences.verticalNavigator.set(
                        if (mode in
                            verticalNavigatorModes
                        ) {
                            verticalNavigatorModes - mode
                        } else {
                            verticalNavigatorModes + mode
                        },
                    )
                },
                label = { Text(mrStringResource(mode.stringRes)) },
            )
        }
    }
    if (verticalNavigatorModes.isNotEmpty()) {
        SwitchRow(
            mrStringResource(MR.strings.pref_webtoon_vertical_navigator_on_left),
            preferences.verticalNavigatorOnLeft,
        )
        val height by preferences.verticalNavigatorHeight.collectAsState()
        SliderRow(
            title = mrStringResource(MR.strings.pref_vertical_navigator_height),
            value = height,
            valueRange = 65..100,
            steps = 6,
            onChange = preferences.verticalNavigatorHeight::set,
        )
    }

    SwitchRow(mrStringResource(MR.strings.pref_read_with_long_tap), preferences.readWithLongTap)
    SwitchRow(mrStringResource(MR.strings.pref_always_show_chapter_transition), preferences.alwaysShowChapterTransition)
    SwitchRow(mrStringResource(MR.strings.pref_page_transitions), preferences.pageTransitions)

    SwitchRow(mrStringResource(MR.strings.pref_flash_page), preferences.flashOnPageChange)
    val flash by preferences.flashOnPageChange.collectAsState()
    if (flash) {
        val flashMillis by preferences.flashDurationMillis.collectAsState()
        SliderRow(
            title = mrStringResource(MR.strings.pref_flash_duration),
            value = flashMillis / ReaderPreferences.MILLI_CONVERSION,
            valueRange = 1..15,
            valueString = mrStringResource(MR.strings.pref_flash_duration_summary, flashMillis),
            onChange = { preferences.flashDurationMillis.set(it * ReaderPreferences.MILLI_CONVERSION) },
        )
        val flashInterval by preferences.flashPageInterval.collectAsState()
        SliderRow(
            title = mrStringResource(MR.strings.pref_flash_page_interval),
            value = flashInterval,
            valueRange = 1..10,
            valueString = pluralStringResource(MR.plurals.pref_pages, flashInterval, flashInterval),
            onChange = preferences.flashPageInterval::set,
        )
        val flashColor by preferences.flashColor.collectAsState()
        ChipsRow(mrStringResource(MR.strings.pref_flash_with)) {
            FlashColors.forEach { (labelRes, value) ->
                FilterChip(
                    selected = flashColor == value,
                    onClick = { preferences.flashColor.set(value) },
                    label = { Text(mrStringResource(labelRes)) },
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier.semantics { heading() },
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.titleLarge,
    )
}

/** A choice's title, with [onReset] as a way back to the default when there's one. */
@Composable
private fun Heading(text: String, onReset: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp)
            .height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onReset != null) HeadingButton(mrStringResource(MR.strings.label_default), onReset)
    }
}

private class ColorChannel(
    val label: StringResource,
    private val shift: Int,
) {
    fun read(color: Int): Int = (color ushr shift) and 0xFF

    fun write(color: Int, value: Int): Int = (color and (0xFF shl shift).inv()) or (value shl shift)
}

private val ColorChannels = listOf(
    ColorChannel(MR.strings.color_filter_r_value, 16),
    ColorChannel(MR.strings.color_filter_g_value, 8),
    ColorChannel(MR.strings.color_filter_b_value, 0),
    ColorChannel(MR.strings.color_filter_a_value, 24),
)

private val FlashColors = listOf(
    MR.strings.pref_flash_style_black to ReaderPreferences.FlashColor.BLACK,
    MR.strings.pref_flash_style_white to ReaderPreferences.FlashColor.WHITE,
    MR.strings.pref_flash_style_white_black to ReaderPreferences.FlashColor.WHITE_BLACK,
)
