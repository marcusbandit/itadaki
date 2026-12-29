package mihon.bandit.reader

import kotlin.math.roundToInt

/**
 * The brightness bar's scale of 0 to [MAX] over the stored custom brightness, which runs from -75 to 100. Negative
 * stored values lay a dark overlay over the lowest backlight and 0 means the phone's own brightness, so the darkest
 * steps of the scale map to the overlay and no step maps to 0.
 */
object BrightnessScale {

    const val MAX = 100

    /** Scale steps below this one are the overlay. */
    private const val OVERLAY_STEPS = 20

    private const val STORED_DARKEST = -75
    private const val STORED_BRIGHTEST = 100

    /** Where a value that was never set, stored as 0, shows. */
    private const val UNSET = 50

    fun fromStored(stored: Int): Int {
        return when {
            stored < 0 -> {
                val overlayStep = (stored - STORED_DARKEST) * OVERLAY_STEPS / -STORED_DARKEST.toFloat()
                overlayStep.roundToInt().coerceIn(0, OVERLAY_STEPS - 1)
            }
            stored == 0 -> UNSET
            else -> {
                val backlightSteps = MAX - OVERLAY_STEPS
                val backlightStep = (stored - 1) * backlightSteps / (STORED_BRIGHTEST - 1).toFloat()
                OVERLAY_STEPS + backlightStep.roundToInt().coerceIn(0, backlightSteps)
            }
        }
    }

    fun toStored(scale: Int): Int {
        val step = scale.coerceIn(0, MAX)
        return if (step < OVERLAY_STEPS) {
            STORED_DARKEST + (step * -STORED_DARKEST / OVERLAY_STEPS.toFloat()).roundToInt()
        } else {
            val backlightSteps = MAX - OVERLAY_STEPS
            1 + ((step - OVERLAY_STEPS) * (STORED_BRIGHTEST - 1) / backlightSteps.toFloat()).roundToInt()
        }
    }
}
