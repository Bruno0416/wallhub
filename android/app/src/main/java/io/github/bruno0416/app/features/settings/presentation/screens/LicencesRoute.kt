package io.github.bruno0416.app.features.settings.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.GroupPosition
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.features.settings.domain.LicenceComponent
import io.github.bruno0416.app.features.settings.domain.LicenceGroupKind
import io.github.bruno0416.app.features.settings.domain.LicenceRepository
import io.github.bruno0416.app.features.settings.presentation.state.LicenceDetailUiState
import io.github.bruno0416.app.features.settings.presentation.state.LicenceDetailViewModel
import io.github.bruno0416.app.features.settings.presentation.state.LicencesUiState
import io.github.bruno0416.app.features.settings.presentation.state.LicencesViewModel
import io.github.bruno0416.app.shared.components.GroupedListItem
import io.github.bruno0416.app.shared.components.GroupedListTrailingIcon
import io.github.bruno0416.app.shared.components.ListSectionTitle

const val LicencesListTag = "licences-list"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadingScaffold(title: String, onBack: () -> Unit, modifier: Modifier, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back.regular, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        content = content,
    )
}

/**
 * Every third-party component of the app, grouped (fonts and icons, Android libraries, the Rust
 * crates of the native engine, the developer's own libraries). Read from the bundled inventory, so
 * it works offline. A row opens [onOpenComponent].
 */
@Composable
fun LicencesRoute(
    repository: LicenceRepository,
    productName: String,
    onBack: () -> Unit,
    onOpenComponent: (name: String, version: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LicencesViewModel = viewModel(factory = viewModelFactory { initializer { LicencesViewModel(repository) } })
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    ReadingScaffold(stringResource(R.string.about_licences_title), onBack, modifier) { padding ->
        when (val current = state) {
            LicencesUiState.Loading -> Centered(padding) { Loading() }
            LicencesUiState.Failed -> Centered(padding) { Message(stringResource(R.string.licences_failed)) }
            is LicencesUiState.Loaded -> LazyColumn(
                modifier = Modifier.fillMaxSize().testTag(LicencesListTag),
                contentPadding = PaddingValues(
                    start = Dimens.screenMargin,
                    end = Dimens.screenMargin,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + Dimens.space24,
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.groupItemGap),
            ) {
                item {
                    Text(
                        text = resources.getString(R.string.licences_count, current.inventory.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Dimens.space8),
                    )
                }
                current.inventory.groups.filter { it.components.isNotEmpty() }.forEach { group ->
                    item(key = "title-${group.id}") { ListSectionTitle(groupTitle(group.kind, productName)) }
                    val components = group.components
                    items(components.size, key = { "${group.id}-${components[it].name}-${components[it].version}" }) { index ->
                        val component = components[index]
                        GroupedListItem(
                            headline = component.name,
                            supporting = rowSummary(component),
                            position = GroupPosition.of(index, components.size),
                            leadingIcon = AppIcons.Licences,
                            onClick = { onOpenComponent(component.name, component.version) },
                            trailing = { GroupedListTrailingIcon(AppIcons.ChevronRight.regular) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun groupTitle(kind: LicenceGroupKind, productName: String): String = when (kind) {
    LicenceGroupKind.Bundled -> stringResource(R.string.licences_group_bundled)
    LicenceGroupKind.Android -> stringResource(R.string.licences_group_android)
    LicenceGroupKind.Native -> stringResource(R.string.licences_group_native)
    LicenceGroupKind.Own -> stringResource(R.string.licences_group_own, productName)
    LicenceGroupKind.Other -> ""
}

@Composable
private fun rowSummary(component: LicenceComponent): String {
    return stringResource(R.string.licences_row, component.version, component.licence)
}

/** One component: version, licence, website, then every licence text and notice it ships. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LicenceDetailRoute(
    repository: LicenceRepository,
    name: String,
    version: String,
    onBack: () -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LicenceDetailViewModel = viewModel(
        key = "licence:$name:$version",
        factory = viewModelFactory { initializer { LicenceDetailViewModel(repository, name, version) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReadingScaffold(name, onBack, modifier) { padding ->
        when (val current = state) {
            LicenceDetailUiState.Loading -> Centered(padding) { Loading() }
            LicenceDetailUiState.Failed -> Centered(padding) { Message(stringResource(R.string.licences_failed)) }
            is LicenceDetailUiState.Loaded -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Dimens.screenMargin,
                    end = Dimens.screenMargin,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + Dimens.space24,
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.space8),
            ) {
                val component = current.component
                item {
                    Text(stringResource(R.string.licences_version, component.version), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(R.string.licences_licence, component.licence),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    component.author?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (component.artifacts.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.licences_includes, component.artifacts.joinToString(", ")),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Dimens.space4),
                        )
                    }
                    TextButton(onClick = { onOpenLink(component.url) }) {
                        Text(stringResource(R.string.licences_website))
                        Icon(
                            AppIcons.External.regular,
                            contentDescription = stringResource(R.string.about_external_link_cd),
                            modifier = Modifier.padding(start = Dimens.space8).size(Dimens.iconSmall),
                        )
                    }
                }
                items(current.texts, key = { it.id }) { block ->
                    Text(
                        text = stringResource(if (block.notice) R.string.licences_notice_title else R.string.licences_text_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = Dimens.space16).semantics { heading() },
                    )
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(Radii.lg),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().padding(top = Dimens.space8),
                    ) {
                        SelectionContainer {
                            Text(
                                text = block.body,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(Dimens.space16),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Centered(padding: PaddingValues, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { content() }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Loading() {
    LoadingIndicator()
}

@Composable
private fun Message(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(Dimens.screenMargin),
    )
}
