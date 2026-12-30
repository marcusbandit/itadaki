package mihon.bandit.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.library.components.BadgePreviewCover
import eu.kanade.tachiyomi.R
import mihon.bandit.ui.GroupDivider
import mihon.bandit.ui.SettingsGroup
import mihon.bandit.ui.SwitchRow
import mihon.bandit.ui.TrackSlider
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource as mrStringResource

private const val MAX_COLUMNS = 10

/**
 * How a section looks, with [previewCover] showing what goes on the covers. What's above the covers stays there from
 * one section to the next, so that is the whole library's.
 */
@Composable
internal fun LibraryDisplayPage(
    display: DisplayChoice,
    form: LibraryForm,
    preferences: LibraryPreferences,
    previewCover: MangaCover?,
    onChange: (DisplayChoice) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        PageHeading(stringResource(R.string.bandit_display_layout))
        LayoutChoices(
            selected = display.mode,
            onSelect = { onChange(display.copy(serializedMode = it.serialize())) },
        )

        if (display.mode != LibraryDisplayMode.List) {
            PageHeading(stringResource(R.string.bandit_display_columns))
            ColumnsSlider(display, isSideways = isSideways(form), onChange = onChange)
        }

        PageHeading(stringResource(R.string.bandit_display_on_covers))
        BadgeSwitches(display, previewCover, onChange)

        PageHeading(stringResource(R.string.bandit_display_above_covers))
        SettingsGroup {
            SwitchRow(stringResource(R.string.bandit_display_continue_card), preferences.continueReadingCard)
            GroupDivider()
            SwitchRow(stringResource(R.string.bandit_display_tabs), preferences.categoryTabs)
            GroupDivider()
            SwitchRow(stringResource(R.string.bandit_display_series_count), preferences.categoryNumberOfItems)
        }
    }
}

