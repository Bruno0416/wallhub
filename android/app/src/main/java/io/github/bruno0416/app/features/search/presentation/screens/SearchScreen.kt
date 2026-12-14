package io.github.bruno0416.app.features.search.presentation.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.SavedSearch
import io.github.bruno0416.app.core.model.SearchHistoryEntry
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.shared.colorpicker.NearestColourResolver
import io.github.bruno0416.app.shared.colorpicker.ColorPickerSheet
import io.github.bruno0416.app.features.search.domain.effectiveSort
import io.github.bruno0416.app.features.search.domain.effectiveTimeRange
import io.github.bruno0416.app.features.search.domain.sortsAllowed
import io.github.bruno0416.app.features.search.presentation.widgets.ActiveTagSection
import io.github.bruno0416.app.features.search.presentation.widgets.SuggestionsPausedNote
import io.github.bruno0416.app.features.search.presentation.state.SearchLoad
import io.github.bruno0416.app.features.search.presentation.state.SearchUiState
import io.github.bruno0416.app.features.search.presentation.widgets.CatalogSection
import io.github.bruno0416.app.features.search.presentation.widgets.CategorySection
import io.github.bruno0416.app.features.search.presentation.widgets.PaletteSelection
import io.github.bruno0416.app.features.search.presentation.widgets.SavedPalettesEntry
import io.github.bruno0416.app.features.search.presentation.widgets.SaveSearchNameDialog
import io.github.bruno0416.app.features.search.presentation.widgets.SavedSearchSection
import io.github.bruno0416.app.features.search.presentation.widgets.SearchSetupState
import io.github.bruno0416.app.features.search.presentation.widgets.TagSuggestionSection
import io.github.bruno0416.app.features.search.presentation.widgets.ColourSection
import io.github.bruno0416.app.features.search.presentation.widgets.MoreFiltersActions
import io.github.bruno0416.app.features.search.presentation.widgets.MoreFiltersCard
import io.github.bruno0416.app.features.search.presentation.widgets.RecentSection
import io.github.bruno0416.app.features.search.presentation.widgets.SearchField
import io.github.bruno0416.app.features.search.presentation.widgets.SearchTags
import io.github.bruno0416.app.features.search.presentation.widgets.SortSection
import io.github.bruno0416.app.features.search.presentation.widgets.SortSheet
import io.github.bruno0416.app.features.search.presentation.widgets.toUiKind
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.ErrorState
import io.github.bruno0416.app.shared.components.fullWidthButton

/** Everything the Search screen can ask for; the route binds it to the ViewModel. */
class SearchActions(
    val onBack: () -> Unit,
    val onSubmit: () -> Unit,
    val onRetry: () -> Unit,
    val onTextChange: (String) -> Unit,
    val onClearText: () -> Unit,
    val onUseRecent: (SearchHistoryEntry) -> Unit,
    val onFillRecent: (SearchHistoryEntry) -> Unit,
    val onDeleteRecent: (SearchHistoryEntry) -> Unit,
    val onClearRecents: () -> Unit,
    val onToggleCategory: (io.github.bruno0416.app.core.model.WallpaperCategory) -> Unit,
    val onApplyColour: (Int) -> Unit,
    val onClearColour: () -> Unit,
    val onApplySort: (io.github.bruno0416.app.core.model.SortKey, io.github.bruno0416.app.core.model.TimeRange?) -> Unit,
    val colourResolver: NearestColourResolver,
    val filters: MoreFiltersActions,
    val onPickSuggestion: (TagSuggestion) -> Unit,
    val onRemoveActiveTag: () -> Unit,
    val onSelectCatalog: (Catalog) -> Unit,
    val onOpenSaveDialog: () -> Unit,
    val onDismissSaveDialog: () -> Unit,
    val onConfirmSave: (String) -> Unit,
    val onRunSaved: (SavedSearch) -> Unit,
    val onDeleteSaved: (SavedSearch) -> Unit,
    val onOpenProviderSettings: () -> Unit,
    val colours: ColourActions,
)

