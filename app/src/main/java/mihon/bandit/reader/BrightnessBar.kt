package mihon.bandit.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.LightMode
import mihon.icons.materialsymbols.rounded.Settings
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Slider
import tachiyomi.presentation.core.i18n.stringResource as mrStringResource

/**
 * The reader's bottom row: a sun that opens and closes the brightness above it, and the settings.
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
    var isOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = isOpen) { isOpen = false }

    Column(modifier = modifier) {
        AnimatedVisibility(visible = isOpen) {
            BrightnessControls(
                customBrightness = customBrightness,
                storedBrightness = storedBrightness,
                onCustomBrightnessChange = onCustomBrightnessChange,
                onStoredBrightnessChange = onStoredBrightnessChange,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconToggleButton(checked = isOpen, onCheckedChange = { isOpen = it }) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.LightMode,
                    contentDescription = stringResource(R.string.bandit_reader_brightness),
                )
            }
            IconButton(onClick = onClickSettings) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Settings,
                    contentDescription = mrStringResource(MR.strings.action_settings),
                )
            }
        }
    }
}

/**
 * A slider for [storedBrightness] on [BrightnessScale], and a switch between it and the phone's own brightness. Moving
 * the slider turns [customBrightness] on.
 */
@Composable
private fun BrightnessControls(
    customBrightness: Boolean,
    storedBrightness: Int,
    onCustomBrightnessChange: (Boolean) -> Unit,
    onStoredBrightnessChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = BrightnessScale.fromStored(storedBrightness)
    val sliderName = stringResource(R.string.bandit_reader_brightness)
    val switchName = mrStringResource(MR.strings.pref_custom_brightness)
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Slider(
            value = scale,
            onValueChange = { newScale ->
                if (newScale != scale) {
                    onStoredBrightnessChange(BrightnessScale.toStored(newScale))
                    if (!customBrightness) onCustomBrightnessChange(true)
                }
            },
            modifier = Modifier
                .weight(1f)
                // At 0 the handle is where the back gesture starts
                .systemGestureExclusion()
                .semantics { contentDescription = sliderName },
            valueRange = 0..BrightnessScale.MAX,
            interactionSource = interactionSource,
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    trackCornerSize = SmallTrackCorner,
                    modifier = Modifier.height(SmallTrackHeight),
                    // A hundred of them would fill the track
                    drawTick = { _, _ -> },
                )
            },
        )
        Box(modifier = Modifier.clearAndSetSemantics {}, contentAlignment = Alignment.CenterEnd) {
            Text(text = scale.toString())
            // Keeps the slider's width when the number gains a digit
            Text(text = BrightnessScale.MAX.toString(), color = Color.Transparent)
        }
        Switch(
            checked = customBrightness,
            onCheckedChange = { enabled ->
                // A value never set means the phone's own, which the scale shows halfway
                if (enabled && storedBrightness == 0) onStoredBrightnessChange(BrightnessScale.toStored(scale))
                onCustomBrightnessChange(enabled)
            },
            modifier = Modifier.semantics { contentDescription = switchName },
        )
    }
}

/** The top of the tray the bar sits in. */
val BrightnessBarShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

// Material's slider in size S, which Compose has no name for
private val SmallTrackHeight = 24.dp
private val SmallTrackCorner = 8.dp
