package mihon.bandit.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Search
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

private val RestingHeight = 104.dp
private val PressedHeight = 76.dp
private val ActiveHeight = 128.dp

/** The search button beside the page. It gives way under the thumb and stands taller while the search [isActive]. */
@Composable
internal fun SearchPill(isActive: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val height by animateDpAsState(
        targetValue = when {
            isPressed -> PressedHeight
            isActive -> ActiveHeight
            else -> RestingHeight
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "searchHeight",
    )
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val container by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.primary else LocalAppBarButtonColor.current,
        animationSpec = colorSpec,
        label = "searchContainer",
    )
    val content by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.onPrimary else LocalContentColor.current,
        animationSpec = colorSpec,
        label = "searchContent",
    )
    IconToggleButton(
        checked = isActive,
        onCheckedChange = {
            haptic.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onClick()
        },
        shapes = IconButtonDefaults.toggleableShapes(
            shape = RoundedCornerShape(SideButtonSize / 2),
            pressedShape = RoundedCornerShape(12.dp),
            checkedShape = RoundedCornerShape(18.dp),
        ),
        modifier = Modifier.size(width = SideButtonSize, height = height),
        colors = IconButtonDefaults.iconToggleButtonColors(
            containerColor = container,
            contentColor = content,
            checkedContainerColor = container,
            checkedContentColor = content,
        ),
        interactionSource = interactionSource,
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Search,
            contentDescription = stringResource(MR.strings.action_search),
        )
    }
}
