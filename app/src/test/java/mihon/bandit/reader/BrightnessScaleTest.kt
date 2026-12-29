package mihon.bandit.reader

import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class BrightnessScaleTest {

    @Test
    fun `runs from the darkest overlay to full brightness`() {
        BrightnessScale.toStored(0) shouldBe -75
        BrightnessScale.toStored(100) shouldBe 100
        BrightnessScale.fromStored(-75) shouldBe 0
        BrightnessScale.fromStored(100) shouldBe 100
    }

    @Test
    fun `gives the darkest fifth to the overlay and the rest to the backlight`() {
        BrightnessScale.toStored(19) shouldBeLessThan 0
        BrightnessScale.toStored(20) shouldBe 1
    }

    @Test
    fun `never lands on the phone's own brightness`() {
        (0..100).forEach { BrightnessScale.toStored(it) shouldNotBe 0 }
    }

    @Test
    fun `goes up with every step`() {
        (1..100).forEach { BrightnessScale.toStored(it) shouldBeGreaterThan BrightnessScale.toStored(it - 1) }
    }

    @Test
    fun `reads back every step it stores`() {
        (0..100).forEach { BrightnessScale.fromStored(BrightnessScale.toStored(it)) shouldBe it }
    }

    @Test
    fun `shows every stored value on the scale`() {
        (-75..100).forEach { BrightnessScale.fromStored(it) shouldBeInRange 0..100 }
        BrightnessScale.fromStored(-1) shouldBe 19
        BrightnessScale.fromStored(1) shouldBe 20
    }

    @Test
    fun `starts a value that was never set halfway`() {
        BrightnessScale.fromStored(0) shouldBe 50
    }

    @Test
    fun `keeps steps outside the scale at its ends`() {
        BrightnessScale.toStored(-3) shouldBe -75
        BrightnessScale.toStored(130) shouldBe 100
    }
}
