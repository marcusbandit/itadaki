package mihon.bandit.reader

import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import io.kotest.matchers.shouldBe
import mihon.bandit.reader.RotationChoice.Shape
import org.junit.jupiter.api.Test

class RotationChoiceTest {

    @Test
    fun `puts the lock on portrait and landscape`() {
        RotationChoice(Shape.FREE, locked = false).toOrientation() shouldBe ReaderOrientation.FREE
        RotationChoice(Shape.PORTRAIT, locked = false).toOrientation() shouldBe ReaderOrientation.PORTRAIT
        RotationChoice(Shape.PORTRAIT, locked = true).toOrientation() shouldBe ReaderOrientation.LOCKED_PORTRAIT
        RotationChoice(Shape.LANDSCAPE, locked = false).toOrientation() shouldBe ReaderOrientation.LANDSCAPE
        RotationChoice(Shape.LANDSCAPE, locked = true).toOrientation() shouldBe ReaderOrientation.LOCKED_LANDSCAPE
    }

    @Test
    fun `reads back every orientation it offers`() {
        val offered = ReaderOrientation.entries - ReaderOrientation.DEFAULT - ReaderOrientation.REVERSE_PORTRAIT
        offered.forEach { RotationChoice.of(it)?.toOrientation() shouldBe it }
    }

    @Test
    fun `shows the default as nothing chosen`() {
        RotationChoice.of(ReaderOrientation.DEFAULT) shouldBe null
    }

    @Test
    fun `shows reverse portrait as locked portrait`() {
        RotationChoice.of(ReaderOrientation.REVERSE_PORTRAIT) shouldBe RotationChoice(Shape.PORTRAIT, locked = true)
    }

    @Test
    fun `keeps the lock when the shape changes`() {
        RotationChoice(Shape.PORTRAIT, locked = true).withShape(Shape.LANDSCAPE) shouldBe
            RotationChoice(Shape.LANDSCAPE, locked = true)
    }

    @Test
    fun `drops the lock with free rotation`() {
        RotationChoice(Shape.LANDSCAPE, locked = true).withShape(Shape.FREE) shouldBe
            RotationChoice(Shape.FREE, locked = false)
        RotationChoice(Shape.FREE, locked = false).withLockToggled() shouldBe RotationChoice(Shape.FREE, false)
    }

    @Test
    fun `toggles the lock`() {
        RotationChoice(Shape.PORTRAIT, locked = false).withLockToggled() shouldBe RotationChoice(Shape.PORTRAIT, true)
        RotationChoice(Shape.PORTRAIT, locked = true).withLockToggled() shouldBe RotationChoice(Shape.PORTRAIT, false)
    }
}
