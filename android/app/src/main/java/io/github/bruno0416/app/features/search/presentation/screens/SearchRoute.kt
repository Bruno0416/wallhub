package io.github.bruno0416.app.features.search.presentation.screens

import androidx.compose.animation.EnterExitState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bruno0416.app.app.bootstrap.App
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.features.search.presentation.state.SearchViewModel
import io.github.bruno0416.app.features.search.presentation.widgets.MoreFiltersActions
import io.github.bruno0416.motion.LocalHeroVisibilityScope
import kotlinx.coroutines.flow.first

/**
 * Entry point of the Search destination. It knows no routes: navigation arrives as callbacks.
 *
 * @param initialQuery the query Explore currently shows; used only when no draft was saved.
 * @param onBack leaves Search; the draft is kept by the ViewModel and its saved state.
 * @param onSubmit receives the query to run (the caller shows its results).
 * @param onOpenProviderSettings opens a provider's settings (to set up or fix its API key).
 * @param viewModelFactory overrides the factory of the composition root (tests).
 * @param savedPalettes the saved-palettes sheet from the app shell; null hides that entry.
 * @param initialTagName display name of [initialQuery]'s exact tag, when it has one.
 * @param onSubmitNamed when set, receives the query instead of [onSubmit], with the display name of
 * its exact tag (null when it searches no tag id), so the results screen can name it.
 * @param focusRequest moves when the field must take focus again (the Explore tab reselected).
 */
@Composable
fun SearchRoute(
    initialQuery: SearchQuery?,
    onBack: () -> Unit,
    onSubmit: (SearchQuery) -> Unit,
    onOpenProviderSettings: (ProviderId) -> Unit,
    modifier: Modifier = Modifier,
    viewModelFactory: ViewModelProvider.Factory? = null,
    savedPalettes: SavedPalettesSlot? = null,
    initialTagName: String? = null,
    onSubmitNamed: ((SearchQuery, String?) -> Unit)? = null,
    focusRequest: Long = 0L,
) {
    val context = LocalContext.current
    val factory = viewModelFactory ?: remember(initialQuery, initialTagName) {
        (context.applicationContext as App).container.searchViewModelFactory(initialQuery, initialTagName)
    }
    val viewModel: SearchViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    // A key set up in the provider settings must unlock the form when coming back; the draft stays.
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshProvider()
        onPauseOrDispose {}
    }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // Focus and keyboard come after the search bar has morphed into this field (no keyboard during
    // the transition, so the field is the same element from the first frame to the last).
    val visibility = LocalHeroVisibilityScope.current
    LaunchedEffect(visibility) {
        if (visibility != null) {
            val transition = visibility.transition
            snapshotFlow {
                transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
            }.first { it }
        }
        focusRequester.requestFocus()
        keyboard?.show()
    }
    // The Explore tab tapped again while this form is open: keep the draft, focus the field again.
    val initialFocusRequest = remember { focusRequest }
    LaunchedEffect(focusRequest) {
        if (focusRequest != initialFocusRequest) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    val actions = remember(viewModel, onBack, onSubmit, onOpenProviderSettings, onSubmitNamed) {
        val openSettings: () -> Unit = {
            viewModel.state.value.provider?.descriptor?.id?.let(onOpenProviderSettings)
        }
        val deliver: (SearchQuery, String?) -> Unit = { query, tagName ->
            if (onSubmitNamed != null) onSubmitNamed(query, tagName) else onSubmit(query)
        }
        val submitForm: () -> Unit = {
            viewModel.submit()?.let { query -> deliver(query, viewModel.submittedTagName(query)) }
        }
        SearchActions(
            onBack = onBack,
            onSubmit = submitForm,
            onRetry = viewModel::load,
            onTextChange = viewModel::setText,
            onClearText = viewModel::clearText,
            onUseRecent = { entry ->
                viewModel.setText(entry.text)
                submitForm()
            },
            onFillRecent = { entry -> viewModel.setText(entry.text) },
            onDeleteRecent = viewModel::deleteRecent,
            onClearRecents = viewModel::clearRecents,
            onToggleCategory = viewModel::toggleCategory,
            onApplyColour = viewModel::applyColour,
            onClearColour = viewModel::clearColour,
            onApplySort = viewModel::applySort,
            colourResolver = viewModel.colourResolver,
            onPickSuggestion = viewModel::addTag,
            onRemoveActiveTag = viewModel::removeActiveTag,
            onSelectCatalog = viewModel::setCatalog,
            onOpenSaveDialog = viewModel::openSaveDialog,
            onDismissSaveDialog = viewModel::dismissSaveDialog,
            onConfirmSave = viewModel::saveSearch,
            // A saved exact-tag search keeps only the tag id: its saved name names it.
            onRunSaved = { saved ->
                val query = viewModel.runSavedSearch(saved)
                deliver(query, saved.name.takeIf { query.tagId != null })
            },
            onDeleteSaved = viewModel::deleteSavedSearch,
            onOpenProviderSettings = openSettings,
            colours = ColourActions(
                onToggleColour = viewModel::toggleColour,
                onAddColour = viewModel::addColour,
                onRemoveColour = viewModel::removeColour,
                onPaletteMatch = viewModel::setPaletteMatch,
                onApplyColours = viewModel::applyColours,
            ),
            filters = MoreFiltersActions(
                onOrientation = viewModel::setOrientation,
                onFit = viewModel::setFitMyScreen,
                onResolutionMode = viewModel::setResolutionMode,
                onWidth = viewModel::setResolutionWidth,
                onHeight = viewModel::setResolutionHeight,
                onPreset = viewModel::applyResolutionPreset,
                onRatio = viewModel::setRatio,
                onTags = viewModel::setTags,
                onToggleRating = viewModel::toggleRating,
                onFileType = viewModel::setFileType,
                onReset = viewModel::resetFilters,
                onOpenProviderSettings = openSettings,
            ),
        )
    }
    SearchScreen(
        state = state,
        actions = actions,
        focusRequester = focusRequester,
        modifier = modifier,
        savedPalettes = savedPalettes,
    )
}
