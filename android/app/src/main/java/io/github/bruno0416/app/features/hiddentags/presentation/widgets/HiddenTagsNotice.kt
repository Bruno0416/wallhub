package io.github.bruno0416.app.features.hiddentags.presentation.widgets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ExclusionMode
import io.github.bruno0416.app.core.model.ExclusionStatus
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.rememberMotionRole

/** What a feed's hidden-tag report is worth telling the user; null: nothing (the usual case). */
sealed interface HiddenTagsNoticeContent {
    /** The user searched for hidden [tags] explicitly, so they are shown in this feed. */
    data class Lifted(val tags: List<String>) : HiddenTagsNoticeContent

    /** This search cannot exclude hidden tags (an exact tag search, or a provider that cannot). */
    data object NotApplicable : HiddenTagsNoticeContent

    /** Only some of the [limit] active hidden tags reached the provider (term and length limits). */
    data class Partial(val limit: Int) : HiddenTagsNoticeContent
}


/**
 * The notice for [status], or null. A searched hidden tag comes first (it explains why such
 * wallpapers appear); "cannot be applied" only when the user has hidden tags for this provider.
 * Native and local exclusion work silently.
 */
fun hiddenTagsNoticeFor(status: ExclusionStatus?): HiddenTagsNoticeContent? = when {
    status == null -> null
    status.lifted.isNotEmpty() -> HiddenTagsNoticeContent.Lifted(status.lifted)
    status.mode == ExclusionMode.NotApplicable && status.active > 0 -> HiddenTagsNoticeContent.NotApplicable
    status.mode == ExclusionMode.Partial -> HiddenTagsNoticeContent.Partial(status.active)
    else -> null
}

object HiddenTagsNoticeTags {
    const val Notice = "hidden_tags_notice"
    const val Manage = "hidden_tags_notice_manage"
}

/**
 * A compact, calm note on how the user's hidden tags apply to the feed on screen (see
 * [hiddenTagsNoticeFor]); draws nothing when there is nothing to say.
 *
 * It rises in with the Enter motion role when a report becomes worth telling and drops out with
 * the Exit role when it no longer is (or [status] turns null, as after a dismiss); a note already
 * due on first composition simply shows. Under reduced motion only a short fade remains.
 *
 * @param onManage opens the hidden-tags settings.
 * @param onDismiss when set, a close button hides the note.
 */
@Composable
fun HiddenTagsNotice(
    status: ExclusionStatus?,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    val current = hiddenTagsNoticeFor(status)
    // The last note shown, so the exit animation still draws it after the report went away. A plain
    // holder (not state): it only changes together with [current], which already recomposes.
    val last = remember { arrayOfNulls<HiddenTagsNoticeContent>(1) }
    if (current != null) last[0] = current
    val enter = rememberMotionRole(MotionRole.Enter)
    val exit = rememberMotionRole(MotionRole.Exit)
    AnimatedVisibility(
        visible = current != null,
        modifier = modifier,
        enter = slideInVertically(enter.spatial(IntOffset.VisibilityThreshold)) { it / 2 } + fadeIn(enter.effects()),
        exit = slideOutVertically(exit.spatial(IntOffset.VisibilityThreshold)) { it / 2 } + fadeOut(exit.effects()),
    ) {
        val content = current ?: last[0] ?: return@AnimatedVisibility
        NoticeCard(content, onManage, onDismiss)
    }
}

@Composable
private fun NoticeCard(content: HiddenTagsNoticeContent, onManage: () -> Unit, onDismiss: (() -> Unit)?) {
    val message = when (content) {
        is HiddenTagsNoticeContent.Lifted -> stringResource(R.string.hidden_tags_notice_lifted, content.tags.joinToString(", "))
        HiddenTagsNoticeContent.NotApplicable -> stringResource(R.string.hidden_tags_notice_not_applicable)
        is HiddenTagsNoticeContent.Partial -> stringResource(R.string.hidden_tags_notice_partial, content.limit)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(HiddenTagsNoticeTags.Notice)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(start = Dimens.space16, top = Dimens.space8, bottom = Dimens.space4),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                AppIcons.Info.regular,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Dimens.space4).size(Dimens.iconSmall),
            )
            Column(
                modifier = Modifier.weight(1f).padding(start = Dimens.space12),
                verticalArrangement = Arrangement.spacedBy(Dimens.space4),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Dimens.space4),
                )
                TextButton(onClick = onManage, modifier = Modifier.testTag(HiddenTagsNoticeTags.Manage)) {
                    Text(stringResource(R.string.hidden_tags_notice_manage))
                }
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(Dimens.touchTarget)) {
                    Icon(
                        AppIcons.Close.regular,
                        contentDescription = stringResource(R.string.hidden_tags_notice_dismiss_cd),
                        modifier = Modifier.size(Dimens.iconSmall),
                    )
                }
            }
        }
    }
}
