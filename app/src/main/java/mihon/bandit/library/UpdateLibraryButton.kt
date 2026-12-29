package mihon.bandit.library

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import mihon.bandit.ui.LocalAppBarButtonColor
import mihon.bandit.ui.LocalSideActions
import mihon.bandit.ui.SideButtonSize
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.IconButtonTokens
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds
import androidx.compose.ui.res.stringResource as androidStringResource

/**
 * Updates the checked ones of [categories], the library's sections and categories. Its arrow opens the menu that checks
 * them, and so does a long press, or a tap while none is.
 */
@Composable
internal fun UpdateLibraryButton(categories: List<Category>, onUpdate: (List<Category>) -> Unit) {
    val viewModel = metroViewModel<UpdateLibraryButtonViewModel>()
    val checkedKeys by viewModel.checkedKeys.collectAsStateWithLifecycle()
    val checked = categories.filter { LibraryLayout.pageKey(it) in checkedKeys }
    var menuShown by rememberSaveable { mutableStateOf(false) }

    val isBesidePage = LocalSideActions.current != null
    val updateHalf = @Composable {
        ButtonHalf(
            icon = MaterialSymbols.Rounded.Refresh,
            label = stringResource(MR.strings.action_update_library),
            shape = if (isBesidePage) TopHalfShape else StartHalfShape,
            enabled = categories.isNotEmpty(),
            onClick = { if (checked.isEmpty()) menuShown = true else onUpdate(checked) },
            onLongClick = { menuShown = true },
            modifier = if (isBesidePage) {
                Modifier.size(SideButtonSize)
            } else {
                Modifier.size(width = 38.dp, height = IconButtonTokens.StateLayerSize)
            },
        )
    }
    val listHalf = @Composable {
        Box {
            ButtonHalf(
                icon = MaterialSymbols.Rounded.KeyboardArrowDown,
                label = androidStringResource(R.string.bandit_choose_updates),
                shape = if (isBesidePage) BottomHalfShape else EndHalfShape,
                enabled = categories.isNotEmpty(),
                onClick = { menuShown = true },
                modifier = if (isBesidePage) {
                    Modifier.size(width = SideButtonSize, height = 34.dp)
                } else {
                    Modifier.size(width = 30.dp, height = IconButtonTokens.StateLayerSize)
                },
            )
            DropdownMenu(
                expanded = menuShown,
                onDismissRequest = { menuShown = false },
                offset = if (isBesidePage) SideMenuOffset else DpOffset.Zero,
            ) {
                categories.forEach { category ->
                    val isChecked = category in checked
                    DropdownMenuItem(
                        text = { Text(text = category.visualName) },
                        onClick = { viewModel.toggle(category) },
                        modifier = Modifier.semantics { toggleableState = ToggleableState(isChecked) },
                        leadingIcon = { Checkbox(checked = isChecked, onCheckedChange = null) },
                    )
                }
            }
        }
    }
    if (isBesidePage) {
        Column(verticalArrangement = Arrangement.spacedBy(HalvesGap)) {
            updateHalf()
            listHalf()
        }
    } else {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(HalvesGap),
        ) {
            updateHalf()
            listHalf()
        }
    }
}

private val HalvesGap = 2.dp
private val InnerCorner = 6.dp
private val OuterCorner = 28.dp
private val TopHalfShape = RoundedCornerShape(OuterCorner, OuterCorner, InnerCorner, InnerCorner)
private val BottomHalfShape = RoundedCornerShape(InnerCorner, InnerCorner, OuterCorner, OuterCorner)
private val StartHalfShape =
    RoundedCornerShape(topStart = OuterCorner, topEnd = InnerCorner, bottomEnd = InnerCorner, bottomStart = OuterCorner)
private val EndHalfShape =
    RoundedCornerShape(topStart = InnerCorner, topEnd = OuterCorner, bottomEnd = OuterCorner, bottomStart = InnerCorner)

/** Beside the button, which stands at the window's edge. */
private val SideMenuOffset = DpOffset(64.dp, (-90).dp)

@Composable
private fun ButtonHalf(
    icon: ImageVector,
    label: String,
    shape: Shape,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(LocalAppBarButtonColor.current)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = label)
    }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class UpdateLibraryButtonViewModel(private val layoutStore: LibraryLayoutStore) : ViewModel() {

    val checkedKeys: StateFlow<Set<String>> = layoutStore.changes()
        .map { it.update }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds),
            layoutStore.get().update,
        )

    fun toggle(category: Category) {
        layoutStore.update { it.toggleUpdate(category) }
    }
}
