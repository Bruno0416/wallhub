package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.core.model.QuotaPolicy
import io.github.bruno0416.app.core.model.QuotaStatus
import io.github.bruno0416.app.features.settings.presentation.widgets.QuotaLine
import io.github.bruno0416.app.features.settings.presentation.widgets.quotaLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotaLinesTest {
    private val policy = QuotaPolicy(perMinute = 30, perDay = 500)

    @Test
    fun nothingKnownAndNoPolicyIsEmpty() {
        assertTrue(quotaLines(null, null).isEmpty())
    }

    @Test
    fun theDeclaredPolicyShowsUntilSomethingIsObserved() {
        assertEquals(listOf(QuotaLine.Limits(30, 500)), quotaLines(policy, null))
    }

    @Test
    fun observedRemaindersReplaceThePolicyAndAddPagesAndTier() {
        val status = QuotaStatus("p", 30, 25, 500, 400, 10, "personal", 1L)
        assertEquals(
            listOf(QuotaLine.Day(400, 500), QuotaLine.Minute(25, 30), QuotaLine.Pages(10), QuotaLine.Tier("personal")),
            quotaLines(policy, status),
        )
    }

    @Test
    fun aBlankTierIsHidden() {
        val status = QuotaStatus("p", maxPage = 5, tier = " ", observedAt = 1L)
        assertEquals(listOf(QuotaLine.Limits(30, 500), QuotaLine.Pages(5)), quotaLines(policy, status))
    }
}
