package io.github.bruno0416.app.features.explore.presentation.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ExclusionStatus

/**
 * The hidden-tags notice, supplied by the app shell (the hidden-tags feature) so Explore never
 * imports another feature. It draws nothing when the feed's report has nothing worth saying.
 */
fun interface HiddenTagsNoticeSlot {
    @Composable
    fun Notice(status: ExclusionStatus?, onDismiss: () -> Unit, modifier: Modifier)
}

/**
 * The notice of the feed's last [status], dismissible until the report changes (a new feed with
 * another report shows it again). A dismissed or absent report is passed on as `null` rather than
 * skipping the slot, so the notice can animate out.
 */
@Composable
fun FeedHiddenTagsNotice(slot: HiddenTagsNoticeSlot?, status: ExclusionStatus?, modifier: Modifier = Modifier) {
    if (slot == null) return
    var dismissed by rememberSaveable(status?.mode, status?.active, status?.lifted) { mutableStateOf(false) }
    slot.Notice(
        status = status.takeUnless { dismissed },
        onDismiss = { dismissed = true },
        modifier = modifier.padding(horizontal = Dimens.screenMargin),
    )
}