@Composable
private fun PageHeading(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .padding(top = 16.dp, bottom = 10.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ColumnsSlider(display: DisplayChoice, isSideways: Boolean, onChange: (DisplayChoice) -> Unit) {
    val columns = display.columns(isSideways)
    TrackSlider(
        value = columns,
        valueRange = 0..MAX_COLUMNS,
        label = stringResource(R.string.bandit_display_columns),
        valueText = if (columns > 0) columns.toString() else mrStringResource(MR.strings.label_auto),
        lessLabel = stringResource(R.string.bandit_display_fewer_columns),
        moreLabel = stringResource(R.string.bandit_display_more_columns),
        onValueChange = { onChange(display.withColumns(it, isSideways)) },
        modifier = Modifier.fillMaxWidth().height(48.dp),
    )
}

@Composable
private fun BadgeSwitches(display: DisplayChoice, previewCover: MangaCover?, onChange: (DisplayChoice) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        BadgePreviewCover(
            cover = previewCover,
            hasUnread = display.hasUnread,
            hasRating = display.hasRating,
            hasDownloads = display.hasDownloads,
            hasLocal = display.hasLocal,
            hasLanguage = display.hasLanguage,
            hasReadButton = display.hasReadButton,
            // The switches beside it already say all it shows
            modifier = Modifier.width(118.dp).clearAndSetSemantics {},
        )
        SettingsGroup(modifier = Modifier.weight(1f)) {
            SwitchRow(mrStringResource(MR.strings.action_filter_unread), display.hasUnread) {
                onChange(display.copy(hasUnread = it))
            }
            GroupDivider()
            SwitchRow(stringResource(R.string.bandit_rating_badge), display.hasRating) {
                onChange(display.copy(hasRating = it))
            }
            GroupDivider()
            SwitchRow(mrStringResource(MR.strings.label_downloaded), display.hasDownloads) {
                onChange(display.copy(hasDownloads = it))
            }
            GroupDivider()
            SwitchRow(stringResource(R.string.bandit_display_local), display.hasLocal) {
                onChange(display.copy(hasLocal = it))
            }
            GroupDivider()
            SwitchRow(mrStringResource(MR.strings.action_display_language_badge), display.hasLanguage) {
                onChange(display.copy(hasLanguage = it))
            }
            GroupDivider()
            SwitchRow(stringResource(R.string.bandit_display_read_button), display.hasReadButton) {
                onChange(display.copy(hasReadButton = it))
            }
        }
    }
}

@Composable
private fun LayoutChoices(selected: LibraryDisplayMode, onSelect: (LibraryDisplayMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LayoutDrawing.entries.forEach { drawing ->
            val isSelected = drawing.mode == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .selectable(
                        selected = isSelected,
                        interactionSource = null,
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(drawing.mode) },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DrawnLayout(drawing, isSelected)
                Text(
                    text = drawing.label(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private enum class LayoutDrawing(val mode: LibraryDisplayMode) {
    Compact(LibraryDisplayMode.CompactGrid),
    Comfortable(LibraryDisplayMode.ComfortableGrid),
    CoversOnly(LibraryDisplayMode.CoverOnlyGrid),
    Rows(LibraryDisplayMode.List),
    ;

    @Composable
    fun label(): String = when (this) {
        Compact -> stringResource(R.string.bandit_display_compact)
        Comfortable -> stringResource(R.string.bandit_display_comfortable)
        CoversOnly -> stringResource(R.string.bandit_display_covers_only)
        Rows -> mrStringResource(MR.strings.action_display_list)
    }
}

private val DrawingShape = RoundedCornerShape(12.dp)
private const val DRAWING_WIDTH = 53f
private const val DRAWING_HEIGHT = 81f

@Composable
private fun DrawnLayout(drawing: LayoutDrawing, isSelected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val outline by animateColorAsState(if (isSelected) colors.primary else Color.Transparent, label = "outline")
    val cover by animateColorAsState(if (isSelected) colors.primary else colors.outline, label = "cover")
    val title by animateColorAsState(if (isSelected) colors.onSurface else colors.onSurfaceVariant, label = "title")
    val titleOnCover = if (isSelected) colors.onPrimary else colors.surfaceContainerLowest
    Canvas(
        modifier = Modifier
            .widthIn(max = 66.dp)
            .fillMaxWidth()
            .border(2.dp, outline, RoundedCornerShape(16.dp))
            .padding(4.dp)
            .clip(DrawingShape)
            .background(colors.surfaceContainerLowest)
            .aspectRatio(DRAWING_WIDTH / DRAWING_HEIGHT),
    ) {
        if (drawing == LayoutDrawing.Rows) {
            for (row in 0..3) {
                val top = 4f + row * 19f
                bar(4f, top, 11f, 14f, 2.5f, cover)
                bar(20f, top + 5f, 28f, 4f, 2f, title)
            }
            return@Canvas
        }
        val coverHeight = if (drawing == LayoutDrawing.Comfortable) 26f else 34f
        for (left in listOf(4f, 28.5f)) {
            for (top in listOf(4f, 43f)) {
                bar(left, top, 20.5f, coverHeight, 3.5f, cover)
                when (drawing) {
                    LayoutDrawing.Compact -> bar(left + 3f, top + 27f, 13f, 3.6f, 1.8f, titleOnCover)
                    LayoutDrawing.Comfortable -> bar(left + 1f, top + 29f, 15f, 3.6f, 1.8f, title)
                    else -> {}
                }
            }
        }
    }
}

/** Draws a rounded bar, measured on a canvas [DRAWING_WIDTH] wide. */
private fun DrawScope.bar(left: Float, top: Float, width: Float, height: Float, radius: Float, color: Color) {
    val scale = size.width / DRAWING_WIDTH
    drawRoundRect(
        color = color,
        topLeft = Offset(left, top) * scale,
        size = Size(width, height) * scale,
        cornerRadius = CornerRadius(radius * scale),
    )
}
