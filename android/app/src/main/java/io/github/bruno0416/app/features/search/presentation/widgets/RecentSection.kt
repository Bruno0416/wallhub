package io.github.bruno0416.app.features.search.presentation.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.SearchHistoryEntry
import io.github.bruno0416.app.shared.components.SectionHeader

/** Recent searches of the active provider. Tap searches again, the arrow copies it to the field. */
@Composable
fun RecentSection(
    recents: List<SearchHistoryEntry>,
    onUse: (SearchHistoryEntry) -> Unit,
    onFill: (SearchHistoryEntry) -> Unit,
    onDelete: (SearchHistoryEntry) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (recents.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            text = stringResource(R.string.search_recent_title),
            action = { TextButton(onClick = onClear) { Text(stringResource(R.string.common_clear)) } },
        )
        recents.forEach { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.touchTarget)
                    .clickable(role = Role.Button) { onUse(entry) }
                    .padding(start = Dimens.screenMargin, end = Dimens.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.History.regular,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimens.icon),
                )
                Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = Dimens.space16),
                )
                IconButton(onClick = { onFill(entry) }, modifier = Modifier.size(Dimens.touchTarget)) {
                    Icon(
                        AppIcons.FillQuery.regular,
                        contentDescription = stringResource(R.string.search_recent_fill_cd, entry.text),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onDelete(entry) }, modifier = Modifier.size(Dimens.touchTarget)) {
                    Icon(
                        AppIcons.Close.regular,
                        contentDescription = stringResource(R.string.search_recent_delete_cd, entry.text),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
