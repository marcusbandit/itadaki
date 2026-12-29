package mihon.bandit.ui

import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/** Where the app bars of the tabs put their buttons instead, or null when they keep them. */
val LocalSideActions = compositionLocalOf<SideActions?> { null }

internal val SideButtonSize = 56.dp

/** The buttons of the tab on screen, shown beside it. */
@Stable
class SideActions {
    private class Bar(context: CompositionLocalContext, buttons: @Composable RowScope.() -> Unit) {
        var context by mutableStateOf(context)
        var buttons by mutableStateOf(buttons)
    }

    private var shown by mutableStateOf<Bar?>(null)

    /** Called by an app bar, which shows [buttons] here for as long as it's there itself. */
    @Composable
    fun Put(buttons: @Composable RowScope.() -> Unit) {
        val context = currentCompositionLocalContext
        val bar = remember { Bar(context, buttons) }
        SideEffect {
            bar.context = context
            bar.buttons = buttons
        }
        // A tab that is still animating out is there too, but its buttons aren't
        val isStaying = LocalNavAnimatedContentScope.current.transition.targetState == EnterExitState.Visible
        DisposableEffect(bar, isStaying) {
            if (isStaying) shown = bar
            onDispose { if (shown == bar) shown = null }
        }
    }

    @Composable
    fun Content() {
        val bar = shown ?: return
        key(bar) {
            CompositionLocalProvider(bar.context) {
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                    LocalAppBarButtonSize provides SideButtonSize,
                ) {
                    // One button wide, so each gets a line, and the buttons still get the row they're written for
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        bar.buttons(this)
                    }
                }
            }
        }
    }
}
