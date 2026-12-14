package io.github.bruno0416.app.features.hiddentags

import io.github.bruno0416.app.core.model.ExclusionMode
import io.github.bruno0416.app.core.model.ExclusionStatus
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.HiddenTagsNoticeContent
import io.github.bruno0416.app.features.hiddentags.presentation.widgets.hiddenTagsNoticeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which hidden-tags notice a feed shows for the engine's report. */
class HiddenTagsNoticeTest {
    @Test fun nothingToSayWithoutAReportOrWhenExclusionWorks() {
        assertNull(hiddenTagsNoticeFor(null))
        assertNull(hiddenTagsNoticeFor(ExclusionStatus(active = 4, mode = ExclusionMode.Native)))
        assertNull(hiddenTagsNoticeFor(ExclusionStatus(active = 4, mode = ExclusionMode.LocalRefinement)))
    }

    @Test fun aSearchedHiddenTagIsExplainedFirst() {
        val status = ExclusionStatus(active = 2, mode = ExclusionMode.NotApplicable, lifted = listOf("forest", "sea"))
        assertEquals(HiddenTagsNoticeContent.Lifted(listOf("forest", "sea")), hiddenTagsNoticeFor(status))
    }

    @Test fun notApplicableOnlyWhenTheUserHasHiddenTags() {
        assertEquals(
            HiddenTagsNoticeContent.NotApplicable,
            hiddenTagsNoticeFor(ExclusionStatus(active = 1, mode = ExclusionMode.NotApplicable)),
        )
        assertNull(hiddenTagsNoticeFor(ExclusionStatus(active = 0, mode = ExclusionMode.NotApplicable)))
    }

    @Test fun partialReportsHowManyHiddenTagsAreActive() {
        // The engine's term and length limits decide how many were sent; the notice names the total.
        assertEquals(
            HiddenTagsNoticeContent.Partial(45),
            hiddenTagsNoticeFor(ExclusionStatus(active = 45, mode = ExclusionMode.Partial)),
        )
    }
}
