package mihon.bandit.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.R

/** The hiatus menu entry for [selection]: ends its hiatus when all of it is on one, and otherwise marks it. */
@Composable
internal fun hiatusSelectionAction(
    selection: Set</* Manga */ Long>,
    hiatusIds: Set</* Manga */ Long>,
    onMarkHiatus: (onHiatus: Boolean) -> Unit,
): AppBar.OverflowAction {
    val allOnHiatus = selection.all { it in hiatusIds }
    val title = if (allOnHiatus) R.string.bandit_action_remove_hiatus else R.string.bandit_action_mark_hiatus
    return AppBar.OverflowAction(
        title = stringResource(title),
        onClick = { onMarkHiatus(!allOnHiatus) },
    )
}
