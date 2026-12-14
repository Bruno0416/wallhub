package io.github.bruno0416.app.features.hiddentags.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsEvent
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsLoad
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsUiState
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsViewModel
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.ClearHiddenTagsDialog
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagEditorActions
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagEditorDialog
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagsList
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagsListActions
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.hiddenTagScopeLabel
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.message
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.ErrorState
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenu
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenuItem
import io.github.bruno0416.app.shared.components.menu.MenuItemPosition
import io.github.bruno0416.app.shared.components.menu.menuAnchorSemantics
import io.github.bruno0416.app.shared.components.menu.menuAnchorStateDescription
import io.github.bruno0416.app.shared.errors.toErrorUiKind

object HiddenTagsScreenTags {
    const val Add = "hidden_tags_add"
    const val More = "hidden_tags_more"
    const val ClearAll = "hidden_tags_clear_all"
}

/**
 * Settings → Hidden tags: the user's list of tags whose wallpapers are left out of remote feeds.
 * [factory] comes from the composition root (`AppContainer.hiddenTagsViewModelFactory()`).
 */
@Composable
fun HiddenTagsRoute(
    factory: ViewModelProvider.Factory,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HiddenTagsViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val currentViewModel by rememberUpdatedState(viewModel)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HiddenTagsEvent.Deleted -> {
                    val result = snackbar.showSnackbar(
                        message = resources.getString(R.string.hidden_tags_deleted, event.tag.name),
                        actionLabel = resources.getString(R.string.hidden_tags_undo),
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) currentViewModel.undoDelete(event.tag)
                }
                is HiddenTagsEvent.Cleared -> snackbar.showSnackbar(
                    resources.getQuantityString(R.plurals.hidden_tags_cleared, event.count, event.count),
                )
                is HiddenTagsEvent.Failed -> snackbar.showSnackbar(event.error.message(resources))
            }
        }
    }
    HiddenTagsScreen(
        state = state,
        viewModel = viewModel,
        snackbar = snackbar,
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HiddenTagsScreen(
    state: HiddenTagsUiState,
    viewModel: HiddenTagsViewModel,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val ready = state.load == HiddenTagsLoad.Ready
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.hidden_tags_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back.regular, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    if (ready && state.tags.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier
                                    .testTag(HiddenTagsScreenTags.More)
                                    .menuAnchorSemantics(menuOpen, menuAnchorStateDescription(menuOpen)) { menuOpen = it },
                            ) {
                                Icon(AppIcons.More.regular, contentDescription = stringResource(R.string.hidden_tags_more))
                            }
                            ExpressiveMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                ExpressiveMenuItem(
                                    text = stringResource(R.string.hidden_tags_clear_all),
                                    onClick = { menuOpen = false; viewModel.requestClear() },
                                    position = MenuItemPosition.Single,
                                    leadingIcon = AppIcons.Delete.regular,
                                    destructive = true,
                                    modifier = Modifier.testTag(HiddenTagsScreenTags.ClearAll),
                                )
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (ready) {
                ExtendedFloatingActionButton(
                    onClick = viewModel::startAdd,
                    icon = { Icon(AppIcons.Add.regular, contentDescription = null) },
                    text = { Text(stringResource(R.string.hidden_tags_add)) },
                    modifier = Modifier.testTag(HiddenTagsScreenTags.Add),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            when (val load = state.load) {
                HiddenTagsLoad.Loading -> AppLoadingIndicator(modifier = Modifier.align(Alignment.Center))
                is HiddenTagsLoad.Failed -> ErrorState(
                    kind = load.kind.toErrorUiKind(),
                    onRetry = viewModel::load,
                    modifier = Modifier.align(Alignment.Center),
                )
                HiddenTagsLoad.Ready -> HiddenTagsList(
                    state = state,
                    actions = HiddenTagsListActions(
                        onMasterSwitch = viewModel::setEnabled,
                        onEdit = viewModel::startEdit,
                        onToggle = viewModel::setTagEnabled,
                        onDelete = viewModel::delete,
                    ),
                    // Room below the last row so the floating button never covers it.
                    contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + Dimens.space64 + Dimens.space40),
                )
            }
        }
    }
    state.editor?.let { editor ->
        HiddenTagEditorDialog(
            editor = editor,
            scopes = state.scopes,
            scopeLabel = { hiddenTagScopeLabel(it, state) },
            actions = HiddenTagEditorActions(
                onName = viewModel::setName,
                onScope = viewModel::setScope,
                onSave = viewModel::saveEditor,
                onDismiss = viewModel::dismissEditor,
            ),
        )
    }
    if (state.confirmClear) {
        ClearHiddenTagsDialog(count = state.tags.size, onConfirm = viewModel::confirmClear, onDismiss = viewModel::dismissClear)
    }
}
