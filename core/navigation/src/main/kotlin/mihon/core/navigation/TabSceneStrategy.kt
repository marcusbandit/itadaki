package mihon.core.navigation

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope

private data class TabScene(
    override val previousEntries: List<NavEntry<NavKey>>,
    private val entry: NavEntry<NavKey>,
) : Scene<NavKey> {
    override val key: Any = entry.contentKey
    override val entries: List<NavEntry<NavKey>> = listOf(entry)
    override val content: @Composable () -> Unit = { entry.Content() }
}

/** Shows one tab. Unless [canGoBack], going back is left to what's around the tabs, such as a series beside them. */
class TabSceneStrategy(private val canGoBack: Boolean) : SceneStrategy<NavKey> {

    override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey> {
        return TabScene(
            previousEntries = if (canGoBack) entries.dropLast(1) else emptyList(),
            entry = entries.last(),
        )
    }
}
