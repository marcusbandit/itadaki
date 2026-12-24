package mihon.bandit.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import mihon.bandit.ui.segment
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.Info
import mihon.icons.materialsymbols.rounded.Public
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.Settings
import mihon.icons.materialsymbols.rounded.Verified
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** The background of an extension's row. One that doesn't load stands out, since its sources are missing. */
@Composable
internal fun extensionRowColor(extension: Extension): Color {
    val base = MaterialTheme.colorScheme.surfaceContainer
    if (extension !is Extension.NotLoaded) return base
    return MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f).compositeOver(base)
}

/** Asks for the permission to install extensions, on top of the extension list. */
@Composable
internal fun InstallPermissionCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(MR.strings.ext_permission_install_apps_warning),
        modifier = modifier
            .fillMaxWidth()
            .segment(isFirst = true, isLast = true, color = MaterialTheme.colorScheme.errorContainer)
            .clickable(onClick = onClick)
            .padding(16.dp),
        color = MaterialTheme.colorScheme.onErrorContainer,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/**
 * The buttons at the end of an extension's row. While it installs, the main button turns into its progress and
 * cancels it.
 */
@Composable
internal fun ExtensionActions(
    extension: Extension,
    installStep: InstallStep,
    onCancel: () -> Unit,
    onAction: () -> Unit,
    onSecondaryAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(start = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!installStep.isCompleted()) {
            InstallProgress(installStep = installStep, onCancel = onCancel)
            return@Row
        }

        secondaryAction(extension)?.let { (icon, label) ->
            IconButton(onClick = onSecondaryAction) {
                Icon(imageVector = icon, contentDescription = stringResource(label))
            }
        }

        val hasUpdate = extension is Extension.Installed && extension.hasUpdate
        when {
            installStep == InstallStep.Error -> {
                IconButton(
                    onClick = onAction,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Refresh,
                        contentDescription = stringResource(MR.strings.action_retry),
                    )
                }
            }
            extension is Extension.Available && extension.libVersion !in ExtensionLoader.SUPPORTED_LIB_VERSIONS -> {
                IconButton(onClick = onAction) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Info,
                        contentDescription = stringResource(MR.strings.ext_unsupported),
                    )
                }
            }
            extension is Extension.Available -> {
                FilledTonalIconButton(onClick = onAction) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Download,
                        contentDescription = stringResource(MR.strings.ext_install),
                    )
                }
            }
            hasUpdate -> {
                Button(onClick = onAction, contentPadding = CompactButtonPadding) {
                    Text(text = stringResource(MR.strings.ext_update))
                }
            }
            extension is Extension.NotLoaded && extension.reason is Extension.NotLoaded.Reason.Untrusted -> {
                FilledTonalButton(
                    onClick = onAction,
                    contentPadding = CompactButtonPadding,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Text(text = stringResource(MR.strings.ext_trust))
                }
            }
        }
    }
}

private val CompactButtonPadding = PaddingValues(horizontal = 16.dp)

/**
 * The button before the main one, if any. An untrusted extension is trusted with the main button, or with this one
 * when the main button updates it.
 */
private fun secondaryAction(extension: Extension): Pair<ImageVector, StringResource>? {
    return when (extension) {
        is Extension.Available -> {
            (MaterialSymbols.Rounded.Public to MR.strings.action_open_in_web_view)
                .takeIf { extension.sources.isNotEmpty() }
        }
        is Extension.Loaded -> MaterialSymbols.Rounded.Settings to MR.strings.action_settings
        is Extension.NotLoaded -> when {
            extension.reason !is Extension.NotLoaded.Reason.Untrusted -> {
                MaterialSymbols.Rounded.Info to MR.strings.ext_not_loaded_details
            }
            extension.hasUpdate -> MaterialSymbols.Rounded.Verified to MR.strings.ext_trust
            else -> null
        }
    }
}

@Composable
private fun InstallProgress(installStep: InstallStep, onCancel: () -> Unit) {
    val step = stringResource(
        when (installStep) {
            InstallStep.Pending -> MR.strings.ext_pending
            InstallStep.Installing -> MR.strings.ext_installing
            else -> MR.strings.ext_downloading
        },
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .semantics { stateDescription = step },
        contentAlignment = Alignment.Center,
    ) {
        if (installStep == InstallStep.Pending) {
            CircularProgressIndicator(
                progress = { 0f },
                modifier = Modifier.size(40.dp),
                strokeWidth = 3.dp,
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(40.dp), strokeWidth = 3.dp)
        }
        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Close,
                contentDescription = stringResource(MR.strings.action_cancel),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
