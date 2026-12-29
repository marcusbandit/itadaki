package mihon.bandit.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import mihon.bandit.ui.TrackSlider
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.LightMode
import mihon.icons.materialsymbols.rounded.Settings
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource as mrStringResource

/**
 * The reader's bottom row: a switch between [customBrightness] and the phone's own, a slider for [storedBrightness]
 * on [BrightnessScale], and the settings. Moving the slider turns custom brightness on.
 */
@Composable
fun BrightnessBar(
    customBrightness: Boolean,
    storedBrightness: Int,
    onCustomBrightnessChange: (Boolean) -> Unit,
    onStoredBrightnessChange: (Int) -> Unit,
    onClickSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = BrightnessScale.fromStored(storedBrightness)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val sunName = mrStringResource(MR.strings.pref_custom_brightness)
        Box(
            modifier = Modifier
                .size(width = SideButtonWidth, height = ControlHeight)
                .clip(ControlShape)
                .background(
                    if (customBrightness) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                )
                .toggleable(
                    value = customBrightness,
                    role = Role.Switch,
                    onValueChange = { enabled ->
                        // A value never set means the phone's own, which the scale shows halfway
                        if (enabled && storedBrightness == 0) onStoredBrightnessChange(BrightnessScale.toStored(scale))
                        onCustomBrightnessChange(enabled)
                    },
                )
                .semantics { contentDescription = sunName },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MaterialSymbols.Rounded.LightMode,
                contentDescription = null,
                tint = if (customBrightness) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        TrackSlider(
            value = scale,
            valueRange = 0..BrightnessScale.MAX,
            label = stringResource(R.string.bandit_reader_brightness),
            valueText = if (customBrightness) {
                scale.toString()
            } else {
                stringResource(
                    R.string.bandit_reader_phone_brightness,
                )
            },
            lessLabel = stringResource(R.string.bandit_reader_darker),
            moreLabel = stringResource(R.string.bandit_reader_brighter),
            onValueChange = { newScale ->
                onStoredBrightnessChange(BrightnessScale.toStored(newScale))
                if (!customBrightness) onCustomBrightnessChange(true)
            },
            modifier = Modifier.weight(1f),
            isActive = customBrightness,
            // A sliver at 0, so the darkest setting still shows where the slider starts
            minFill = 0.03f,
        )

        Box(
            modifier = Modifier
                .size(width = SideButtonWidth, height = ControlHeight)
                .clip(ControlShape)
                .clickable(onClick = onClickSettings),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Settings,
                contentDescription = mrStringResource(MR.strings.action_settings),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The top of the tray the bar sits in. */
val BrightnessBarShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

private val ControlHeight = 48.dp
private val SideButtonWidth = 44.dp
private val ControlShape = RoundedCornerShape(16.dp)
