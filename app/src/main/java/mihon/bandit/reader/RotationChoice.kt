package mihon.bandit.reader

import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation

/**
 * A rotation as the settings offer it: free, or portrait or landscape that turn only with the phone until [locked].
 */
data class RotationChoice(val shape: Shape, val locked: Boolean) {

    enum class Shape { FREE, PORTRAIT, LANDSCAPE }

    fun toOrientation(): ReaderOrientation = when (shape) {
        Shape.FREE -> ReaderOrientation.FREE
        Shape.PORTRAIT -> if (locked) ReaderOrientation.LOCKED_PORTRAIT else ReaderOrientation.PORTRAIT
        Shape.LANDSCAPE -> if (locked) ReaderOrientation.LOCKED_LANDSCAPE else ReaderOrientation.LANDSCAPE
    }

    /** This choice with [shape] picked. The lock stays as it was, and goes off with free rotation. */
    fun withShape(shape: Shape) = RotationChoice(shape, locked = locked && shape != Shape.FREE)

    /** This choice with the lock flipped, which free rotation has none of. */
    fun withLockToggled() = if (shape == Shape.FREE) this else copy(locked = !locked)

    companion object {
        /**
         * The choice [orientation] shows as, null for the default. Reverse portrait isn't offered, and shows as
         * locked portrait, which it is apart from being upside down.
         */
        fun of(orientation: ReaderOrientation): RotationChoice? = when (orientation) {
            ReaderOrientation.DEFAULT -> null
            ReaderOrientation.FREE -> RotationChoice(Shape.FREE, locked = false)
            ReaderOrientation.PORTRAIT -> RotationChoice(Shape.PORTRAIT, locked = false)
            ReaderOrientation.LANDSCAPE -> RotationChoice(Shape.LANDSCAPE, locked = false)
            ReaderOrientation.LOCKED_PORTRAIT,
            ReaderOrientation.REVERSE_PORTRAIT,
            -> RotationChoice(Shape.PORTRAIT, locked = true)
            ReaderOrientation.LOCKED_LANDSCAPE -> RotationChoice(Shape.LANDSCAPE, locked = true)
        }
    }
}
