package mihon.bandit.library

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Sync
import mihon.icons.materialsymbols.rounded.SyncDisabled

/** Says whether a page of the unfolded phone's settings is the folded one's too, and changes it. */
@Composable
internal fun SyncButton(isSynced: Boolean, onSyncedChange: (Boolean) -> Unit) {
    ToggleButton(
        checked = isSynced,
        onCheckedChange = onSyncedChange,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        Icon(
            imageVector = if (isSynced) MaterialSymbols.Rounded.Sync else MaterialSymbols.Rounded.SyncDisabled,
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize),
        )
        Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
        Text(
            text = stringResource(
                if (isSynced) R.string.bandit_settings_synced else R.string.bandit_settings_not_synced,
            ),
        )
    }
}
