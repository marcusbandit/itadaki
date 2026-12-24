package mihon.bandit.hidden

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.model.Extension
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.minusAssign
import tachiyomi.core.common.preference.plusAssign

/**
 * The extensions the reader keeps out of sight, by package name, which only incognito mode shows: the ones hidden by
 * themselves and the ones that always read in incognito.
 */
@Inject
@SingleIn(AppScope::class)
class HiddenExtensions(
    preferenceStore: PreferenceStore,
    basePreferences: BasePreferences,
    sourcePreferences: SourcePreferences,
) {

    private val preference = preferenceStore.getStringSet("bandit_hidden_extensions", emptySet())

    private val alwaysIncognito = sourcePreferences.incognitoExtensions

    /** The ones hidden by themselves, whether or not they always read in incognito. */
    val hiddenAlone: Flow<Set<String>> = preference.changes().distinctUntilChanged()

    val packages: Flow<Set<String>> = combine(hiddenAlone, alwaysIncognito.changes()) { hidden, incognito ->
        hidden + incognito
    }
        .distinctUntilChanged()

    val incognito: Flow<Boolean> = basePreferences.incognitoMode.changes()

    /** The extensions that nothing may show right now: all the hidden ones, or none in incognito mode. */
    val concealed: Flow<Set<String>> = combine(packages, incognito) { hiddenPackages, isIncognito ->
        if (isIncognito) emptySet() else hiddenPackages
    }
        .distinctUntilChanged()

    fun <T : Extension> conceal(extensions: Flow<List<T>>): Flow<List<T>> {
        return combine(extensions, concealed) { list, concealedPackages ->
            list.filterNot { it.pkgName in concealedPackages }
        }
    }

    fun isHidden(extension: Extension): Boolean = extension.pkgName in preference.get() + alwaysIncognito.get()

    fun setHidden(pkgName: String, hidden: Boolean) {
        if (hidden) preference += pkgName else preference -= pkgName
    }
}
