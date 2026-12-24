package mihon.bandit.hidden

import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference

class HiddenExtensionsTest {

    private val hidden = InMemoryPreference<Set<String>>("hidden", null, emptySet())
    private val alwaysIncognito = InMemoryPreference<Set<String>>("incognito_extensions", null, emptySet())
    private val incognito = InMemoryPreference("incognito_mode", null, false)

    private val hiddenExtensions = HiddenExtensions(
        preferenceStore = mockk { every { getStringSet(any(), any()) } returns hidden },
        basePreferences = mockk<BasePreferences> { every { incognitoMode } returns incognito },
        sourcePreferences = mockk<SourcePreferences> { every { incognitoExtensions } returns alwaysIncognito },
    )

    @Test
    fun `an extension that always reads in incognito only shows in incognito mode`() = runTest {
        alwaysIncognito.set(setOf("com.example.private"))

        hiddenExtensions.concealed.first() shouldBe setOf("com.example.private")

        incognito.set(true)
        hiddenExtensions.concealed.first() shouldBe emptySet()
    }

    @Test
    fun `an extension hidden by itself stays hidden once it no longer always reads in incognito`() = runTest {
        alwaysIncognito.set(setOf("com.example.private", "com.example.other"))
        hiddenExtensions.setHidden("com.example.private", hidden = true)

        alwaysIncognito.set(emptySet())

        hiddenExtensions.concealed.first() shouldBe setOf("com.example.private")
        hiddenExtensions.hiddenAlone.first() shouldBe setOf("com.example.private")
    }
}
