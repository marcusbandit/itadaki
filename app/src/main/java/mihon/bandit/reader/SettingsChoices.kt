package mihon.bandit.reader

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.ReaderTheme
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.util.system.readerBackgroundColor
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.MobileRotate
import mihon.icons.materialsymbols.roundedfilled.Lock
import tachiyomi.i18n.MR
import androidx.compose.ui.res.stringResource as rStringResource
import tachiyomi.presentation.core.i18n.stringResource as mrStringResource

/**
 * The reading modes as rounded squares, the chosen one a circle.
 */
@Composable
fun ReadingModeChoices(selected: ReadingMode, onSelect: (ReadingMode) -> Unit) {
    ChoiceRow {
        ReadingModes.forEach { (mode, labelRes) ->
            Choice(
                label = rStringResource(labelRes),
                selected = mode == selected,
                onClick = { onSelect(mode) },
            ) { interactionSource ->
                val roundness by animateFloatAsState(if (mode == selected) 1f else 0f, ShapeSpring)
                val color by animateColorAsState(
                    if (mode == selected) MaterialTheme.colorScheme.primary else unselectedColor(),
                )
                ShapeBox(
                    modifier = Modifier
                        .widthIn(max = 62.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    roundness = roundness,
                    color = color,
                    interactionSource = interactionSource,
                ) {
                    Icon(
                        imageVector = mode.icon,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = if (mode == selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

/**
 * Free rotation as a circle, portrait and landscape as shapes held like the phone, and the lock for those two.
 */
@Composable
fun RotationChoices(choice: RotationChoice, onChoose: (RotationChoice) -> Unit) {
    ChoiceRow {
        val freeSelected = choice.shape == RotationChoice.Shape.FREE
        Choice(
            label = mrStringResource(MR.strings.rotation_free),
            selected = freeSelected,
            onClick = { onChoose(choice.withShape(RotationChoice.Shape.FREE)) },
        ) { interactionSource ->
            CookieChoice(
                selected = freeSelected,
                icon = MaterialSymbols.Rounded.MobileRotate,
                iconSize = 28.dp,
                interactionSource = interactionSource,
            )
        }
        PhoneShapeChoice(
            label = mrStringResource(MR.strings.rotation_portrait),
            shape = RotationChoice.Shape.PORTRAIT,
            choice = choice,
            onChoose = onChoose,
            width = 38.dp,
            height = 64.dp,
        )
        PhoneShapeChoice(
            label = mrStringResource(MR.strings.rotation_landscape),
            shape = RotationChoice.Shape.LANDSCAPE,
            choice = choice,
            onChoose = onChoose,
            width = 70.dp,
            height = 40.dp,
        )
        val lockInteractions = remember { MutableInteractionSource() }
        LabeledChoice(
            label = rStringResource(R.string.bandit_reader_rotation_lock),
            selected = choice.locked,
            modifier = Modifier
                .toggleable(
                    value = choice.locked,
                    enabled = !freeSelected,
                    role = Role.Switch,
                    interactionSource = lockInteractions,
                    indication = null,
                    onValueChange = { onChoose(choice.withLockToggled()) },
                )
                .alpha(if (freeSelected) DISABLED_ALPHA else 1f),
        ) {
            CookieChoice(
                selected = choice.locked,
                icon = MaterialSymbols.RoundedFilled.Lock,
                iconSize = 26.dp,
                interactionSource = lockInteractions,
            )
        }
    }
}

@Composable
private fun RowScope.PhoneShapeChoice(
    label: String,
    shape: RotationChoice.Shape,
    choice: RotationChoice,
    onChoose: (RotationChoice) -> Unit,
    width: Dp,
    height: Dp,
) {
    val selected = choice.shape == shape
    Choice(
        label = label,
        selected = selected,
        onClick = { onChoose(choice.withShape(shape)) },
    ) { interactionSource ->
        val corner by animateDpAsState(
            if (selected) 15.dp else 10.dp,
            spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        )
        val color by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else unselectedColor())
        val lockAlpha by animateFloatAsState(if (selected && choice.locked) 1f else 0f)
        Box(modifier = Modifier.height(ShapeSize), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(width, height)
                    .clip(RoundedCornerShape(corner))
                    .background(color)
                    .indication(interactionSource, ripple()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MaterialSymbols.RoundedFilled.Lock,
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .alpha(lockAlpha),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun CookieChoice(
    selected: Boolean,
    icon: ImageVector,
    iconSize: Dp,
    interactionSource: MutableInteractionSource,
) {
    val progress by animateFloatAsState(if (selected) 1f else 0f, ShapeSpring)
    val color by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else unselectedColor())
    Box(
        modifier = Modifier
            .size(ShapeSize)
            .clip(RoundedCornerShape(50))
            .indication(interactionSource, ripple()),
        contentAlignment = Alignment.Center,
    ) {
        CookieMorph(progress = progress, fill = color, modifier = Modifier.fillMaxSize())
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The reader's backgrounds as circles in their own colour, the chosen one a cookie.
 */
@Composable
fun BackgroundChoices(selected: ReaderTheme, onSelect: (ReaderTheme) -> Unit) {
    ChoiceRow {
        Backgrounds.forEach { (theme, labelRes) ->
            Choice(
                label = mrStringResource(labelRes),
                selected = theme == selected,
                onClick = { onSelect(theme) },
            ) { interactionSource ->
                val isSelected = theme == selected
                val progress by animateFloatAsState(if (isSelected) 1f else 0f, ShapeSpring)
                val outline by animateColorAsState(
                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
                val context = LocalContext.current
                val gray = Color(context.readerBackgroundColor(ReaderTheme.GRAY))
                Box(
                    modifier = Modifier
                        .size(ShapeSize)
                        .clip(RoundedCornerShape(50))
                        .indication(interactionSource, ripple()),
                    contentAlignment = Alignment.Center,
                ) {
                    CookieMorph(
                        progress = progress,
                        fill = if (theme == ReaderTheme.AUTOMATIC) {
                            Color(context.readerBackgroundColor(ReaderTheme.WHITE))
                        } else {
                            Color(context.readerBackgroundColor(theme))
                        },
                        // Automatic is gray at night and white by day
                        secondFill = gray.takeIf { theme == ReaderTheme.AUTOMATIC },
                        outline = outline,
                        outlineWidth = if (isSelected) 2.5.dp else 1.4.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isSelected && theme != ReaderTheme.AUTOMATIC) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                            tint = if (theme == ReaderTheme.WHITE) Color.Black else Color.White,
                        )
                    }
                }
            }
        }
    }
}

/**
 * A circle that turns into Material's 12-sided cookie as [progress] goes to 1, turning a little as it does.
 * [secondFill] fills its lower right half.
 */
@Composable
fun CookieMorph(
    progress: Float,
    fill: Color,
    modifier: Modifier = Modifier,
    secondFill: Color? = null,
    outline: Color? = null,
    outlineWidth: Dp = 0.dp,
) {
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie12Sided) }
    val unitPath = remember { Path() }
    val path = remember { Path() }
    val matrix = remember { Matrix() }
    Canvas(modifier = modifier.rotate(progress * TURN_DEGREES)) {
        val strokePx = outlineWidth.toPx()
        // Inset so the outline stays inside the bounds
        val side = size.minDimension - strokePx
        unitPath.rewind()
        morph.toPath(progress.coerceIn(0f, 1f), unitPath)
        matrix.reset()
        matrix.scale(side, side)
        path.rewind()
        path.addPath(unitPath)
        path.transform(matrix)
        path.translate(Offset(strokePx / 2, strokePx / 2))

        drawPath(path, fill)
        if (secondFill != null) {
            clipPath(path) { drawLowerRightHalf(secondFill) }
        }
        if (outline != null && strokePx > 0f) {
            drawPath(path, outline, style = Stroke(strokePx))
        }
    }
}

private fun DrawScope.drawLowerRightHalf(color: Color) {
    val half = Path().apply {
        moveTo(size.width, 0f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(half, color)
}

@Composable
private fun ChoiceRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
        content = content,
    )
}

/**
 * One choice of a row: what [shape] draws, its [label] below it, picked as one of the row.
 */
@Composable
fun RowScope.Choice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    shape: @Composable (MutableInteractionSource) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    LabeledChoice(
        label = label,
        selected = selected,
        modifier = Modifier.selectable(
            selected = selected,
            role = Role.RadioButton,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        ),
    ) {
        shape(interactionSource)
    }
}

@Composable
private fun RowScope.LabeledChoice(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    shape: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .then(modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shape()
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * A rounded square that becomes a circle as [roundness] goes to 1.
 */
@Composable
private fun ShapeBox(
    roundness: Float,
    color: Color,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(roundedSquare(roundness))
            .background(color)
            .indication(interactionSource, ripple()),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Corners of 18 dp at 0 and half the side at 1. */
private fun roundedSquare(roundness: Float) = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val square = with(density) { 18.dp.toPx() }
        val circle = size.minDimension / 2
        val radius = (square + (circle - square) * roundness).coerceIn(0f, circle)
        return RoundedCornerShape(radius).createOutline(size, layoutDirection, density)
    }
}

/** A container colour that still reads as a shape on the sheet in light themes. */
@Composable
internal fun unselectedColor() = lerp(
    MaterialTheme.colorScheme.surfaceContainerHighest,
    MaterialTheme.colorScheme.outlineVariant,
    0.6f,
)

private val ShapeSize = 64.dp
private val ShapeSpring = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
private const val TURN_DEGREES = 30f
private const val DISABLED_ALPHA = 0.38f

private val ReadingModes = listOf(
    ReadingMode.LEFT_TO_RIGHT to R.string.bandit_reader_mode_left_to_right,
    ReadingMode.RIGHT_TO_LEFT to R.string.bandit_reader_mode_right_to_left,
    ReadingMode.VERTICAL to R.string.bandit_reader_mode_vertical,
    ReadingMode.WEBTOON to R.string.bandit_reader_mode_strip,
    ReadingMode.CONTINUOUS_VERTICAL to R.string.bandit_reader_mode_strip_gaps,
)

private val Backgrounds = listOf(
    ReaderTheme.BLACK to MR.strings.black_background,
    ReaderTheme.GRAY to MR.strings.gray_background,
    ReaderTheme.WHITE to MR.strings.white_background,
    ReaderTheme.AUTOMATIC to MR.strings.automatic_background,
)
