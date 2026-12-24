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
import kotlinx.coroutines.flow.filter
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.minusAssign
import tachiyomi.core.common.preference.plusAssign
import tachiyomi.domain.history.model.HistoryWithRelations

/**
 * The extensions the reader keeps out of sight, by package name, which only incognito mode shows: the ones hidden by
 * themselves and the ones that always read in incognito.
 */
@Inject
@SingleIn(AppScope::class)
class HiddenExtensions(
    preferenceStore: PreferenceStore,
    private val basePreferences: BasePreferences,
    sourcePreferences: SourcePreferences,
) {

    private val preference = preferenceStore.getStringSet("bandit_hidden_extensions", emptySet())

    private val alwaysIncognito = sourcePreferences.incognitoExtensions

    /** Package name and source id of the hidden extensions' sources, for once an extension is no longer installed. */
    private val knownSources = preferenceStore.getStringSet("bandit_hidden_extension_sources", emptySet())

    /** The ones hidden by themselves, whether or not they always read in incognito. */
    val hiddenAlone: Flow<Set<String>> = preference.changes().distinctUntilChanged()

    val packages: Flow<Set<String>> = combine(hiddenAlone, alwaysIncognito.changes()) { hidden, incognitoPackages ->
        hidden + incognitoPackages
    }
        .distinctUntilChanged()

    val incognito: Flow<Boolean> = basePreferences.incognitoMode.changes()

    /** The extensions that nothing may show right now: all the hidden ones, or none in incognito mode. */
    val concealed: Flow<Set<String>> = combine(packages, incognito) { hiddenPackages, isIncognito ->
        if (isIncognito) emptySet() else hiddenPackages
    }
        .distinctUntilChanged()

    /** The sources of the [concealed] extensions that were installed at some point while hidden. */
    val concealedSources: Flow<Set</* Source */ Long>> =
        combine(knownSources.changes().filter { knownSources.isSet() }, concealed) { known, packages ->
            known.map { it.split(' ') }
                .filter { (pkgName) -> pkgName in packages }
                .mapTo(HashSet()) { (_, sourceId) -> sourceId.toLong() }
        }
            .distinctUntilChanged()

    /** [history] without what was read from [concealed] extensions. It doesn't wait for the extensions to load. */
    fun concealHistory(history: Flow<List<HistoryWithRelations>>): Flow<List<HistoryWithRelations>> {
        return combine(history, concealedSources) { list, ids -> list.filterNot { it.coverData.sourceId in ids } }
    }

    fun <T : Extension> conceal(extensions: Flow<List<T>>): Flow<List<T>> {
        return combine(extensions, concealed) { list, concealedPackages ->
            list.filterNot { it.pkgName in concealedPackages }
        }
    }

    fun isHidden(extension: Extension): Boolean = extension.pkgName in preference.get() + alwaysIncognito.get()

    fun isConcealed(extension: Extension): Boolean = isHidden(extension) && !basePreferences.incognitoMode.get()

    fun rememberSources(extensions: List<Extension.Loaded>) {
        val hiddenSources = extensions.filter(::isHidden)
            .flatMap { extension -> extension.sources.map { "${extension.pkgName} ${it.id}" } }
        val known = knownSources.get()
        if (!knownSources.isSet() || !known.containsAll(hiddenSources)) knownSources.set(known + hiddenSources)
    }

    fun setHidden(pkgName: String, hidden: Boolean) {
        if (hidden) preference += pkgName else preference -= pkgName
    }
}