/** Palette intents of the form. */
class ColourActions(
    /** A quick swatch in palette mode: selects or deselects it. */
    val onToggleColour: (Int) -> Unit,
    /** A colour from the wheel in palette mode: added to the selection. */
    val onAddColour: (Int) -> Unit,
    val onRemoveColour: (Int) -> Unit,
    val onPaletteMatch: (PaletteMatch) -> Unit,
    /** The colours of a saved palette. */
    val onApplyColours: (List<Int>) -> Unit,
)

/**
 * The Search form. One text field (the target of the Explore search bar's hero transition), the
 * sections below it, and a Search button pinned above the keyboard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    state: SearchUiState,
    actions: SearchActions,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    savedPalettes: SavedPalettesSlot? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var showSort by rememberSaveable { mutableStateOf(false) }
    var showWheel by rememberSaveable { mutableStateOf(false) }
    var showPalettes by rememberSaveable { mutableStateOf(false) }
    val multiColour = state.colourControls?.multiColour == true
    val provider = state.provider
    val hint = provider?.let { stringResource(R.string.search_hint, it.descriptor.displayName) }
        ?: stringResource(R.string.search_hint_generic)
    val submit: () -> Unit = {
        if (state.canSubmit) {
            keyboard?.hide()
            actions.onSubmit()
        } else {
            keyboard?.hide()
        }
    }

    // Back closes the keyboard first (numeric fields included); a second Back leaves Search.
    val imeVisible = WindowInsets.isImeVisible
    BackHandler(enabled = imeVisible) {
        keyboard?.hide()
        focus.clearFocus()
    }

    Column(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
        Spacer(Modifier.height(Dimens.space8))
        SearchField(
            text = state.draft.text,
            hint = hint,
            onTextChange = actions.onTextChange,
            onClear = actions.onClearText,
            onBack = {
                keyboard?.hide()
                focus.clearFocus()
                actions.onBack()
            },
            onSearch = submit,
            focusRequester = focusRequester,
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (val load = state.load) {
                SearchLoad.Loading -> AppLoadingIndicator(modifier = Modifier.align(Alignment.Center))
                is SearchLoad.Failed -> ErrorState(
                    kind = load.kind.toUiKind(),
                    onRetry = actions.onRetry,
                    title = stringResource(R.string.search_load_failed),
                    modifier = Modifier.align(Alignment.Center),
                )
                SearchLoad.Ready -> if (state.needsApiKey) {
                    SearchSetupState(
                        providerName = provider?.descriptor?.displayName.orEmpty(),
                        onOpenSettings = actions.onOpenProviderSettings,
                        modifier = Modifier.align(Alignment.Center),
                        account = state.needsAccount,
                    )
                } else FormSections(
                    state = state,
                    actions = actions,
                    onOpenSort = { keyboard?.hide(); showSort = true },
                    onOpenWheel = { focus.clearFocus(); keyboard?.hide(); showWheel = true },
                    onOpenPalettes = if (savedPalettes != null) {
                        { focus.clearFocus(); keyboard?.hide(); showPalettes = true }
                    } else {
                        null
                    },
                )
            }
        }
        Button(
            onClick = submit,
            enabled = state.canSubmit,
            modifier = Modifier
                .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space12)
                .fullWidthButton()
                .testTag(SearchTags.Submit),
        ) {
            Icon(AppIcons.Search.regular, contentDescription = null, modifier = Modifier.size(Dimens.icon))
            Text(text = stringResource(R.string.search_action), modifier = Modifier.padding(start = Dimens.space8))
        }
    }

    state.saveDialog?.let { dialog ->
        SaveSearchNameDialog(dialog = dialog, onConfirm = actions.onConfirmSave, onDismiss = actions.onDismissSaveDialog)
    }
    val caps = state.capabilities
    if (showSort && caps != null) {
        SortSheet(
            sorts = state.draft.sortsAllowed(caps),
            timeRanges = caps.timeRanges,
            initialSort = state.draft.effectiveSort(caps),
            initialRange = state.draft.effectiveTimeRange(caps),
            onDone = { sort, range ->
                showSort = false
                actions.onApplySort(sort, range)
            },
            onDismiss = { showSort = false },
        )
    }
    if (showWheel) {
        ColorPickerSheet(
            initial = if (multiColour) null else state.draft.requestedColor,
            resolver = actions.colourResolver,
            onApply = { colour ->
                showWheel = false
                if (multiColour) actions.colours.onAddColour(colour) else actions.onApplyColour(colour)
            },
            onDismiss = { showWheel = false },
        )
    }
    if (showPalettes && savedPalettes != null && state.hasColourFilter) {
        savedPalettes.Sheet(
            currentColours = state.draft.selectedColours,
            multiColour = multiColour,
            onApply = { colours ->
                showPalettes = false
                actions.colours.onApplyColours(colours)
            },
            onDismiss = { showPalettes = false },
        )
    }
}

@Composable
private fun FormSections(
    state: SearchUiState,
    actions: SearchActions,
    onOpenSort: () -> Unit,
    onOpenWheel: () -> Unit,
    onOpenPalettes: (() -> Unit)?,
) {
    val caps = state.capabilities ?: return
    val controls = state.controls ?: return
    val draft = state.draft
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        val activeTag = draft.activeTag?.takeIf { caps.tagIdFilter }
        if (activeTag != null) ActiveTagSection(tag = activeTag, onRemove = actions.onRemoveActiveTag)
        TagSuggestionSection(suggestions = state.suggestions, onPick = actions.onPickSuggestion)
        state.suggestionsPausedMs?.let { SuggestionsPausedNote(pausedMs = it) }
        if (draft.text.isBlank() && activeTag == null) {
            RecentSection(
                recents = state.recents,
                onUse = actions.onUseRecent,
                onFill = actions.onFillRecent,
                onDelete = actions.onDeleteRecent,
                onClear = actions.onClearRecents,
            )
        }
        CategorySection(
            available = caps.categories,
            selected = draft.categories.ifEmpty { caps.defaultCategories },
            onToggle = actions.onToggleCategory,
        )
        CatalogSection(capabilities = caps, selected = draft.catalog, onSelect = actions.onSelectCatalog)
        val colourControls = state.colourControls
        if (colourControls != null && colourControls.any) {
            val multi = colourControls.multiColour
            ColourSection(
                quickColours = state.quickColours,
                selected = draft.selectedColours,
                applied = draft.providerColor,
                controls = colourControls,
                onPick = if (multi) actions.colours.onToggleColour else actions.onApplyColour,
                onOpenWheel = onOpenWheel,
                onClear = actions.onClearColour,
            ) {
                if (multi) {
                    PaletteSelection(
                        selected = draft.selectedColours,
                        match = draft.paletteMatch,
                        onRemove = actions.colours.onRemoveColour,
                        onAdd = onOpenWheel,
                        onMatch = actions.colours.onPaletteMatch,
                    )
                }
                if (onOpenPalettes != null) SavedPalettesEntry(onOpen = onOpenPalettes)
            }
        }
        if (caps.sorts.size > 1) {
            SortSection(
                sort = draft.effectiveSort(caps),
                timeRange = draft.effectiveTimeRange(caps),
                onOpen = onOpenSort,
            )
        }
        // An exact tag carries no other tag and no file type: those controls are not offered then.
        val formControls = if (activeTag != null) controls.copy(tags = false, fileTypes = emptyList()) else controls
        if (formControls.any) {
            MoreFiltersCard(state = state, controls = formControls, actions = actions.filters)
        }
        SavedSearchSection(
            saved = state.savedSearches,
            canSaveCurrent = state.canSubmit,
            onRun = actions.onRunSaved,
            onDelete = actions.onDeleteSaved,
            onSaveCurrent = actions.onOpenSaveDialog,
        )
        Spacer(Modifier.height(Dimens.space8))
    }
}
