package mihon.bandit.export

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class AdbCallerTest {

    @Test
    fun `only adb's shell and root may read the export`() {
        isAdbCaller(2000) shouldBe true
        isAdbCaller(0) shouldBe true
        isAdbCaller(1000) shouldBe false
        isAdbCaller(10217) shouldBe false
    }
}
