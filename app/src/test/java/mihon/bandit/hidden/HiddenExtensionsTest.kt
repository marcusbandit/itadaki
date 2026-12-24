package mihon.bandit.hidden

import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.model.Extension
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
    private val knownSources = InMemoryPreference<Set<String>>("sources", null, emptySet())
    private val incognito = InMemoryPreference("incognito_mode", null, false)

    private val hiddenExtensions = HiddenExtensions(
        preferenceStore = mockk {
            every { getStringSet("bandit_hidden_extensions", any()) } returns hidden
            every { getStringSet("bandit_hidden_extension_sources", any()) } returns knownSources
        },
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

    @Test
    fun `the sources of a hidden extension stay hidden once it is uninstalled`() = runTest {
        alwaysIncognito.set(setOf("com.example.private"))

        hiddenExtensions.rememberSources(
            listOf(extension("com.example.private", 1, 2), extension("com.example.public", 3)),
        )
        hiddenExtensions.rememberSources(emptyList())

        hiddenExtensions.concealedSources.first() shouldBe setOf(1L, 2L)

        incognito.set(true)
        hiddenExtensions.concealedSources.first() shouldBe emptySet()

        incognito.set(false)
        alwaysIncognito.set(emptySet())
        hiddenExtensions.concealedSources.first() shouldBe emptySet()
    }

    private fun extension(name: String, vararg sourceIds: Long): Extension.Loaded = mockk {
        every { pkgName } returns name
        every { sources } returns sourceIds.map { sourceId -> mockk { every { id } returns sourceId } }
    }
}
