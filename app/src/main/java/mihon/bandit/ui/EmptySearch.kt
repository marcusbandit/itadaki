package mihon.bandit.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager

/**
 * Calls [onLeave] once a search field that [isEmpty] loses the focus it had, or goes away with it, such as with a
 * change of tab. A turn or a fold of the phone rebuilds the field, which then gets its focus back instead.
 */
@Composable
internal fun Modifier.leaveEmptySearch(isEmpty: () -> Boolean, onLeave: () -> Unit): Modifier {
    var hadFocus by remember { mutableStateOf(false) }
    val currentIsEmpty by rememberUpdatedState(isEmpty)
    val currentOnLeave by rememberUpdatedState(onLeave)
    val activity = LocalActivity.current
    val leaveIfEmpty = {
        if (currentIsEmpty() && activity?.isChangingConfigurations != true) currentOnLeave()
    }
    DisposableEffect(Unit) {
        onDispose { if (hadFocus) leaveIfEmpty() }
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (currentIsEmpty()) focusRequester.requestFocus()
    }
    return focusRequester(focusRequester).onFocusChanged {
        if (it.isFocused) {
            hadFocus = true
        } else if (hadFocus) {
            hadFocus = false
            leaveIfEmpty()
        }
    }
}

/** Takes the focus from the search field at a press on this content while there's nothing in the [searchQuery] yet. */
@Composable
internal fun Modifier.endsEmptySearchOnPress(searchQuery: String?): Modifier {
    if (searchQuery == null || searchQuery.isNotEmpty()) return this
    val focusManager = LocalFocusManager.current
    return pointerInput(focusManager) {
        awaitEachGesture {
            val _ = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            focusManager.clearFocus()
        }
    }
}
