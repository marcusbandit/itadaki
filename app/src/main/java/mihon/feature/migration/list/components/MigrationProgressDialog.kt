package mihon.feature.migration.list.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.manga.components.MangaCover
import mihon.feature.migration.list.models.MigrationProgress
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowForward
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun MigrationProgressDialog(
    progress: MigrationProgress,
    exitMigration: () -> Unit,
) {
    BasicAlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        MigrationProgressCard(progress = progress, onCancel = exitMigration)
    }
}

/** The series on its way from one source to the other, and how many of them are done. */
@Composable
fun MigrationProgressCard(
    progress: MigrationProgress,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.widthIn(max = 360.dp),
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
        ) {
            MovingSeries(
                progress = progress,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            )
            MigrationProgressBar(finished = progress.finished, total = progress.total)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (progress.total > 1) "${progress.finished}/${progress.total}" else "",
                    modifier = Modifier.weight(1f),
                    color = AlertDialogDefaults.textContentColor,
                    style = MaterialTheme.typography.labelLarge,
                )
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(MR.strings.migrationListScreen_progressDialog_cancelLabel))
                }
            }
        }
    }
}

@Composable
private fun MovingSeries(progress: MigrationProgress, modifier: Modifier = Modifier) {
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    AnimatedContent(
        targetState = progress,
        modifier = modifier,
        transitionSpec = {
            val enter = slideInHorizontally(slideSpec) { forward * it / 3 } + fadeIn(fadeSpec)
            val exit = slideOutHorizontally(slideSpec) { -forward * it / 3 } + fadeOut(fadeSpec)
            enter togetherWith exit
        },
        contentKey = { it.current.id },
        label = "movingSeries",
    ) { moving ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SeriesInSource(
                    manga = moving.current,
                    source = moving.currentSource,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = MaterialSymbols.AutoMirroredRounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                SeriesInSource(
                    manga = moving.target,
                    source = moving.targetSource,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Text(
                text = moving.current.title,
                color = AlertDialogDefaults.titleContentColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun SeriesInSource(manga: Manga, source: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.widthIn(max = 96.dp),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MangaCover.Book(
            data = manga,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
        )
        Text(
            text = source,
            color = AlertDialogDefaults.textContentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun MigrationProgressBar(finished: Int, total: Int) {
    // One series has no steps to count
    if (total <= 1) {
        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        return
    }
    val fraction by animateFloatAsState(
        targetValue = finished / total.toFloat(),
        animationSpec = WavyProgressIndicatorDefaults.ProgressAnimationSpec,
        label = "migrationProgress",
    )
    LinearWavyProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
}
