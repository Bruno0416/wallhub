package io.github.bruno0416.app.app.navigation.drawer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.fluent.icons.IconPair
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.GroupPosition
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.features.settings.presentation.widgets.labelRes
import io.github.bruno0416.app.shared.components.ProviderAvatar
import io.github.bruno0416.app.shared.components.providerTonalIndexAt
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.rememberMotionRole

/** What the drawer asks the host to do. */
data class DrawerActions(
    val onOpenProviderSettings: (providerId: String) -> Unit,
    val onOpenFavourites: () -> Unit,
    val onOpenCollections: () -> Unit,
    val onOpenDownloads: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenAbout: () -> Unit,
    /** Select a provider to explore; the host closes the drawer. */
    val onSelectProvider: (providerId: String) -> Unit = {},
)

/**
 * Content of the modal drawer: every provider (one selected), library shortcuts with counts, application entries. It
 * opens only from the menu button (gestures are off) and closes on back.
 */
@Composable
fun AppDrawerContent(
    state: DrawerUiState,
    actions: DrawerActions,
    modifier: Modifier = Modifier,
    drawerState: DrawerState = rememberDrawerState(DrawerValue.Open),
) {
    // The drawerState overload animates the predictive back gesture (the sheet follows the swipe).
    ModalDrawerSheet(drawerState = drawerState, modifier = modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Dimens.space12)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(start = Dimens.space16, top = Dimens.space24, bottom = Dimens.space8)
                    .semantics { heading() },
            )

            SectionLabel(stringResource(R.string.nav_drawer_providers))
            ProviderList(state = state, actions = actions)

            SectionLabel(stringResource(R.string.nav_drawer_library))
            DrawerGroup(
                rows = listOf(
                    DrawerRow(AppIcons.Favourite, stringResource(R.string.nav_drawer_favourites), state.counts?.favourites, actions.onOpenFavourites),
                    DrawerRow(AppIcons.Folder, stringResource(R.string.nav_drawer_collections), state.counts?.collections, actions.onOpenCollections),
                    DrawerRow(AppIcons.Download, stringResource(R.string.nav_drawer_downloads), state.counts?.downloads, actions.onOpenDownloads),
                ),
            )

            SectionLabel(stringResource(R.string.nav_drawer_application))
            DrawerGroup(
                rows = listOf(
                    DrawerRow(AppIcons.Settings, stringResource(R.string.nav_drawer_settings), null, actions.onOpenSettings),
                    DrawerRow(AppIcons.Document, stringResource(R.string.nav_drawer_about), null, actions.onOpenAbout),
                ),
            )
            Spacer(Modifier.height(Dimens.space24))
        }
    }
}

/** A library or application entry. The row draws the icon's filled side (filled-first, like `ExpressiveListSection`). */
private class DrawerRow(val icon: IconPair, val label: String, val count: Int?, val onClick: () -> Unit)

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = Dimens.space32, top = Dimens.space16, bottom = Dimens.space8)
            .semantics { heading() },
    )
}

@Composable
private fun ProviderList(state: DrawerUiState, actions: DrawerActions) {
    val rows = state.rows
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Dimens.groupItemGap),
    ) {
        rows.forEachIndexed { index, info ->
            val id = info.descriptor.id
            ProviderRow(
                info = info,
                tonalIndex = providerTonalIndexAt(index),
                selected = id == state.activeId,
                shape = GroupPosition.of(index, rows.size).shape,
                onSelect = { actions.onSelectProvider(id) },
                onOpenSettings = { actions.onOpenProviderSettings(id) },
            )
        }
    }
}

/**
 * One provider: a selectable area (avatar, name, status; at least 56 dp tall, full width) and a
 * separate settings button. The row keeps its grouped shape; only the avatar and its immediate
 * container change shape with the selection.
 */
@Composable
private fun ProviderRow(
    info: ProviderInfo,
    tonalIndex: Int,
    selected: Boolean,
    shape: Shape,
    onSelect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val name = info.descriptor.displayName
    val spec = rememberMotionRole(MotionRole.Selection)
    val container by animateColorAsState(
        targetValue = if (selected) colors.secondaryContainer else colors.surfaceContainerHigh,
        animationSpec = spec.effects(),
        label = "ProviderRowContainer",
    )
    val onContainer = if (selected) colors.onSecondaryContainer else colors.onSurface
    val status = providerStatus(info, selected)
    val notice = status.notice?.let { stringResource(it.labelRes()) }
    val statusText = when {
        selected && notice != null -> stringResource(R.string.nav_drawer_provider_active_status, notice)
        selected -> stringResource(R.string.nav_drawer_provider_active)
        notice != null -> notice
        else -> stringResource(R.string.nav_drawer_provider_tap_to_explore)
    }
    val keyNeeded = status.needsSetup
    val settingsLabel = stringResource(R.string.nav_drawer_provider_settings_cd, name)
    Surface(
        shape = shape,
        color = container,
        modifier = Modifier.fillMaxWidth().testTag("drawer-provider-${info.descriptor.id}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = Dimens.listItemMinHeight)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                    .padding(start = Dimens.space12, end = Dimens.space8, top = Dimens.space8, bottom = Dimens.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProviderAvatar(providerId = info.descriptor.id, name = name, selected = selected, tonalIndex = tonalIndex)
                Spacer(Modifier.width(Dimens.space12))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, color = onContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (keyNeeded) colors.error else onContainer.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(AppIcons.Settings.filled, contentDescription = settingsLabel, tint = onContainer)
            }
            Spacer(Modifier.width(Dimens.space4))
        }
    }
}

@Composable
private fun DrawerGroup(rows: List<DrawerRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.groupItemGap)) {
        rows.forEachIndexed { index, row ->
            Surface(
                onClick = row.onClick,
                shape = GroupPosition.of(index, rows.size).shape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.space56),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Dimens.space16),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(row.icon.filled, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Dimens.icon))
                    Spacer(Modifier.width(Dimens.space16))
                    Text(row.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    row.count?.let {
                        Text(it.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
