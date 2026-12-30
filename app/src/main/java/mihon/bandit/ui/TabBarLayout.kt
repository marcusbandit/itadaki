package mihon.bandit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import mihon.presentation.core.util.isTabletUi
import tachiyomi.presentation.core.components.material.LocalFloatingBarInsets

/** From here there's room for a tab's buttons above the upright tab bar. */
private val SideActionsMinHeight = 640.dp

/** Whether the window is wide and tall enough for the tab bar to stand upright with a tab's buttons above it. */
@Composable
internal fun hasSideActions(): Boolean {
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    return isTabletUi() && windowHeight >= SideActionsMinHeight
}

/**
 * Shows [sideTabs] upright beside [content], or [floatingTabs] over the bottom of it, whose scaffolds keep room for them
 * even while they aren't visible.
 */
@Composable
internal fun TabBarLayout(
    isUpright: Boolean,
    isFloatingBarVisible: Boolean,
    sideTabs: @Composable () -> Unit,
    floatingTabs: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val hasSideActions = hasSideActions()
    val sideActions = remember { SideActions() }
    Surface(color = MaterialTheme.colorScheme.background) {
        Row {
            if (isUpright) {
                SideTabBar(
                    top = { sideActions.Buttons() },
                    middle = { sideActions.Search() },
                    tabs = sideTabs,
                )
            }
            val besideInsets = if (isUpright) {
                WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start)
            } else {
                WindowInsets()
            }
            Box(modifier = Modifier.weight(1f).consumeWindowInsets(besideInsets)) {
                // In one place for both bars, or its saved state would be lost when the phone folds
                CompositionLocalProvider(
                    LocalFloatingBarInsets provides if (isUpright) WindowInsets() else FloatingBarInsets,
                    LocalSideActions provides sideActions.takeIf { hasSideActions },
                    content = content,
                )
                if (!isUpright) {
                    FloatingTabBar(
                        isVisible = isFloatingBarVisible,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        tabs = floatingTabs,
                    )
                }
            }
        }
    }
}
